import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;

/**
 * Lower bound for compile_bench.sh: writes, in the first round, the records VTP generated
 * (read from {@code -Areplay.dir=...}) without looking at the code at all. Any annotation
 * processor that generates these 200 sources pays at least this: a second processing round,
 * the Filer checks and the parsing of the new files. {@code vtp - replay} is the cost of VTP's
 * own analysis.
 */
public class ReplayProcessor extends AbstractProcessor {

    private boolean done;

    @Override
    public Set<String> getSupportedAnnotationTypes() {
        return Set.of("*");
    }

    @Override
    public Set<String> getSupportedOptions() {
        return Set.of("replay.dir");
    }

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
        if (done) {
            return false;
        }
        done = true;
        Path dir = Path.of(processingEnv.getOptions().get("replay.dir"));
        try (Stream<Path> walk = Files.walk(dir)) {
            List<Path> files = walk.filter(p -> p.toString().endsWith(".java")).sorted().toList();
            for (Path file : files) {
                String name = dir.relativize(file).toString().replace(java.io.File.separatorChar, '.').replaceAll("\\.java$", "");
                try (Writer writer = processingEnv.getFiler().createSourceFile(name).openWriter()) {
                    writer.write(Files.readString(file));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return false;
    }
}
