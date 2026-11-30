package dev.sonnymba.vtp.processor;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.FilerException;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedOptions;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Name;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.tools.Diagnostic;
import javax.tools.FileObject;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;

/**
 * The VTP "ghost compiler".
 *
 * <ol>
 *   <li>Collects {@code @VtpEntity} classes and {@code @VtpAlias} declarations.</li>
 *   <li>Walks the syntax tree (javac {@link Trees} API) of every compilation unit and picks up
 *   identifiers following the {@code DTO[Entity][Fields]} convention - in signatures, generics,
 *   local variables, static calls...</li>
 *   <li>Validates each projection (unknown field, blacklisted field, duplicate...) and reports
 *   errors on the exact identifier so that IDEs underline it.</li>
 *   <li>Generates each record once through the {@link ProjectionRegistry} and writes the
 *   registry index to {@code META-INF/vtp/projections.idx}.</li>
 * </ol>
 *
 * <p>Options: {@code -Avtp.blacklist=a,b}, {@code -Avtp.protected=a,b},
 * {@code -Avtp.mergeNulls=true}, {@code -Avtp.entityPackages=com.acme.domain} (entities
 * looked up on the classpath), {@code -Avtp.duplicates=warn}.</p>
 */
@SupportedAnnotationTypes("*")
@SupportedOptions({VtpProcessor.OPT_BLACKLIST, VtpProcessor.OPT_PROTECTED, VtpProcessor.OPT_MERGE_NULLS,
        VtpProcessor.OPT_ENTITY_PACKAGES, VtpProcessor.OPT_DUPLICATES})
public class VtpProcessor extends AbstractProcessor {

    public static final String OPT_BLACKLIST = "vtp.blacklist";
    public static final String OPT_PROTECTED = "vtp.protected";
    public static final String OPT_MERGE_NULLS = "vtp.mergeNulls";
    public static final String OPT_ENTITY_PACKAGES = "vtp.entityPackages";
    public static final String OPT_DUPLICATES = "vtp.duplicates";

    public static final String ENTITY = "dev.sonnymba.vtp.annotations.VtpEntity";
    public static final String ALIAS = "dev.sonnymba.vtp.annotations.VtpAlias";
    public static final String ALIASES = "dev.sonnymba.vtp.annotations.VtpAliases";
    public static final String INDEX = "META-INF/vtp/projections.idx";

    private final ProjectionRegistry registry;
    private Trees trees;
    private SecurityPolicy policy;
    private boolean mergeNulls;
    private boolean duplicatesAreErrors;
    private List<String> entityPackages = List.of();

    /** Entity simple name to qualified name, accumulated across rounds. */
    private final Map<String, String> entities = new LinkedHashMap<>();
    /** Names already handled (generated, rejected or reported). */
    private final Set<String> handled = new LinkedHashSet<>();
    /** Simple names of hand-written types seen in the compilation. */
    private final Set<String> declaredTypes = new LinkedHashSet<>();
    /** Qualified names of the values of {@link #entities}, for constant-time entity checks. */
    private final Set<String> entityTypes = new HashSet<>();
    /** Models introspected in the current round, by qualified name. */
    private final Map<String, EntityModel> models = new HashMap<>();
    private EntityIntrospector introspector;
    private List<String> entityNames;
    /** {@link #fromDependency} results: the class path does not change during a compilation. */
    private final Map<String, Boolean> fromDependency = new HashMap<>();
    /** Qualified names of the records written by this processor: their sources are never scanned. */
    private final Set<String> generated = new HashSet<>();
    /**
     * Candidate check per distinct identifier. javac interns names, so identity lookups avoid
     * decoding every identifier of every compilation unit.
     */
    private final Map<Name, String> candidateNames = new IdentityHashMap<>();
    private static final String NOT_A_CANDIDATE = "";

    private record Location(Tree tree, CompilationUnitTree unit, Element element) {
    }

    private record Alias(String name, String target, List<String> nested, Element element, AnnotationMirror mirror) {
    }

    /** Longest file name most file systems accept (ext4, APFS, NTFS): 255 bytes, {@code .class} included. */
    static final int MAX_FILE_NAME_BYTES = 255;

    public VtpProcessor() {
        this(new ProjectionRegistry());
    }

    /** Lets tooling share or inspect the registry. */
    public VtpProcessor(ProjectionRegistry registry) {
        this.registry = registry;
    }

