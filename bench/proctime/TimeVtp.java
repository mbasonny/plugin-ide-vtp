import java.lang.management.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import javax.annotation.processing.*;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import javax.tools.*;

/**
 * Main-thread CPU time spent inside {@code VtpProcessor} (init + process, Filer calls included) and in the
 * whole {@code -proc:only} javac task, for {@code n} compilations of the synthetic code base in one JVM.
 * Thread CPU time is less sensitive than wall time to other processes on a shared machine.
 *
 * <p>{@code java TimeVtp <vtp-processor.jar> <vtp-annotations.jar> <source dir> <n> <temp dir>}: one line
 * per compilation, {@code index processor-ms javac-ms}. Iteration 0 is the cold-JVM case.</p>
 */
public class TimeVtp {
    public static void main(String[] a) throws Exception {
        Path jar = Path.of(a[0]); String ann = a[1]; Path src = Path.of(a[2]); int n = Integer.parseInt(a[3]);
        List<Path> files; try (var w = Files.walk(src)) { files = w.filter(p -> p.toString().endsWith(".java")).sorted().toList(); }
        ThreadMXBean mx = ManagementFactory.getThreadMXBean();
        URLClassLoader cl = new URLClassLoader(new URL[]{jar.toUri().toURL()}, TimeVtp.class.getClassLoader());
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        for (int i = 0; i < n; i++) {
            Processor vtp = (Processor) cl.loadClass("dev.sonnymba.vtp.processor.VtpProcessor").getConstructor().newInstance();
            long[] inProc = {0};
            Processor timed = new Processor() {
                public Set<String> getSupportedOptions() { return vtp.getSupportedOptions(); }
                public Set<String> getSupportedAnnotationTypes() { return vtp.getSupportedAnnotationTypes(); }
                public SourceVersion getSupportedSourceVersion() { return vtp.getSupportedSourceVersion(); }
                public void init(ProcessingEnvironment env) { long t = mx.getCurrentThreadCpuTime(); vtp.init(env); inProc[0] += mx.getCurrentThreadCpuTime() - t; }
                public boolean process(Set<? extends TypeElement> an, RoundEnvironment r) {
                    long t = mx.getCurrentThreadCpuTime(); try { return vtp.process(an, r); } finally { inProc[0] += mx.getCurrentThreadCpuTime() - t; } }
                public Iterable<? extends javax.annotation.processing.Completion> getCompletions(javax.lang.model.element.Element e, javax.lang.model.element.AnnotationMirror m, javax.lang.model.element.ExecutableElement x, String s) { return List.of(); }
            };
            Path out = Files.createTempDirectory(Path.of(a[4]), "o");
            StandardJavaFileManager fm = javac.getStandardFileManager(null, null, null);
            var task = javac.getTask(null, fm, d -> {}, List.of("-d", out.toString(), "-cp", ann, "-proc:only", "-s", out.toString(), "-encoding", "UTF-8"),
                    null, fm.getJavaFileObjectsFromPaths(files));
            task.setProcessors(List.of(timed));
            long t0 = mx.getCurrentThreadCpuTime();
            if (!task.call()) throw new IllegalStateException("failed");
            long total = mx.getCurrentThreadCpuTime() - t0;
            fm.close();
            System.out.printf(java.util.Locale.ROOT, "%d %.1f %.1f%n", i, inProc[0] / 1e6, total / 1e6);
        }
    }
}
