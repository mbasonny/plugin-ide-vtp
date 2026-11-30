package dev.sonnymba.vtp.processor;

import java.util.List;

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
        return type.indexOf("java.lang.") < 0 ? type : JAVA_LANG.matcher(type).replaceAll("");
    }

    private static final java.util.regex.Pattern JAVA_LANG = java.util.regex.Pattern.compile("\\bjava\\.lang\\.(?=[A-Z])");

    /**
     * @param recordName  simple name of the generated record (canonical name or alias)
     * @param resolution  validated projection
     * @param mergeNulls  when {@code false} (default) {@code merge()} ignores {@code null} components
     */
    public static String generate(String recordName, ProjectionName.Parsed.Ok parsed, ProjectionResolver.Resolution resolution, boolean mergeNulls) {
        EntityModel entity = resolution.entity();
        List<ProjectionResolver.Component> props = resolution.components();
        String e = entity.simpleName();
        StringBuilder src = new StringBuilder();
        if (!entity.packageName().isEmpty()) {
            src.append("package ").append(entity.packageName()).append(";\n\n");
        }
        String fields = String.join(", ", resolution.descriptors());
        src.append("/**\n")
                .append(" * Virtual Type Projection of {@link ").append(e).append("}: ").append(fields).append(".\n")
                .append(" * <p>Generated at compile time from the name {@code ").append(parsed.typeName()).append("}. Do not edit.</p>\n")
                .append(" */\n");
        src.append("@javax.annotation.processing.Generated(value = \"").append(GENERATOR)
                .append("\", comments = \"").append(parsed.typeName()).append("\")\n");
        src.append("public record ").append(recordName).append("(");
        for (int i = 0; i < props.size(); i++) {
            ProjectionResolver.Component c = props.get(i);
            src.append(i == 0 ? "\n        " : ",\n        ");
            if (c.kind() == ProjectionResolver.Component.Kind.SIMPLE) {
                for (String constraint : c.property().constraints()) {
                    src.append(constraint).append(' ');
                }
            }
            src.append(simplify(c.type())).append(' ').append(c.name());
        }
        src.append(") {\n\n");

        // of()
        src.append("    /** Extraction (factory): copies the projected fields of {@code source}; {@code null} gives {@code null}. */\n")
                .append("    public static ").append(recordName).append(" of(").append(e).append(" source) {\n")
                .append("        if (source == null) {\n            return null;\n        }\n")
                .append("        return new ").append(recordName).append("(");
        for (int i = 0; i < props.size(); i++) {
            src.append(i == 0 ? "\n                " : ",\n                ").append(read(props.get(i)));
        }
        src.append(");\n    }\n\n");

        // of(Optional)
        src.append("    /** Extraction from a repository lookup. */\n")
                .append("    public static ").append(recordName).append(" of(java.util.Optional<? extends ").append(e).append("> source) {\n")
                .append("        return source == null ? null : source.map(").append(recordName).append("::of).orElse(null);\n")
                .append("    }\n\n");

        // ofAll()
        src.append("    /** Extraction of a collection, preserving iteration order; {@code null} gives an empty list. */\n")
                .append("    public static java.util.List<").append(recordName).append("> ofAll(java.lang.Iterable<? extends ").append(e).append("> sources) {\n")
                .append("        java.util.List<").append(recordName)
                .append("> out = new java.util.ArrayList<>(sources instanceof java.util.Collection<?> c ? c.size() : 10);\n")
                .append("        if (sources != null) {\n")
                .append("            for (").append(e).append(" source : sources) {\n")
                .append("                out.add(of(source));\n")
                .append("            }\n        }\n")
                .append("        return java.util.Collections.unmodifiableList(out);\n    }\n");

        List<ProjectionResolver.Component> writable = props.stream().filter(ProjectionResolver.Component::writable).toList();
        List<String> skipped = props.stream().filter(c -> !c.writable()).map(ProjectionResolver.Component::name).toList();

        // toEntity()
        if (entity.instantiable()) {
            src.append("\n    /** Downward conversion: builds a new entity (protected fields such as ids, associations and flattened fields are never copied). */\n")
                    .append("    public ").append(e).append(" toEntity() {\n")
                    .append("        ").append(e).append(" entity = new ").append(e).append("();\n");
            for (ProjectionResolver.Component c : writable) {
                src.append("        entity.").append(c.property().setter()).append("(this.").append(c.name()).append(");\n");
            }
            if (!skipped.isEmpty()) {
                src.append("        // not written (protected, read-only, association or flattened): ").append(String.join(", ", skipped)).append('\n');
            }
            src.append("        return entity;\n    }\n");
        }

        // merge()
        if (entity.mutable()) {
            src.append("\n    /**\n")
                    .append("     * Targeted update: overwrites only the fields carried by this projection")
                    .append(mergeNulls ? "" : " that are not {@code null}").append(".\n")
                    .append("     * Technical identifiers, creation dates and associations are never modified (sanitised merge).\n")
                    .append("     */\n")
                    .append("    public ").append(e).append(" merge(").append(e).append(" target) {\n")
                    .append("        java.util.Objects.requireNonNull(target, \"target\");\n");
            for (ProjectionResolver.Component c : writable) {
                EntityProperty p = c.property();
                if (p.primitive() || mergeNulls) {
                    src.append("        target.").append(p.setter()).append("(this.").append(c.name()).append(");\n");
                } else {
                    src.append("        if (this.").append(c.name()).append(" != null) {\n")
                            .append("            target.").append(p.setter()).append("(this.").append(c.name()).append(");\n")
                            .append("        }\n");
                }
            }
            if (!skipped.isEmpty()) {
                src.append("        // sanitised, never merged: ").append(String.join(", ", skipped)).append('\n');
            }
            src.append("        return target;\n    }\n");
        }
        src.append("}\n");
        return src.toString();
    }

    /** Java expression reading a component from {@code source}. */
    static String read(ProjectionResolver.Component c) {
        EntityProperty first = c.property();
        return switch (c.kind()) {
            case SIMPLE -> first.read("source");
            case NESTED_ONE -> c.nestedRecord() + ".of(" + first.read("source") + ")";
            case NESTED_MANY -> c.nestedRecord() + ".ofAll(" + first.read("source") + ")";
            case FLATTENED -> {
                // source.getClient() == null ? null : source.getClient().getNom()
                List<String> nullChecks = new java.util.ArrayList<>();
                String owner = "source";
                for (int i = 0; i < c.chain().size() - 1; i++) {
                    owner = c.chain().get(i).read(owner);
                    nullChecks.add(owner + " == null");
                }
                yield String.join(" || ", nullChecks) + " ? null : " + c.chain().get(c.chain().size() - 1).read(owner);
            }
        };
    }
}
