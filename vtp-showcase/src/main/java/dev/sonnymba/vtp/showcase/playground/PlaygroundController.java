package dev.sonnymba.vtp.showcase.playground;

import dev.sonnymba.vtp.showcase.playground.PlaygroundDtos.CompileRequest;
import dev.sonnymba.vtp.showcase.playground.PlaygroundDtos.CompileResponse;
import dev.sonnymba.vtp.showcase.playground.PlaygroundDtos.Preset;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/playground")
@Tag(name = "Playground", description = "Runs the real VTP annotation processor on pasted sources")
public class PlaygroundController {

    private final PlaygroundService service;
    private final PresetCatalog presets;

    public PlaygroundController(PlaygroundService service, PresetCatalog presets) {
        this.service = service;
        this.presets = presets;
    }

    @PostMapping("/compile")
    @Operation(summary = "Analyse sources and generate projections",
            description = "javac -proc:only with the VTP processor: returns generated records, diagnostics with positions and the registry")
    public CompileResponse compile(@Valid @RequestBody CompileRequest request) {
        return service.compile(request);
    }

    @GetMapping("/presets")
    @Operation(summary = "Ready-made examples")
    public List<Preset> presets() {
        return presets.all();
    }

    @GetMapping("/presets/{id}")
    public ResponseEntity<Preset> preset(@PathVariable String id) {
        return ResponseEntity.of(presets.find(id));
    }
}
