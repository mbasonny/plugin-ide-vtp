package dev.sonnymba.vtp.processor;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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

    private record Location(Tree tree, CompilationUnitTree unit, Element element) {
    }

    private record Alias(String name, String target, Element element, AnnotationMirror mirror) {
    }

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
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
        if (round.processingOver()) {
            writeIndex();
            return false;
        }
        List<TypeElement> types = new ArrayList<>();
        for (Element root : round.getRootElements()) {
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
        Map<String, Location> candidates = scan(round, types);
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
        String existing = entities.putIfAbsent(simple, qualified);
        if (existing != null && !existing.equals(qualified)) {
            error("Ambiguous @VtpEntity name '" + simple + "': " + existing + " and " + qualified, type, null);
        }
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
        return new Alias(String.valueOf(value(mirror, "name")), String.valueOf(value(mirror, "target")), element, mirror);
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
        ProjectionName.Parsed parsed = ProjectionName.parse(alias.target(), entities.keySet());
        switch (parsed) {
            case ProjectionName.Parsed.Ok ok -> generate(alias.name(), ok, true, null, alias);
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

    private Map<String, Location> scan(RoundEnvironment round, List<TypeElement> types) {
        Map<String, Location> found = new LinkedHashMap<>();
        if (trees != null) {
            Set<CompilationUnitTree> units = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Element root : round.getRootElements()) {
                TreePath path = trees.getPath(root);
                if (path == null || !units.add(path.getCompilationUnit())) {
                    continue;
                }
                CompilationUnitTree unit = path.getCompilationUnit();
                new TreePathScanner<Void, Void>() {
                    @Override
                    public Void visitIdentifier(IdentifierTree node, Void unused) {
                        String name = node.getName().toString();
                        if (ProjectionName.isCandidate(name)) {
                            found.putIfAbsent(name, new Location(node, unit, root));
                        }
                        return super.visitIdentifier(node, unused);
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

    /** @return {@code true} when the candidate was handled (generated, rejected or reported). */
    private boolean processCandidate(String name, Location location) {
        if (handled.contains(name) || registry.contains(name)) {
            return true;
        }
        if (declaredTypes.contains(name)) {
            handled.add(name); // a hand-written class that happens to start with DTO
            return true;
        }
        lookupEntitiesOnClasspath(name);
        ProjectionName.Parsed parsed = ProjectionName.parse(name, entities.keySet());
        switch (parsed) {
            case ProjectionName.Parsed.Ok ok -> {
                handled.add(name);
                generate(name, ok, false, location, null);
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
            ProjectionName.Parsed parsed = ProjectionName.parse(name, Set.of());
            if (parsed instanceof ProjectionName.Parsed.NotACandidate) {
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
                    entities.putIfAbsent(simple, type.getQualifiedName().toString());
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

    private void generate(String recordName, ProjectionName.Parsed.Ok parsed, boolean isAlias, Location location, Alias alias) {
        TypeElement entityType = processingEnv.getElementUtils().getTypeElement(entities.get(parsed.entityName()));
        if (entityType == null) {
            report(Diagnostic.Kind.ERROR, "Entity " + parsed.entityName() + " cannot be loaded", location, alias);
            return;
        }
        EntityModel model = new EntityIntrospector(processingEnv.getElementUtils(), policy).introspect(entityType);
        ProjectionResolver.Resolution resolution = ProjectionResolver.resolve(parsed, model);
        if (!resolution.valid()) {
            resolution.problems().forEach(problem -> report(Diagnostic.Kind.ERROR, recordName + ": " + problem, location, alias));
            return;
        }
        String qualified = model.packageName().isEmpty() ? recordName : model.packageName() + "." + recordName;
        ProjectionRegistry.Entry entry = new ProjectionRegistry.Entry(recordName, qualified, model.qualifiedName(),
                resolution.properties().stream().map(EntityProperty::name).toList(), resolution.key(), isAlias);
        ProjectionRegistry.Outcome outcome = registry.register(entry);
        if (outcome instanceof ProjectionRegistry.Outcome.Duplicate duplicate) {
            String message = recordName + " describes the same projection as " + duplicate.existing().name()
                    + " (" + String.join(", ", duplicate.existing().properties()) + "): use " + duplicate.existing().name()
                    + " to avoid duplicate bytecode";
            report(duplicatesAreErrors ? Diagnostic.Kind.ERROR : Diagnostic.Kind.WARNING, message, location, alias);
            if (duplicatesAreErrors) {
                return;
            }
        } else if (outcome instanceof ProjectionRegistry.Outcome.AlreadyRegistered) {
            return;
        }
        String source = RecordGenerator.generate(recordName, parsed, resolution, mergeNulls);
        try {
            JavaFileObject file = processingEnv.getFiler().createSourceFile(qualified, entityType);
            try (Writer writer = file.openWriter()) {
                writer.write(source);
            }
            processingEnv.getMessager().printMessage(Diagnostic.Kind.NOTE,
                    "VTP generated " + qualified + " (" + String.join(", ", entry.properties()) + ")");
        } catch (FilerException alreadyCreated) {
            // generated by a previous round: the registry already knows it
        } catch (IOException io) {
            report(Diagnostic.Kind.ERROR, "Cannot write " + qualified + ": " + io.getMessage(), location, alias);
        }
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
            processingEnv.getMessager().printMessage(kind, message, alias.element(), alias.mirror());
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
