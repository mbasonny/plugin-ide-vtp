package dev.sonnymba.vtp.showcase.playground;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

/** Request / response types of the playground API (classic hand-written records: they are not projections). */
public final class PlaygroundDtos {

    private PlaygroundDtos() {
    }

    /**
     * @param entity     source of the {@code @VtpEntity} class
     * @param usage      source of a class using projections by name
     * @param blacklist  extra blacklisted properties, comma separated (optional)
     * @param mergeNulls whether {@code merge()} overwrites with {@code null}
     */
    public record CompileRequest(@NotBlank String entity, @NotBlank String usage, String blacklist, Boolean mergeNulls) {
    }

    public record Diagnostic(String kind, String message, String file, long line, long column, long start, long end) {
    }

    public record GeneratedRecord(String name, String qualifiedName, String source) {
    }

    public record RegistryLine(String name, String entity, List<String> properties, boolean alias) {
    }

    public record CompileResponse(boolean success, long durationMs, List<GeneratedRecord> generated,
                                  List<Diagnostic> diagnostics, List<RegistryLine> registry) {
    }

    public record Preset(String id, String title, String description, String entity, String usage) {
    }
}