    public ProjectionRegistry registry() {
        return registry;
    }

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public synchronized void init(ProcessingEnvironment env) {
        super.init(env);
        try {
            trees = Trees.instance(env);
        } catch (IllegalArgumentException | NoClassDefFoundError notJavac) {
            trees = null; // e.g. Eclipse JDT: fall back to signature scanning
        }
        Map<String, String> options = env.getOptions();
        policy = new SecurityPolicy(SecurityPolicy.csv(options.get(OPT_BLACKLIST)), SecurityPolicy.csv(options.get(OPT_PROTECTED)));
        mergeNulls = Boolean.parseBoolean(options.getOrDefault(OPT_MERGE_NULLS, "false"));
        duplicatesAreErrors = !"warn".equalsIgnoreCase(options.getOrDefault(OPT_DUPLICATES, "error"));
        entityPackages = List.copyOf(SecurityPolicy.csv(options.get(OPT_ENTITY_PACKAGES)));
        introspector = new EntityIntrospector(env.getElementUtils(), env.getTypeUtils(), policy, this::isEntity);
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
        if (round.processingOver()) {
            writeIndex();
            return false;
        }
        models.clear(); // elements are re-entered each round: never reuse a model across rounds
        List<Element> roots = new ArrayList<>();
        List<TypeElement> types = new ArrayList<>();
        for (Element root : round.getRootElements()) {
            if (root instanceof TypeElement type && generated.contains(type.getQualifiedName().toString())) {
                continue; // a record this processor wrote: nothing to collect or scan in it
            }
            roots.add(root);
            collectTypes(root, types);
        }
        List<Alias> aliases = new ArrayList<>();
        for (TypeElement type : types) {
            declaredTypes.add(type.getSimpleName().toString());
            if (EntityIntrospector.hasAnnotation(type, ENTITY)) {
                registerEntity(type);
            }
            collectAliases(type, aliases);
        }
        for (Alias alias : aliases) {
            processAlias(alias);
        }
        Map<String, Location> candidates = scan(roots, types);
        for (Map.Entry<String, Location> candidate : candidates.entrySet()) {
            processCandidate(candidate.getKey(), candidate.getValue());
        }
        return false;
    }

    private void collectTypes(Element element, List<TypeElement> out) {
        if (element instanceof TypeElement type) {
            out.add(type);
            for (Element enclosed : type.getEnclosedElements()) {
                collectTypes(enclosed, out);
            }
        }
    }

    private void registerEntity(TypeElement type) {
        String simple = type.getSimpleName().toString();
        String qualified = type.getQualifiedName().toString();
        String existing = addEntity(simple, qualified);
        if (existing != null && !existing.equals(qualified)) {
            error("Ambiguous @VtpEntity name '" + simple + "': " + existing + " and " + qualified, type, null);
        }
    }

    /**
     * Registers an entity unless its simple name is taken.
     *
     * @return the qualified name already registered under {@code simple}, or {@code null}
     */
    private String addEntity(String simple, String qualified) {
        String existing = entities.putIfAbsent(simple, qualified);
        if (existing == null) {
            entityTypes.add(qualified);
            entityNames = null;
            models.clear(); // associations to the new entity must be re-classified
        }
        return existing;
    }

    /** Entity simple names in {@link ProjectionName#parse} order, recomputed only when an entity is added. */
    private List<String> entityNames() {
        if (entityNames == null) {
            entityNames = ProjectionName.byParsingOrder(entities.keySet());
        }
        return entityNames;
    }

    // ------------------------------------------------------------------ aliases

    private void collectAliases(TypeElement type, List<Alias> out) {
        for (AnnotationMirror mirror : type.getAnnotationMirrors()) {
            String name = qualifiedName(mirror);
            if (ALIAS.equals(name)) {
                out.add(alias(type, mirror));
            } else if (ALIASES.equals(name)) {
                Object value = value(mirror, "value");
                if (value instanceof List<?> list) {
                    for (Object item : list) {
                        if (item instanceof AnnotationValue av && av.getValue() instanceof AnnotationMirror nested) {
                            out.add(alias(type, nested));
                        }
                    }
                }
            }
        }
    }

    private Alias alias(Element element, AnnotationMirror mirror) {
        List<String> nested = new ArrayList<>();
        if (value(mirror, "nested") instanceof List<?> list) {
            for (Object item : list) {
                nested.add(String.valueOf(item instanceof AnnotationValue av ? av.getValue() : item));
            }
        }
        return new Alias(String.valueOf(value(mirror, "name")), String.valueOf(value(mirror, "target")), nested, element, mirror);
    }

