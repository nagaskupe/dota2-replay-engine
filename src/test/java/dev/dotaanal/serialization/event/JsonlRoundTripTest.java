package dev.dotaanal.serialization.event;

import dev.dotaanal.event.EventFixtures;
import dev.dotaanal.event.validation.EventSchemaValidator;
import dev.dotaanal.event.validation.ValidationReport;
import dev.dotaanal.model.event.GameEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class JsonlRoundTripTest {

    @Test
    void writesOneEventPerLineAndReadsItBack(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("events").resolve("8123456789.events.jsonl");
        EventJsonCodec codec = new EventJsonCodec();
        List<GameEvent> events = EventFixtures.all();

        codec.writeJsonl(file, events);

        List<String> lines = Files.readAllLines(file);
        assertThat(lines).hasSize(events.size());
        assertThat(lines).allSatisfy(line -> assertThat(line).isNotBlank());
        assertThat(codec.readJsonl(file)).isEqualTo(events);

        ValidationReport report = new EventSchemaValidator().validateJsonl(file);
        assertThat(report.isValid()).isTrue();
    }
}
