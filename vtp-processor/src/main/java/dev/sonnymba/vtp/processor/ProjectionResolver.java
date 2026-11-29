package dev.sonnymba.vtp.processor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Validates a parsed projection against its entity: unknown, duplicated or blacklisted fields. */
public final class ProjectionResolver {

    private ProjectionResolver() {
    }

    /** Outcome of the validation. Exactly one of {@code properties} / {@code problems} is meaningful. */
    public record Resolution(String typeName, EntityModel entity, List<EntityProperty> properties, List<String> problems) {

        public Resolution {
            properties = List.copyOf(properties);
            problems = List.copyOf(problems);
        }

        public boolean valid() {
            return problems.isEmpty();
        }

        /** Registry key: entity + ordered set of properties. */
        public String key() {
            return entity.qualifiedName() + "#" + String.join(",", properties.stream().map(EntityProperty::name).sorted().toList());
        }
    }

    public static Resolution resolve(ProjectionName.Parsed.Ok parsed, EntityModel entity) {
        List<String> problems = new ArrayList<>();
        List<EntityProperty> properties = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<String> known = entity.properties().stream().filter(p -> !p.sensitive()).map(EntityProperty::name).toList();
        for (int i = 0; i < parsed.properties().size(); i++) {
            String name = parsed.properties().get(i);
            String segment = parsed.segments().get(i);
            if (!seen.add(name)) {
                problems.add("Field '" + name + "' is projected twice in " + parsed.typeName());
                continue;
            }
            Optional<EntityProperty> property = entity.property(name);
            if (property.isEmpty()) {
                String hint = Similarity.closest(name, known)
                        .map(s -> " Did you mean '" + ProjectionName.toSegment(s) + "' (" + s + ")?")
                        .orElse("");
                problems.add("Unknown field '" + segment + "' (" + name + ") on entity " + entity.simpleName() + "." + hint
                        + " Available: " + String.join(", ", known));
                continue;
            }
            EntityProperty p = property.get();
            if (p.sensitive()) {
                problems.add("Field '" + name + "' of " + entity.simpleName()
                        + " is blacklisted as sensitive and cannot be projected (VTP security policy)");
                continue;
            }
            if (p.getter() == null) {
                problems.add("Field '" + name + "' of " + entity.simpleName() + " has no public getter");
                continue;
            }
            properties.add(p);
        }
        return new Resolution(parsed.typeName(), entity, properties, problems);
    }
}
