package dev.sonnymba.vtp.processor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Validates a parsed projection against its entity: unknown, duplicated or blacklisted fields,
 * navigation paths ({@code Client__nom}) and associations.
 */
public final class ProjectionResolver {

    private ProjectionResolver() {
    }

    /** A nested projection declared by {@code @VtpAlias(nested = "client=DTOClientNom")}. */
    public record Nested(String recordName, String entity) {
    }

    /** A record component. */
    public record Component(String name, Kind kind, List<EntityProperty> chain, String type, String nestedRecord) {

        /** How the component is read from the entity. */
        public enum Kind {
            /** Plain property: {@code source.getNom()}. */
            SIMPLE,
            /** Null-safe navigation: {@code Client__nom}, read-only. */
            FLATTENED,
            /** To-one association mapped through a nested projection, read-only. */
            NESTED_ONE,
            /** To-many association mapped through {@code ofAll()} of a nested projection, read-only. */
            NESTED_MANY
        }

        public Component {
            chain = List.copyOf(chain);
        }

        public EntityProperty property() {
            return chain.get(0);
        }

        /** Registry descriptor: {@code nom}, {@code client.nom}, {@code client>DTOClientNom}. */
        public String descriptor() {
            return switch (kind) {
                case SIMPLE -> name;
                case FLATTENED -> String.join(".", chain.stream().map(EntityProperty::name).toList());
                case NESTED_ONE, NESTED_MANY -> property().name() + ">" + nestedRecord;
            };
        }

        public boolean writable() {
            return kind == Kind.SIMPLE && property().writable();
        }
    }

    /** Outcome of the validation. Exactly one of {@code components} / {@code problems} is meaningful. */
    public record Resolution(String typeName, EntityModel entity, List<Component> components, List<String> problems) {

        public Resolution {
            components = List.copyOf(components);
            problems = List.copyOf(problems);
        }

        public boolean valid() {
            return problems.isEmpty();
        }

        public List<String> descriptors() {
            return components.stream().map(Component::descriptor).toList();
        }

        /** Registry key: entity + set of component descriptors. */
        public String key() {
            return entity.qualifiedName() + "#" + String.join(",", descriptors().stream().sorted().toList());
        }
    }

    public static Resolution resolve(ProjectionName.Parsed.Ok parsed, EntityModel entity) {
        return resolve(parsed, entity, name -> Optional.empty(), Map.of());
    }

    /**
     * @param models resolves the model of an entity or value type by qualified name (navigation)
     * @param nested nested projections by association name
     */
    public static Resolution resolve(ProjectionName.Parsed.Ok parsed, EntityModel entity,
                                     Function<String, Optional<EntityModel>> models, Map<String, Nested> nested) {
        List<String> problems = new ArrayList<>();
        List<Component> components = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Map<String, Nested> unused = new LinkedHashMap<>(nested);
        for (int i = 0; i < parsed.properties().size(); i++) {
            String name = parsed.properties().get(i);
            String segment = parsed.segments().get(i);
            if (!seen.add(name)) {
                problems.add("Field '" + name + "' is projected twice in " + parsed.typeName());
                continue;
            }
            List<String> path = ProjectionName.path(segment);
            if (path.isEmpty()) {
                problems.add("Invalid navigation '" + segment + "': use one double underscore between fields, e.g. Client__nom");
                continue;
            }
            if (path.size() > 1) {
                flatten(segment, name, path, entity, models, parsed.typeName(), problems).ifPresent(components::add);
                continue;
            }
            Optional<EntityProperty> property = entity.property(name);
            if (property.isEmpty()) {
                problems.add(unknown(segment, name, entity, parsed.segments(), i));
                continue;
            }
            EntityProperty p = property.get();
            Optional<String> access = checkAccess(p, entity, "");
            if (access.isPresent()) {
                problems.add(access.get());
                continue;
            }
            if (p.isAssociation()) {
                Nested n = unused.remove(name);
                if (n == null || p.association() == EntityProperty.Association.UNSUPPORTED) {
                    problems.add(rawAssociation(p, entity, parsed.typeName(), models));
                } else if (!n.entity().equals(p.target())) {
                    problems.add("Nested projection " + n.recordName() + " of '" + name + "' projects " + simple(n.entity())
                            + " but the field holds " + simple(p.target()));
                } else if (p.association() == EntityProperty.Association.ONE) {
                    components.add(new Component(name, Component.Kind.NESTED_ONE, List.of(p), n.recordName(), n.recordName()));
                } else {
                    components.add(new Component(name, Component.Kind.NESTED_MANY, List.of(p),
                            "java.util.List<" + n.recordName() + ">", n.recordName()));
                }
                continue;
            }
            components.add(new Component(name, Component.Kind.SIMPLE, List.of(p), p.type(), null));
        }
        unused.keySet().forEach(key -> problems.add("nested = \"" + key + "=...\" does not match any association projected by "
                + parsed.typeName()));
        return new Resolution(parsed.typeName(), entity, components, problems);
    }

