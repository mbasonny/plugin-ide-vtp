package dev.sonnymba.vtp.showcase.playground;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Resolves the jar (or classes directory) of a type to a plain file usable by javac. When the
 * application runs as a Spring Boot fat jar, nested jars are copied once to a temp file.
 */
final class CompileClasspath {

    private CompileClasspath() {
    }

    static Path of(Class<?> type) {
        URL location = type.getProtectionDomain().getCodeSource().getLocation();
        try {
            if ("file".equals(location.getProtocol())) {
                return Path.of(location.toURI());
            }
            Path copy = Files.createTempFile("vtp-cp-", ".jar");
            copy.toFile().deleteOnExit();
            try (InputStream in = location.openStream()) {
                Files.copy(in, copy, StandardCopyOption.REPLACE_EXISTING);
            }
            return copy;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot resolve classpath entry of " + type.getName(), e);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot resolve classpath entry of " + type.getName(), e);
        }
    }
}
