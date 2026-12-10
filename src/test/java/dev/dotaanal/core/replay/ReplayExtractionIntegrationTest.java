package dev.dotaanal.core.replay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import dev.dotaanal.core.replay.extraction.ParserDiagnostics;
import dev.dotaanal.core.replay.extraction.ReplayExtractionResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Guarded end-to-end Phase 3 test on the real F001 fixture. */
class ReplayExtractionIntegrationTest {

    private static final Path F001 = Path.of("data", "replays", "9095699806.dem");
    private static final long MATCH_ID = 9_095_699_806L;

    @Test
    void headerFailureIsIncompleteAndNeverOverwritesSuccessfulEvents(@TempDir Path tempDir)
            throws Exception {
        Path events = tempDir.resolve("failed").resolve("events").resolve("match.events.jsonl");
        Path matchInfo = tempDir.resolve("failed").resolve("match.json");
        Path diagnostics = tempDir.resolve("failed").resolve("diagnostics.txt");
        Files.createDirectories(events.getParent());
        Files.writeString(events, "previous success\n");

        ReplayExtractionResult result = new ReplayRunner().extract(
                tempDir.resolve("missing.dem"), events, matchInfo, diagnostics, 1.0);

        assertThat(result.status()).isEqualTo(ParserDiagnostics.RunStatus.INCOMPLETE);
        assertThat(result.successful()).isFalse();
        assertThat(result.eventCount()).isZero();
        assertThat(result.validation().errors()).contains("replay header is UNKNOWN");
        assertThat(Files.readString(events)).isEqualTo("previous success\n");
        assertThat(matchInfo).doesNotExist();
        assertThat(diagnostics).exists();
        assertThat(Files.readString(diagnostics))
                .contains("status: INCOMPLETE")
                .contains("cannot read replay header");
    }

    @Test
    void extractsF001DeterministicallyAcrossTwoPasses(@TempDir Path tempDir) throws Exception {
        assumeTrue(Files.isRegularFile(F001), "replay fixture not present; skipped");

        ReplayRunner runner = new ReplayRunner();
        Path firstDir = tempDir.resolve("first");
        Path secondDir = tempDir.resolve("second");
        Path firstEvents = firstDir.resolve("events").resolve(MATCH_ID + ".events.jsonl");
        Path firstMatch = firstDir.resolve("events").resolve(MATCH_ID + ".match.json");
        Path firstDiagnostics = firstDir.resolve("reports").resolve(MATCH_ID + ".diagnostics.txt");
        Path secondEvents = secondDir.resolve("events").resolve(MATCH_ID + ".events.jsonl");
        Path secondMatch = secondDir.resolve("events").resolve(MATCH_ID + ".match.json");
        Path secondDiagnostics = secondDir.resolve("reports").resolve(MATCH_ID + ".diagnostics.txt");

        ReplayExtractionResult first = runner.extract(F001, firstEvents, firstMatch, firstDiagnostics, 1.0);
        ReplayExtractionResult second = runner.extract(F001, secondEvents, secondMatch, secondDiagnostics, 1.0);

        assertSuccessfulArtifacts(first, firstEvents, firstMatch, firstDiagnostics);
        assertSuccessfulArtifacts(second, secondEvents, secondMatch, secondDiagnostics);

        assertThat(second.eventCount()).isEqualTo(first.eventCount());
        assertThat(second.sha256()).isEqualTo(first.sha256());
        assertThat(Files.mismatch(firstEvents, secondEvents)).isEqualTo(-1L);
        assertThat(Files.mismatch(firstMatch, secondMatch)).isEqualTo(-1L);
        assertThat(Files.mismatch(firstDiagnostics, secondDiagnostics)).isEqualTo(-1L);
    }

    private static void assertSuccessfulArtifacts(ReplayExtractionResult result, Path events,
                                                  Path matchInfo, Path diagnostics) throws Exception {
        assertThat(result.status()).isEqualTo(ParserDiagnostics.RunStatus.SUCCESS);
        assertThat(result.successful()).isTrue();
        assertThat(result.validation().errors()).isEmpty();
        assertThat(result.validation().warnings()).isEmpty();
        assertThat(result.eventCount()).isGreaterThan(10_000);
        assertThat(result.sha256()).matches("[0-9a-f]{64}");
        assertThat(result.eventsPath()).isEqualTo(events.toAbsolutePath().normalize());
        assertThat(result.matchInfoPath()).isEqualTo(matchInfo.toAbsolutePath().normalize());
        assertThat(events).exists();
        assertThat(events.resolveSibling(events.getFileName() + ".partial")).doesNotExist();

        JsonMapper mapper = JsonMapper.builder().build();
        Set<String> eventTypes = new HashSet<>();
        Set<String> parserVersions = new HashSet<>();
        for (String line : Files.readAllLines(events)) {
            JsonNode event = mapper.readTree(line);
            eventTypes.add(event.get("event_type").asText());
            parserVersions.add(event.get("parser_version").asText());
            assertThat(event.get("match_id").asLong()).isEqualTo(MATCH_ID);
            assertThat(event.get("game_time_seconds").asDouble()).isGreaterThan(0.0);
        }
        assertThat(eventTypes).contains("death", "purchase", "damage", "ability", "position_sample");
        assertThat(parserVersions).containsExactly("0.2.0");

        JsonNode match = mapper.readTree(matchInfo.toFile());
        assertThat(match.get("match_id").asLong()).isEqualTo(MATCH_ID);
        assertThat(match.get("metadata_status").asText()).isEqualTo("UNKNOWN");
        assertThat(match.get("event_count").asInt()).isEqualTo(result.eventCount());
        assertThat(match.get("clock").get("calibrated").asBoolean()).isTrue();
        assertThat(match.get("clock").get("header_validated").asBoolean()).isTrue();
        assertThat(match.get("clock").get("ticks_per_second").asDouble())
                .isCloseTo(30.0, offset(0.001));
        assertThat(match.get("clock").get("time_scale").asText()).isEqualTo("REPLAY_RELATIVE");
        assertThat(match.get("clock").get("match_clock").asText()).isEqualTo("UNKNOWN");

        Set<Integer> sourceIds = new HashSet<>();
        Set<Integer> slots = new HashSet<>();
        for (JsonNode player : match.get("player_mapping")) {
            sourceIds.add(player.get("source2_player_id").asInt());
            slots.add(player.get("slot").asInt());
            assertThat(player.get("hero_name").asText()).startsWith("npc_dota_hero_");
        }
        assertThat(sourceIds).containsExactlyInAnyOrder(0, 2, 4, 6, 8, 10, 12, 14, 16, 18);
        assertThat(slots).containsExactlyInAnyOrder(0, 1, 2, 3, 4, 5, 6, 7, 8, 9);

        JsonNode itemState = match.get("item_state");
        assertThat(itemState.get("slot_semantics").asText()).isEqualTo("UNKNOWN");
        assertThat(itemState.get("snapshots").size()).isGreaterThan(0);

        assertThat(Files.readString(diagnostics))
                .contains("status: SUCCESS")
                .contains("metadata.status: UNKNOWN")
                .contains("players.mapped: 10")
                .contains("clock.header_validated: true")
                .contains("validation.errors: 0");
    }
}