    private static Optional<Component> flatten(String segment, String name, List<String> path, EntityModel root,
                                               Function<String, Optional<EntityModel>> models, String typeName,
                                               List<String> problems) {
        List<EntityProperty> chain = new ArrayList<>();
        EntityModel model = root;
        String via = "";
        for (int step = 0; step < path.size(); step++) {
            String stepName = path.get(step);
            Optional<EntityProperty> property = model.property(stepName);
            if (property.isEmpty()) {
                List<String> known = model.properties().stream().filter(p -> !p.sensitive()).map(EntityProperty::name).toList();
                String hint = Similarity.closest(stepName, known).map(s -> " Did you mean '" + s + "'?").orElse("");
                problems.add("Unknown field '" + stepName + "' on " + model.simpleName() + via + " in '" + segment + "'." + hint
                        + " Available: " + String.join(", ", known));
                return Optional.empty();
            }
            EntityProperty p = property.get();
            Optional<String> access = checkAccess(p, model, via);
            if (access.isPresent()) {
                problems.add(access.get());
                return Optional.empty();
            }
            chain.add(p);
            boolean last = step == path.size() - 1;
            if (last) {
                if (p.isAssociation()) {
                    problems.add(rawAssociation(p, model, typeName, models));
                    return Optional.empty();
                }
                break;
            }
            if (p.association() == EntityProperty.Association.MANY || p.association() == EntityProperty.Association.UNSUPPORTED) {
                problems.add("Cannot flatten through '" + p.name() + "' of " + model.simpleName()
                        + ": it is a collection of " + simple(p.target()) + ". Nest a projection instead: @VtpAlias(..., nested = \""
                        + p.name() + "=DTO" + simple(p.target()) + "...\")");
                return Optional.empty();
            }
            Optional<EntityModel> next = p.target() == null ? Optional.empty() : models.apply(p.target());
            if (next.isEmpty()) {
                problems.add("Cannot navigate into '" + p.name() + "' of " + model.simpleName() + " (" + RecordGenerator.simplify(p.type())
                        + "): only @VtpEntity types and user value types (embeddables, records, enums) can be navigated");
                return Optional.empty();
            }
            via = " (via " + String.join(".", chain.stream().map(EntityProperty::name).toList()) + ")";
            model = next.get();
        }
        EntityProperty leaf = chain.get(chain.size() - 1);
        return Optional.of(new Component(name, Component.Kind.FLATTENED, chain, boxed(leaf.type()), null));
    }

    private static Optional<String> checkAccess(EntityProperty p, EntityModel model, String via) {
        if (p.sensitive()) {
            return Optional.of("Field '" + p.name() + "' of " + model.simpleName() + via
                    + " is blacklisted as sensitive and cannot be projected (VTP security policy)");
        }
        if (p.getter() == null) {
            return Optional.of("Field '" + p.name() + "' of " + model.simpleName() + via
                    + " has no public getter (write one, or use Lombok @Getter/@Data)");
        }
        return Optional.empty();
    }

    private static String rawAssociation(EntityProperty p, EntityModel owner, String typeName,
                                         Function<String, Optional<EntityModel>> models) {
        String target = simple(p.target());
        String example = models.apply(p.target()).flatMap(m -> m.properties().stream()
                        .filter(q -> !q.sensitive() && !q.isAssociation() && q.getter() != null && !q.readOnly())
                        .map(EntityProperty::name).findFirst())
                .orElse("nom");
        String segment = ProjectionName.toSegment(p.name());
        String step = ProjectionName.toSegment(example);
        String flattened = segment + ProjectionName.PATH + Character.toLowerCase(step.charAt(0)) + step.substring(1);
        String nestedExample = "@VtpAlias(name = \"...\", target = \"" + typeName + "\", nested = \"" + p.name() + "=DTO" + target
                + ProjectionName.toSegment(example) + "\")";
        return switch (p.association()) {
            case ONE -> "Field '" + p.name() + "' of " + owner.simpleName() + " is an association to @VtpEntity " + target
                    + ": copying the entity would leak all its fields, trigger lazy loading and loop in JSON. Flatten it with '"
                    + flattened + "' (component " + ProjectionName.toPropertyName(flattened) + ") or nest a projection: " + nestedExample;
            case MANY -> "Field '" + p.name() + "' of " + owner.simpleName() + " is a collection of @VtpEntity " + target
                    + ": copying it would leak entities, trigger lazy loading and loop in JSON. Nest a projection: " + nestedExample;
            default -> "Field '" + p.name() + "' of " + owner.simpleName() + " holds @VtpEntity " + target
                    + " inside a Map, an array or an Optional, which VTP cannot project: flatten scalar fields or expose a List";
        };
    }

    private static String unknown(String segment, String name, EntityModel entity, List<String> segments, int index) {
        List<String> known = entity.properties().stream().filter(p -> !p.sensitive()).map(EntityProperty::name).toList();
        String hint = Similarity.closest(name, known)
                .map(s -> " Did you mean '" + ProjectionName.toSegment(s) + "' (" + s + ")?")
                .orElse("");
        if (index > 0) {
            // DTOClientNomComplet: "Nom" + "Complet" may be the compound field nomComplet
            String joined = ProjectionName.toPropertyName(segments.get(index - 1) + "_" + segment);
            if (known.contains(joined)) {
                hint = " Compound fields need an underscore: write '" + ProjectionName.toSegment(joined) + "' for " + joined + ".";
            }
        }
        return "Unknown field '" + segment + "' (" + name + ") on entity " + entity.simpleName() + "." + hint
                + " Available: " + String.join(", ", known);
    }

    private static String simple(String qualified) {
        return qualified == null ? "?" : qualified.substring(qualified.lastIndexOf('.') + 1);
    }

    private static String boxed(String type) {
        return switch (type) {
            case "int" -> "java.lang.Integer";
            case "long" -> "java.lang.Long";
            case "boolean" -> "java.lang.Boolean";
            case "double" -> "java.lang.Double";
            case "float" -> "java.lang.Float";
            case "short" -> "java.lang.Short";
            case "byte" -> "java.lang.Byte";
            case "char" -> "java.lang.Character";
            default -> type;
        };
    }
}
