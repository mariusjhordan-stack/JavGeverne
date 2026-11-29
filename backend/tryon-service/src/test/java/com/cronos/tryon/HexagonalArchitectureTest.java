package com.cronos.tryon;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Keeps the dependencies pointing inwards: infrastructure → application → domain, never the other way.
 * Reads the import lines of the sources, so it needs no extra library.
 */
class HexagonalArchitectureTest {

    private static final Path ROOT = Path.of("src/main/java/com/cronos/tryon");

    @Test
    void domainIsPlainJava() throws IOException {
        assertThat(importsIn("domain")).noneMatch(i -> i.startsWith("org.springframework") || i.startsWith("jakarta.")
                || i.startsWith("com.fasterxml") || i.startsWith("javax.imageio") || i.startsWith("java.awt")
                || i.startsWith("com.cronos.tryon.application") || i.startsWith("com.cronos.tryon.infrastructure"));
    }

    @Test
    void applicationDoesNotKnowTheAdapters() throws IOException {
        // Spring is only used here for @Service, @Transactional and @Value; no web, JPA, HTTP client or ImageIO.
        assertThat(importsIn("application")).noneMatch(i -> i.startsWith("com.cronos.tryon.infrastructure")
                || i.startsWith("jakarta.persistence") || i.startsWith("org.springframework.data")
                || i.startsWith("org.springframework.web") || i.startsWith("org.springframework.http")
                || i.startsWith("javax.imageio") || i.startsWith("java.awt"));
    }

    @Test
    void adaptersGoThroughThePorts() throws IOException {
        // Controllers call port/in interfaces, never the service classes behind them.
        assertThat(importsIn("infrastructure")).noneMatch(i -> i.startsWith("com.cronos.tryon.application.service"));
    }

    private static List<String> importsIn(String layer) throws IOException {
        try (Stream<Path> files = Files.walk(ROOT.resolve(layer))) {
            return files.filter(f -> f.toString().endsWith(".java")).flatMap(f -> {
                try {
                    return Files.readAllLines(f).stream();
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).filter(line -> line.startsWith("import ")).map(line -> line.substring(7).replace("static ", "")).toList();
        }
    }
}
