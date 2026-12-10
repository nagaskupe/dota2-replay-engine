package dev.dotaanal.core.replay;

import dev.dotaanal.model.match.ReplayMetadata;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Guarded replay test: runs only when the Phase 0 fixture is present. */
class ReplayMetadataReaderIntegrationTest {

    private static final Path F001 = Path.of("data", "replays", "9095699806.dem");

    @Test
    void readsFixtureHeaderWithoutFullParse() throws Exception {
        assumeTrue(Files.isRegularFile(F001), "replay fixture not present; skipped");

        ReplayMetadata metadata = new ReplayMetadataReader().read(F001);

        assertThat(metadata.sourceReplayId()).isEqualTo("9095699806.dem");
        assertThat(metadata.buildNumber()).contains(10939);
        assertThat(metadata.playbackTicks()).contains(89828);
        assertThat(metadata.playbackTimeSeconds()).isPresent();
        // Phase 0: sidecar metadataForFile throws on all four fixtures — UNKNOWN, not FALSE.
        assertThat(metadata.metadataStatus()).isEqualTo(ReplayMetadata.MetadataStatus.UNKNOWN);
    }

    @Test
    void probeCapturesContextOnRealReplay() throws Exception {
        assumeTrue(Files.isRegularFile(F001), "replay fixture not present; skipped");

        var context = new ReplayRunner().probe(F001);

        assertThat(context.engineType()).contains("DOTA_S2");
        assertThat(context.buildNumber()).contains(10939);
        assertThat(context.gameVersion()).contains(6976);
        assertThat(context.millisPerTick()).isPresent();
    }
}