    private void processAlias(Alias alias) {
        if (handled.contains(alias.name())) {
            return;
        }
        handled.add(alias.name());
        if (!SourceVersion.isIdentifier(alias.name()) || SourceVersion.isKeyword(alias.name())) {
            error("@VtpAlias name '" + alias.name() + "' is not a valid Java identifier", alias.element(), alias.mirror());
            return;
        }
        ProjectionName.Parsed parsed = ProjectionName.parseOrdered(alias.target(), entityNames());
        switch (parsed) {
            case ProjectionName.Parsed.Ok ok -> generate(alias.name(), ok, true, null, alias, alias.nested());
            case ProjectionName.Parsed.NoFields nf ->
                    error("@VtpAlias target '" + alias.target() + "' declares no field for entity " + nf.entityName(), alias.element(), alias.mirror());
            case ProjectionName.Parsed.UnknownEntity ue ->
                    error("@VtpAlias target '" + alias.target() + "' does not start with a known @VtpEntity" + entityHint(ue.remainder()),
                            alias.element(), alias.mirror());
            case ProjectionName.Parsed.NotACandidate nc ->
                    error("@VtpAlias target '" + alias.target() + "' must follow the DTO[Entity][Fields] convention", alias.element(), alias.mirror());
        }
    }

    // ------------------------------------------------------------------ AST scanning

