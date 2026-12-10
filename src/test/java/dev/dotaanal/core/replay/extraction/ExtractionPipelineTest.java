package dev.dotaanal.core.replay.extraction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import dev.dotaanal.core.replay.sinks.JsonlEventSink;
import dev.dotaanal.event.schema.EventSchema;
import dev.dotaanal.event.validation.EventSchemaValidator;
import dev.dotaanal.event.validation.ValidationReport;
import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.match.ReplayMetadata;
import dev.dotaanal.model.match.Team;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.model.time.Tick;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

/** Unit-level check of the Phase 3 emitter → sink → validator path. */
class ExtractionPipelineTest {

    private static final long MATCH_ID = 9_095_699_806L;

    @Test
    void emittedEventsAreValidAndUseReplayRelativeTime(@TempDir Path tempDir) throws Exception {
        Path events = tempDir.resolve("nested").resolve("emitted.events.jsonl");
        ParserDiagnostics diagnostics = new ParserDiagnostics();
        JsonlEventSink sink = new JsonlEventSink(events, MATCH_ID);
        ExtractionContext context = new ExtractionContext(
                MATCH_ID, header(), sink, diagnostics, 1.0);

        HeroSlot phoenix = HeroSlot.fromSource2PlayerId(0, Team.RADIANT, "npc_dota_hero_phoenix");
        HeroSlot invoker = HeroSlot.fromSource2PlayerId(10, Team.DIRE, "npc_dota_hero_invoker");
        context.events().purchase(Tick.of(6000), phoenix, "item_tango", 90L);
        context.events().damage(Tick.of(6001), Optional.of(invoker), phoenix,
                42L, "5", Optional.of("invoker_sun_strike"));
        context.events().position(Tick.of(6060), phoenix, new Vec2(-6700.0, -6700.0), 626.0, 626.0);
        sink.flush();

        ValidationReport report = new EventSchemaValidator().validateJsonl(sink.pendingPath());
        assertThat(report.errors()).isEmpty();
        assertThat(report.warnings()).isEmpty();

        List<String> lines = Files.readAllLines(sink.pendingPath());
        assertThat(lines).hasSize(3);
        JsonMapper mapper = JsonMapper.builder().build();
        Set<String> parserVersions = new HashSet<>();
        for (String line : lines) {
            JsonNode node = mapper.readTree(line);
            parserVersions.add(node.get("parser_version").asText());
            assertThat(node.get("schema_version").asInt()).isEqualTo(EventSchema.SCHEMA_VERSION);
            assertThat(node.get("match_id").asLong()).isEqualTo(MATCH_ID);
            assertThat(node.get("game_time_seconds").asDouble()).isGreaterThan(0.0);
        }
        assertThat(parserVersions).containsExactly(EventSchema.PARSER_VERSION);

        JsonNode first = mapper.readTree(lines.get(0));
        assertThat(first.get("game_time_seconds").asDouble()).isCloseTo(200.0, offset(0.1));
        assertThat(first.get("tick").asLong()).isEqualTo(6000L);
        assertThat(first.get("event_type").asText()).isEqualTo("purchase");

        assertThat(diagnostics.counters())
                .containsEntry("events.purchase", 1L)
                .containsEntry("events.damage", 1L)
                .containsEntry("events.position_sample", 1L);
    }

    private static ReplayMetadata header() {
        return new ReplayMetadata(
                MATCH_ID + ".dem",
                Optional.of(String.valueOf(MATCH_ID)),
                Optional.empty(),
                Optional.of(10939),
                Optional.of("DOTA_S2"),
                Optional.of(6976),
                Optional.of(89828),
                OptionalDouble.of(2994.266845703125),
                OptionalDouble.of(33.333335876464844),
                Optional.of(Tick.of(89828)),
                ReplayMetadata.MetadataStatus.UNKNOWN);
    }
}
