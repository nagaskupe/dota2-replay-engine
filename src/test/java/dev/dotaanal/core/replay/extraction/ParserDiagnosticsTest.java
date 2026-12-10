package dev.dotaanal.core.replay.extraction;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** Blueprint §20.2: errors must be explicit, documented and reproducible. */
class ParserDiagnosticsTest {

    @Test
    void errorsFlipStatusToIncompleteAndKeepUnknownFacts(@TempDir Path tempDir) throws Exception {
        ParserDiagnostics diagnostics = new ParserDiagnostics();
        diagnostics.fact("sidecar.metadata", null);
        diagnostics.fact("match_clock", "UNKNOWN");
        diagnostics.increment("events.death");
        diagnostics.warn("unconfirmed capability stays UNKNOWN");
        diagnostics.complete("CombatLogProcessor");

        assertThat(diagnostics.complete()).isTrue();
        diagnostics.fail("pass failed");
        assertThat(diagnostics.status()).isEqualTo(ParserDiagnostics.RunStatus.INCOMPLETE);
        assertThat(diagnostics.complete()).isFalse();
        assertThat(diagnostics.failureMessage()).isEqualTo("pass failed");
        assertThat(diagnostics.facts())
                .containsEntry("sidecar.metadata", "UNKNOWN")
                .containsEntry("match_clock", "UNKNOWN");
        assertThat(diagnostics.counters()).containsEntry("events.death", 1L);

        Path report = tempDir.resolve("nested").resolve("diagnostics.txt");
        diagnostics.write(report);
        String text = Files.readString(report);
        assertThat(text)
                .contains("status: INCOMPLETE")
                .contains("failure: pass failed")
                .contains("sidecar.metadata: UNKNOWN")
                .contains("match_clock: UNKNOWN")
                .contains("events.death: 1")
                .contains("CombatLogProcessor")
                .contains("unconfirmed capability stays UNKNOWN");

        Path repeat = tempDir.resolve("repeat.txt");
        diagnostics.write(repeat);
        assertThat(Files.readString(repeat)).isEqualTo(text);
    }
}
