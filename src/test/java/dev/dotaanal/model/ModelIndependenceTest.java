package dev.dotaanal.model;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Domain model must stay free of Clarity and serialization frameworks. */
class ModelIndependenceTest {

    private static final Path MODEL_SOURCES = Path.of("src", "main", "java", "dev", "dotaanal", "model");

    @Test
    void modelHasNoClarityReferences() throws IOException {
        assertThat(sources()).isNotEmpty().allSatisfy(path -> {
            String content = read(path);
            assertThat(content).as(path.toString()).doesNotContain("skadistats");
        });
    }

    @Test
    void modelHasNoJacksonReferences() throws IOException {
        assertThat(sources()).isNotEmpty().allSatisfy(path -> {
            String content = read(path);
            assertThat(content).as(path.toString()).doesNotContain("com.fasterxml");
            assertThat(content).as(path.toString()).doesNotContain("dev.dotaanal.serialization");
        });
    }

    private static List<Path> sources() throws IOException {
        try (Stream<Path> paths = Files.walk(MODEL_SOURCES)) {
            return paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java"))
                    .toList();
        }
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
