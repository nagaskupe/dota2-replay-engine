package dev.dotaanal.core.replay;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Enforces ADR-003 §Phase 1 gate: no Clarity outside the extraction layer. */
class ClarityIsolationTest {

    private static final Path MAIN_SOURCES = Path.of("src", "main", "java");
    private static final String EXTRACTION_PREFIX = "dev/dotaanal/core/replay/";

    @Test
    void clarityAppearsOnlyInExtractionLayer() throws IOException {
        assertThat(MAIN_SOURCES).isDirectory();

        List<String> offenders;
        try (Stream<Path> paths = Files.walk(MAIN_SOURCES)) {
            offenders = paths
                    .filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java"))
                    .filter(ClarityIsolationTest::mentionsClarity)
                    .map(path -> MAIN_SOURCES.relativize(path).toString().replace('\\', '/'))
                    .toList();
        }

        assertThat(offenders)
                .as("production files importing or referencing skadistats")
                .isNotEmpty()
                .allMatch(path -> path.startsWith(EXTRACTION_PREFIX));
    }

    private static boolean mentionsClarity(Path path) {
        try {
            return Files.readString(path).contains("skadistats");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
