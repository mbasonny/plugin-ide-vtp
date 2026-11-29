package dev.sonnymba.vtp.showcase.playground;

import dev.sonnymba.vtp.annotations.VtpEntity;
import dev.sonnymba.vtp.processor.VtpProcessor;
import dev.sonnymba.vtp.showcase.playground.PlaygroundDtos.CompileRequest;
import dev.sonnymba.vtp.showcase.playground.PlaygroundDtos.CompileResponse;
import dev.sonnymba.vtp.showcase.playground.PlaygroundDtos.Diagnostic;
import dev.sonnymba.vtp.showcase.playground.PlaygroundDtos.GeneratedRecord;
import dev.sonnymba.vtp.showcase.playground.PlaygroundDtos.RegistryLine;
import dev.sonnymba.vtp.tooling.VtpCompiler;
import jakarta.validation.constraints.NotBlank;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Runs the real VTP processor on pasted sources with javac in {@code -proc:only} mode:
 * sources are analysed and records generated in memory; no bytecode is produced and no
 * submitted code is ever loaded or executed.
 */
@Service
public class PlaygroundService implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(PlaygroundService.class);

    private final PlaygroundProperties properties;
    private final Semaphore permits;
    private final ExecutorService executor;
    private volatile VtpCompiler compiler;

    public PlaygroundService(PlaygroundProperties properties) {
        this.properties = properties;
        this.permits = new Semaphore(Math.max(1, properties.maxConcurrent()));
        this.executor = Executors.newFixedThreadPool(Math.max(1, properties.maxConcurrent()), r -> {
            Thread t = new Thread(r, "vtp-playground");
            t.setDaemon(true);
            return t;
        });
    }

    private VtpCompiler compiler() {
        if (compiler == null) {
            synchronized (this) {
                if (compiler == null) {
                    compiler = new VtpCompiler(List.of(CompileClasspath.of(VtpEntity.class), CompileClasspath.of(NotBlank.class)));
                }
            }
        }
        return compiler;
    }

    public CompileResponse compile(CompileRequest request) {
        checkSize("entity", request.entity());
        checkSize("usage", request.usage());
        if (!permits.tryAcquire()) {
            throw new PlaygroundLimitException(HttpStatus.TOO_MANY_REQUESTS, "Le compilateur est occupé, réessayez dans un instant");
        }
        try {
            Map<String, String> options = new LinkedHashMap<>();
            if (request.blacklist() != null && !request.blacklist().isBlank()) {
                options.put(VtpProcessor.OPT_BLACKLIST, request.blacklist().replaceAll("[^A-Za-z0-9_,]", ""));
            }
            if (Boolean.TRUE.equals(request.mergeNulls())) {
                options.put(VtpProcessor.OPT_MERGE_NULLS, "true");
            }
            List<VtpCompiler.Source> sources = List.of(VtpCompiler.Source.of(request.entity()), VtpCompiler.Source.of(request.usage()));
            if (sources.get(0).path().equals(sources.get(1).path())) {
                throw new PlaygroundLimitException(HttpStatus.BAD_REQUEST, "L'entité et le code d'usage doivent déclarer deux types différents");
            }
            CompletableFuture<VtpCompiler.Result> future = CompletableFuture.supplyAsync(
                    () -> compiler().compile(sources, options, VtpCompiler.Mode.GENERATE_ONLY), executor);
            VtpCompiler.Result result = future.get(properties.timeout().toMillis(), TimeUnit.MILLISECONDS);
            return toResponse(result, sources);
        } catch (TimeoutException e) {
            throw new PlaygroundLimitException(HttpStatus.REQUEST_TIMEOUT, "Compilation trop longue (limite " + properties.timeout().toSeconds() + " s)");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PlaygroundLimitException(HttpStatus.SERVICE_UNAVAILABLE, "Compilation interrompue");
        } catch (ExecutionException e) {
            log.warn("Playground compilation failed", e.getCause());
            throw new PlaygroundLimitException(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur interne du compilateur");
        } finally {
            permits.release();
        }
    }

    private CompileResponse toResponse(VtpCompiler.Result result, List<VtpCompiler.Source> sources) {
        String entityFile = sources.get(0).path();
        List<Diagnostic> diagnostics = result.problems().stream()
                .filter(p -> !p.kind().equals("NOTE"))
                .map(p -> new Diagnostic(p.kind(), p.message().replace("[VTP] ", ""),
                        p.source() == null ? null : (p.source().equals(entityFile) ? "entity" : "usage"),
                        p.line(), p.column(), p.start(), p.end()))
                .toList();
        List<GeneratedRecord> generated = result.generated().stream()
                .map(g -> new GeneratedRecord(g.qualifiedName().substring(g.qualifiedName().lastIndexOf('.') + 1), g.qualifiedName(), g.content()))
                .toList();
        List<RegistryLine> registry = result.registry().stream()
                .map(e -> new RegistryLine(e.name(), e.entity(), e.properties(), e.alias()))
                .toList();
        return new CompileResponse(result.success(), result.durationMs(), generated, diagnostics, registry);
    }

    private void checkSize(String field, String value) {
        if (value != null && value.length() > properties.maxSourceChars()) {
            throw new PlaygroundLimitException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "Le champ '" + field + "' dépasse " + properties.maxSourceChars() + " caractères");
        }
    }

    @Override
    public void destroy() {
        executor.shutdownNow();
    }
}
