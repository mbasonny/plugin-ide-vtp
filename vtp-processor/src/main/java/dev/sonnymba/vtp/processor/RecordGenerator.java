package dev.sonnymba.vtp.processor;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Renders the Java source of a virtual projection record with its transfer methods:
 * {@code of(entity)}, {@code ofAll(entities)}, {@code toEntity()} and {@code merge(entity)}.
 */
public final class RecordGenerator {

    public static final String GENERATOR = "dev.sonnymba.vtp.processor.VtpProcessor";

    private RecordGenerator() {
    }

    /** {@code java.lang.String} becomes {@code String}; other packages stay fully qualified. */
    static String simplify(String type) {
        return type.replaceAll("\\bjava\\.lang\\.(?=[A-Z])", "");
    }

    /**
     * @param recordName  simple name of the generated record (canonical name or alias)
     * @param resolution  validated projection
     * @param mergeNulls  when {@code false} (default) {@code merge()} ignores {@code null} components
     */
    public static String generate(String recordName, ProjectionName.Parsed.Ok parsed, ProjectionResolver.Resolution resolution, boolean mergeNulls) {
        EntityModel entity = resolution.entity();
        List<EntityProperty> props = resolution.properties();
        String e = entity.simpleName();
        StringBuilder src = new StringBuilder();
        if (!entity.packageName().isEmpty()) {
            src.append("package ").append(entity.packageName()).append(";\n\n");
        }
        String fields = props.stream().map(EntityProperty::name).collect(Collectors.joining(", "));
        src.append("/**\n")
                .append(" * Virtual Type Projection of {@link ").append(e).append("}: ").append(fields).append(".\n")
                .append(" * <p>Generated at compile time from the name {@code ").append(parsed.typeName()).append("}. Do not edit.</p>\n")
                .append(" */\n");
        src.append("@javax.annotation.processing.Generated(value = \"").append(GENERATOR)
                .append("\", comments = \"").append(parsed.typeName()).append("\")\n");
        src.append("public record ").append(recordName).append("(");
        for (int i = 0; i < props.size(); i++) {
            EntityProperty p = props.get(i);
            src.append(i == 0 ? "\n        " : ",\n        ");
            for (String c : p.constraints()) {
                src.append(c).append(' ');
            }
            src.append(simplify(p.type())).append(' ').append(p.name());
        }
        src.append(") {\n\n");

        // of()
        src.append("    /** Extraction (factory): copies the projected fields of {@code source}; {@code null} gives {@code null}. */\n")
                .append("    public static ").append(recordName).append(" of(").append(e).append(" source) {\n")
                .append("        if (source == null) {\n            return null;\n        }\n")
                .append("        return new ").append(recordName).append("(")
                .append(props.stream().map(p -> "source." + p.getter() + "()").collect(Collectors.joining(", ")))
                .append(");\n    }\n\n");

        // of(Optional)
        src.append("    /** Extraction from a repository lookup. */\n")
                .append("    public static ").append(recordName).append(" of(java.util.Optional<? extends ").append(e).append("> source) {\n")
                .append("        return source == null ? null : source.map(").append(recordName).append("::of).orElse(null);\n")
                .append("    }\n\n");

        // ofAll()
        src.append("    /** Extraction of a collection, preserving iteration order. */\n")
                .append("    public static java.util.List<").append(recordName).append("> ofAll(java.lang.Iterable<? extends ").append(e).append("> sources) {\n")
                .append("        java.util.List<").append(recordName).append("> out = new java.util.ArrayList<>();\n")
                .append("        if (sources != null) {\n")
                .append("            for (").append(e).append(" source : sources) {\n")
                .append("                out.add(of(source));\n")
                .append("            }\n        }\n")
                .append("        return java.util.Collections.unmodifiableList(out);\n    }\n");

        List<EntityProperty> writable = props.stream().filter(EntityProperty::writable).toList();
        List<String> skipped = props.stream().filter(p -> !p.writable()).map(EntityProperty::name).toList();

        // toEntity()
        if (entity.instantiable()) {
            src.append("\n    /** Downward conversion: builds a new entity (protected fields such as ids are never copied). */\n")
                    .append("    public ").append(e).append(" toEntity() {\n")
                    .append("        ").append(e).append(" entity = new ").append(e).append("();\n");
            for (EntityProperty p : writable) {
                src.append("        entity.").append(p.setter()).append("(this.").append(p.name()).append(");\n");
            }
            if (!skipped.isEmpty()) {
                src.append("        // not written (protected or read-only): ").append(String.join(", ", skipped)).append('\n');
            }
            src.append("        return entity;\n    }\n");
        }

        // merge()
        src.append("\n    /**\n")
                .append("     * Targeted update: overwrites only the fields carried by this projection")
                .append(mergeNulls ? "" : " that are not {@code null}").append(".\n")
                .append("     * Technical identifiers and creation dates are never modified (sanitised merge).\n")
                .append("     */\n")
                .append("    public ").append(e).append(" merge(").append(e).append(" target) {\n")
                .append("        java.util.Objects.requireNonNull(target, \"target\");\n");
        for (EntityProperty p : writable) {
            if (p.primitive() || mergeNulls) {
                src.append("        target.").append(p.setter()).append("(this.").append(p.name()).append(");\n");
            } else {
                src.append("        if (this.").append(p.name()).append(" != null) {\n")
                        .append("            target.").append(p.setter()).append("(this.").append(p.name()).append(");\n")
                        .append("        }\n");
            }
        }
        if (!skipped.isEmpty()) {
            src.append("        // sanitised, never merged: ").append(String.join(", ", skipped)).append('\n');
        }
        src.append("        return target;\n    }\n}\n");
        return src.toString();
    }
}
