package dev.dotaanal.event.validation;

import dev.dotaanal.event.EventFixtures;
import dev.dotaanal.model.event.DeathEvent;
import dev.dotaanal.model.event.EventSource;
import dev.dotaanal.model.event.PositionSample;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;
import dev.dotaanal.serialization.event.EventJsonCodec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class EventSchemaValidatorTest {

    private final EventSchemaValidator validator = new EventSchemaValidator();

    @Test
    void acceptsConsistentStream() {
        ValidationReport report = validator.validate(EventFixtures.all());
        assertThat(report.isValid()).isTrue();
        assertThat(report.errors()).isEmpty();
        assertThat(report.warnings()).isEmpty();
    }

    @Test
    void rejectsDuplicateEventIds() {
        ValidationReport report = validator.validate(List.of(
                EventFixtures.death(1, 60L, 60.0),
                EventFixtures.purchase(1, 61L, 61.0)));
        assertThat(report.errors()).anySatisfy(error -> assertThat(error).contains("duplicate event_id"));
    }

    @Test
    void rejectsMixedMatchIds() {
        DeathEvent otherMatch = new DeathEvent(EventFixtures.id(9), EventFixtures.MATCH_ID + 1,
                Tick.of(61L), ReplayTime.ofSeconds(61.0), EventSource.COMBAT_LOG,
                EventFixtures.VICTIM, Optional.empty(), Vec2.ORIGIN);
        ValidationReport report = validator.validate(List.of(
                EventFixtures.death(1, 60L, 60.0), otherMatch));
        assertThat(report.errors()).anySatisfy(error -> assertThat(error).contains("differs from"));
    }

    @Test
    void rejectsInconsistentTickTimeRatio() {
        ValidationReport report = validator.validate(List.of(
                EventFixtures.death(1, 100L, 100.0),
                EventFixtures.purchase(2, 200L, 5.0)));
        assertThat(report.errors()).anySatisfy(error -> assertThat(error).contains("tick/time ratio"));
    }

    @Test
    void rejectsObviouslyInvalidPosition() {
        PositionSample sample = new PositionSample(EventFixtures.id(3), EventFixtures.MATCH_ID,
                Tick.of(64L), ReplayTime.ofSeconds(64.0), EventSource.POSITION_SAMPLER,
                EventFixtures.VICTIM, new Vec2(20_000.0, 0.0), 100.0, 100.0);
        ValidationReport report = validator.validate(List.of(sample));
        assertThat(report.errors()).anySatisfy(error -> assertThat(error).contains("invalid position"));
    }

    @Test
    void reportsMalformedJsonlAsFileIntegrityError(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("broken.events.jsonl");
        Files.writeString(file, "{not json}\n");
        ValidationReport report = validator.validateJsonl(file);
        assertThat(report.isValid()).isFalse();
        assertThat(report.errors()).anySatisfy(error -> assertThat(error).contains("file integrity"));
    }

    @Test
    void reportsBlankJsonlLineAsFileIntegrityError(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("blank.events.jsonl");
        EventJsonCodec codec = new EventJsonCodec();
        Files.writeString(file, codec.toJson(EventFixtures.death(1, 60L, 60.0)) + "\n\n");
        ValidationReport report = validator.validateJsonl(file);
        assertThat(report.errors()).anySatisfy(error -> assertThat(error).contains("blank line"));
    }
}