    private Map<String, Location> scan(List<? extends Element> roots, List<TypeElement> types) {
        Map<String, Location> found = new LinkedHashMap<>();
        if (trees != null) {
            Set<CompilationUnitTree> units = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Element root : roots) {
                TreePath path = trees.getPath(root);
                if (path == null || !units.add(path.getCompilationUnit())) {
                    continue;
                }
                CompilationUnitTree unit = path.getCompilationUnit();
                new TreeScanner<Void, Void>() {
                    @Override
                    public Void visitIdentifier(IdentifierTree node, Void unused) {
                        Name name = node.getName();
                        String candidate = candidateNames.computeIfAbsent(name, VtpProcessor::candidate);
                        if (!candidate.isEmpty()) {
                            found.putIfAbsent(candidate, new Location(node, unit, root));
                        }
                        return null;
                    }
                }.scan(unit, null);
            }
        } else {
            for (TypeElement type : types) {
                for (Element member : type.getEnclosedElements()) {
                    List<TypeMirror> mirrors = new ArrayList<>();
                    if (member instanceof VariableElement v) {
                        mirrors.add(v.asType());
                    } else if (member instanceof ExecutableElement m) {
                        mirrors.add(m.getReturnType());
                        m.getParameters().forEach(p -> mirrors.add(p.asType()));
                    }
                    for (TypeMirror mirror : mirrors) {
                        if (mirror.getKind() == TypeKind.ERROR) {
                            String name = mirror.toString();
                            name = name.substring(name.lastIndexOf('.') + 1);
                            if (ProjectionName.isCandidate(name)) {
                                found.putIfAbsent(name, new Location(null, null, member));
                            }
                        }
                    }
                }
            }
        }
        return found;
    }

    /** The identifier as a candidate projection name, or {@link #NOT_A_CANDIDATE}. Called once per distinct name. */
    private static String candidate(Name name) {
        String text = name.toString();
        return ProjectionName.isCandidate(text) ? text : NOT_A_CANDIDATE;
    }

    /** @return {@code true} when the candidate was handled (generated, rejected or reported). */
    private boolean processCandidate(String name, Location location) {
        if (handled.contains(name) || registry.contains(name)) {
            return true;
        }
        if (declaredTypes.contains(name)) {
            handled.add(name); // a hand-written class that happens to start with DTO
            return true;
        }
        if (importedFromDependency(name, location)) {
            handled.add(name); // generated by the module that owns the entity: reuse it
            return true;
        }
        lookupEntitiesOnClasspath(name);
        ProjectionName.Parsed parsed = ProjectionName.parseOrdered(name, entityNames());
        switch (parsed) {
            case ProjectionName.Parsed.Ok ok -> {
                handled.add(name);
                generate(name, ok, false, location, null, List.of());
                return true;
            }
            case ProjectionName.Parsed.NoFields nf -> {
                handled.add(name);
                error(name + ": a projection of " + nf.entityName() + " must list at least one field, e.g. DTO"
                        + nf.entityName() + "Nom", location);
                return true;
            }
            default -> {
                handled.add(name);
                String rest = name.substring(ProjectionName.PREFIX.length());
                warning(name + " looks like a Virtual Type Projection but no @VtpEntity matches it" + entityHint(rest), location);
                return true;
            }
        }
    }

    private void lookupEntitiesOnClasspath(String name) {
        for (String pkg : entityPackages) {
            if (!ProjectionName.isCandidate(name)) {
                return;
            }
            String rest = name.substring(ProjectionName.PREFIX.length());
            for (int end = rest.length(); end > 0; end--) {
                if (end < rest.length() && !Character.isUpperCase(rest.charAt(end))) {
                    continue;
                }
                String simple = rest.substring(0, end);
                TypeElement type = processingEnv.getElementUtils().getTypeElement(pkg + "." + simple);
                if (type != null && type.getKind() == ElementKind.CLASS) {
                    addEntity(simple, type.getQualifiedName().toString());
                    return;
                }
            }
        }
    }

    private String entityHint(String remainder) {
        if (entities.isEmpty()) {
            return " (no @VtpEntity found in this compilation)";
        }
        List<String> starts = ProjectionName.segments(remainder);
        StringBuilder prefix = new StringBuilder();
        String best = null;
        for (String segment : starts) {
            prefix.append(segment);
            best = Similarity.closest(prefix.toString(), entities.keySet()).orElse(best);
        }
        return (best != null ? ". Did you mean entity '" + best + "'?" : "") + " Known entities: " + String.join(", ", entities.keySet());
    }

    // ------------------------------------------------------------------ generation

    private boolean isEntity(TypeElement type) {
        return EntityIntrospector.hasAnnotation(type, ENTITY) || entityTypes.contains(type.getQualifiedName().toString());
    }

    /** Entity or value-type model, introspected once per round whatever the number of projections. */
    private EntityModel model(TypeElement type) {
        return models.computeIfAbsent(type.getQualifiedName().toString(), name -> introspector.introspect(type));
    }

    private Optional<EntityModel> model(String qualifiedName) {
        EntityModel cached = models.get(qualifiedName);
        if (cached != null) {
            return Optional.of(cached);
        }
        TypeElement type = processingEnv.getElementUtils().getTypeElement(qualifiedName);
        return type == null ? Optional.empty() : Optional.of(model(type));
    }

    /**
     * Validates and generates a projection.
     *
     * @param nested {@code association=DTOName} declarations of an alias (empty otherwise)
     * @return qualified name of the record to use, or {@code null} when it was rejected
     */
    private String generate(String recordName, ProjectionName.Parsed.Ok parsed, boolean isAlias, Location location, Alias alias,
                            List<String> nested) {
        TypeElement entityType = processingEnv.getElementUtils().getTypeElement(entities.get(parsed.entityName()));
        if (entityType == null) {
            report(Diagnostic.Kind.ERROR, "Entity " + parsed.entityName() + " cannot be loaded", location, alias);
            return null;
        }
        int bytes = recordName.getBytes(StandardCharsets.UTF_8).length + ".class".length();
        if (bytes > MAX_FILE_NAME_BYTES) {
            report(Diagnostic.Kind.ERROR, recordName.substring(0, 40) + "...: the class file name would be " + bytes
                    + " bytes, above the " + MAX_FILE_NAME_BYTES + "-byte file name limit of most file systems. Declare a short "
                    + "@VtpAlias(name = \"...\", target = \"...\") instead", location, alias);
            return null;
        }
        EntityModel model = model(entityType);
        String qualified = model.packageName().isEmpty() ? recordName : model.packageName() + "." + recordName;
        Optional<ProjectionRegistry.Entry> known = registry.find(recordName);
        if (known.isPresent()) {
            return known.get().qualifiedName();
        }
        if (fromDependency(qualified)) {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.NOTE, "VTP reuses " + qualified + " found on the classpath");
            return qualified;
        }
        Map<String, ProjectionResolver.Nested> nestedProjections = new LinkedHashMap<>();
        for (String declaration : nested) {
            int eq = declaration.indexOf('=');
            String key = eq < 0 ? "" : declaration.substring(0, eq).trim();
            String ref = eq < 0 ? "" : declaration.substring(eq + 1).trim();
            if (key.isEmpty() || ref.isEmpty()) {
                report(Diagnostic.Kind.ERROR, recordName + ": nested entry '" + declaration + "' must read association=DTOName,"
                        + " e.g. \"client=DTOClientNom\"", location, alias);
                return null;
            }
            String nestedRecord = nested(recordName, model, key, ref, location, alias);
            if (nestedRecord == null) {
                return null;
            }
            nestedProjections.put(key, new ProjectionResolver.Nested(nestedRecord,
                    model.property(key).map(EntityProperty::target).orElse(null)));
        }
        ProjectionResolver.Resolution resolution = ProjectionResolver.resolve(parsed, model, this::model, nestedProjections);
        if (!resolution.valid()) {
            resolution.problems().forEach(problem -> report(Diagnostic.Kind.ERROR, recordName + ": " + problem, location, alias));
            return null;
        }
        ProjectionRegistry.Entry entry = new ProjectionRegistry.Entry(recordName, qualified, model.qualifiedName(),
                resolution.descriptors(), resolution.key(), isAlias);
        ProjectionRegistry.Outcome outcome = registry.register(entry);
        if (outcome instanceof ProjectionRegistry.Outcome.Duplicate duplicate) {
            if (location == null && alias == null) {
                return duplicate.existing().qualifiedName(); // nested reference: reuse the existing record
            }
            String message = recordName + " describes the same projection as " + duplicate.existing().name()
                    + " (" + String.join(", ", duplicate.existing().properties()) + "): use " + duplicate.existing().name()
                    + " to avoid duplicate bytecode";
            report(duplicatesAreErrors ? Diagnostic.Kind.ERROR : Diagnostic.Kind.WARNING, message, location, alias);
            if (duplicatesAreErrors) {
                return null;
            }
        } else if (outcome instanceof ProjectionRegistry.Outcome.AlreadyRegistered already) {
            return already.entry().qualifiedName();
        }
        String source = RecordGenerator.generate(recordName, parsed, resolution, mergeNulls);
        try {
            JavaFileObject file = processingEnv.getFiler().createSourceFile(qualified, entityType);
            generated.add(qualified);
            try (Writer writer = file.openWriter()) {
                writer.write(source);
            }
            processingEnv.getMessager().printMessage(Diagnostic.Kind.NOTE,
                    "VTP generated " + qualified + " (" + String.join(", ", entry.properties()) + ")");
        } catch (FilerException alreadyCreated) {
            // generated by a previous round: the registry already knows it
        } catch (IOException io) {
            report(Diagnostic.Kind.ERROR, "Cannot write " + qualified + ": " + io.getMessage(), location, alias);
            return null;
        }
        return qualified;
    }

    /**
     * Resolves {@code client=DTOClientNom}: the nested projection must be a canonical name of
     * the association's entity. Canonical names cannot carry {@code nested} declarations, so
     * nesting is one level deep and cycles cannot be expressed.
     */
    private String nested(String recordName, EntityModel model, String key, String ref, Location location, Alias alias) {
        Optional<EntityProperty> property = model.property(key);
        if (property.isEmpty() || !property.get().isAssociation()) {
            report(Diagnostic.Kind.ERROR, recordName + ": nested = \"" + key + "=...\" but '" + key + "' is not an association of "
                    + model.simpleName() + " (a @VtpEntity field or a collection of @VtpEntity)", location, alias);
            return null;
        }
        String target = property.get().target();
        addEntity(target.substring(target.lastIndexOf('.') + 1), target);
        if (handled.contains(ref) && registry.find(ref).filter(ProjectionRegistry.Entry::alias).isPresent()
                || !ProjectionName.isCandidate(ref)) {
            report(Diagnostic.Kind.ERROR, recordName + ": nested projection '" + ref + "' must be a canonical DTO name such as DTO"
                    + target.substring(target.lastIndexOf('.') + 1) + "Nom (aliases cannot be nested, which also rules out cycles)",
                    location, alias);
            return null;
        }
        ProjectionName.Parsed parsed = ProjectionName.parseOrdered(ref, entityNames());
        if (!(parsed instanceof ProjectionName.Parsed.Ok ok)) {
            report(Diagnostic.Kind.ERROR, recordName + ": nested projection '" + ref + "' is not a valid projection of "
                    + target.substring(target.lastIndexOf('.') + 1), location, alias);
            return null;
        }
        if (!target.equals(entities.get(ok.entityName()))) {
            report(Diagnostic.Kind.ERROR, recordName + ": nested projection " + ref + " projects " + ok.entityName()
                    + " but '" + key + "' holds " + target.substring(target.lastIndexOf('.') + 1), location, alias);
            return null;
        }
        handled.add(ref);
        String qualified = generate(ref, ok, false, null, null, List.of());
        if (qualified == null) {
            report(Diagnostic.Kind.ERROR, recordName + ": nested projection " + ref + " is invalid (see the errors above)", location, alias);
        }
        return qualified;
    }

    /**
     * {@code true} when {@code qualified} already exists as a class file that this compilation
     * did not produce: the projection was generated by the module that owns the entity.
     *
     * <p>Looks for the class file through the {@link javax.annotation.processing.Filer}, without
     * loading its symbol. A class found in this compilation's own output directory is a stale
     * result of a previous build: it is regenerated. (Build tools must remove such stale
     * records before recompiling: javac 21 crashes when any processor regenerates a record whose
     * class file is still on the classpath, see JDK-8337745 and bench/README.md.)</p>
     */
    private boolean fromDependency(String qualified) {
        return fromDependency.computeIfAbsent(qualified, this::lookUpDependency);
    }

    private boolean lookUpDependency(String qualified) {
        int dot = qualified.lastIndexOf('.');
        String pkg = dot < 0 ? "" : qualified.substring(0, dot);
        String file = qualified.substring(dot + 1) + ".class";
        return exists(StandardLocation.CLASS_PATH, pkg, file) && !exists(StandardLocation.CLASS_OUTPUT, pkg, file);
    }

    private boolean exists(StandardLocation location, String pkg, String file) {
        try (InputStream in = processingEnv.getFiler().getResource(location, pkg, file).openInputStream()) {
            return in != null;
        } catch (Exception absentOrUnsupported) {
            return false;
        }
    }

    /** The candidate is imported (or in the same package) and exists in a dependency. */
    private boolean importedFromDependency(String name, Location location) {
        if (location == null || location.unit() == null) {
            return false;
        }
        CompilationUnitTree unit = location.unit();
        List<String> candidates = new ArrayList<>();
        if (unit.getPackageName() != null) {
            candidates.add(unit.getPackageName() + "." + name);
        }
        for (ImportTree imp : unit.getImports()) {
            if (imp.isStatic()) {
                continue;
            }
            String imported = imp.getQualifiedIdentifier().toString();
            if (imported.endsWith("." + name)) {
                candidates.add(imported);
            } else if (imported.endsWith(".*")) {
                candidates.add(imported.substring(0, imported.length() - 1) + name);
            }
        }
        return candidates.stream().anyMatch(this::fromDependency);
    }

    private void writeIndex() {
        if (registry.entries().isEmpty()) {
            return;
        }
        try {
            FileObject index = processingEnv.getFiler().createResource(StandardLocation.CLASS_OUTPUT, "", INDEX);
            try (Writer writer = index.openWriter()) {
                writer.write(registry.toIndex());
            }
        } catch (IOException e) {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.WARNING, "VTP registry index not written: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ diagnostics

    private void report(Diagnostic.Kind kind, String message, Location location, Alias alias) {
        if (alias != null) {
            processingEnv.getMessager().printMessage(kind, "[VTP] " + message, alias.element(), alias.mirror());
        } else {
            print(kind, message, location);
        }
    }

    private void error(String message, Location location) {
        print(Diagnostic.Kind.ERROR, message, location);
    }

    private void warning(String message, Location location) {
        print(Diagnostic.Kind.WARNING, message, location);
    }

    private void print(Diagnostic.Kind kind, String message, Location location) {
        if (location != null && location.tree() != null && trees != null) {
            trees.printMessage(kind, "[VTP] " + message, location.tree(), location.unit());
        } else if (location != null && location.element() != null) {
            processingEnv.getMessager().printMessage(kind, "[VTP] " + message, location.element());
        } else {
            processingEnv.getMessager().printMessage(kind, "[VTP] " + message);
        }
    }

    private void error(String message, Element element, AnnotationMirror mirror) {
        processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, "[VTP] " + message, element, mirror);
    }

    private static String qualifiedName(AnnotationMirror mirror) {
        return ((TypeElement) mirror.getAnnotationType().asElement()).getQualifiedName().toString();
    }

    private static Object value(AnnotationMirror mirror, String attribute) {
        for (Map.Entry<? extends ExecutableElement, ? extends AnnotationValue> e : mirror.getElementValues().entrySet()) {
            if (e.getKey().getSimpleName().contentEquals(attribute)) {
                return e.getValue().getValue();
            }
        }
        return null;
    }

}
