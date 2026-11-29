package dev.sonnymba.vtp.showcase.registry;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes the compile-time registry of this application (META-INF/vtp/projections.idx). */
@RestController
@Tag(name = "Registry", description = "Projections generated when this application was compiled")
public class RegistryController {

    public record Projection(String name, String qualifiedName, String entity, List<String> properties, boolean alias) {
    }

    private final List<Projection> projections;

    public RegistryController() {
        this.projections = load();
    }

    @GetMapping("/api/registry")
    @Operation(summary = "Compile-time registry of the showcase")
    public List<Projection> registry() {
        return projections;
    }

    static List<Projection> parse(String index) {
        return index.lines()
                .filter(l -> !l.isBlank() && !l.startsWith("#"))
                .map(l -> {
                    String[] kv = l.split("=", 2);
                    String[] parts = kv[1].split("\\|");
                    return new Projection(kv[0], parts[0], parts[1], Arrays.asList(parts[2].split(",")), "alias".equals(parts[3]));
                })
                .toList();
    }

    private static List<Projection> load() {
        try (InputStream in = RegistryController.class.getClassLoader().getResourceAsStream("META-INF/vtp/projections.idx")) {
            return in == null ? List.of() : parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
