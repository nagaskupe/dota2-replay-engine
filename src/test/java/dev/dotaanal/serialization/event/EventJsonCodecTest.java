package dev.dotaanal.serialization.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.dotaanal.event.EventFixtures;
import dev.dotaanal.event.schema.EventSchema;
import dev.dotaanal.model.event.DeathEvent;
import dev.dotaanal.model.event.EventSource;
import dev.dotaanal.model.event.GameEvent;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventJsonCodecTest {

    private final EventJsonCodec codec = new EventJsonCodec();
    private final ObjectMapper mapper = new ObjectMapper();

    @ParameterizedTest
    @MethodSource("dev.dotaanal.event.EventFixtures#all")
    void roundTripsEveryEventType(GameEvent event) throws Exception {
        String json = codec.toJson(event);
        JsonNode root = mapper.readTree(json);

        assertThat(root.get("schema_version").asInt()).isEqualTo(EventSchema.SCHEMA_VERSION);
        assertThat(root.get("parser_version").asText()).isEqualTo(EventSchema.PARSER_VERSION);
        assertThat(root.get("event_type").asText()).isEqualTo(event.eventType().jsonValue());
        assertThat(root.get("data").isObject()).isTrue();
        assertThat(codec.fromJson(json)).isEqualTo(event);
    }

    @Test
    void serializesUnknownTimeAsNullAndNeverAsZero() throws Exception {
        DeathEvent event = new DeathEvent(EventFixtures.id(90), EventFixtures.MATCH_ID,
                Tick.UNKNOWN, ReplayTime.UNKNOWN, EventSource.COMBAT_LOG,
                EventFixtures.VICTIM, Optional.empty(), Vec2.ORIGIN);

        JsonNode root = mapper.readTree(codec.toJson(event));
        assertThat(root.get("tick").isNull()).isTrue();
        assertThat(root.get("game_time_seconds").isNull()).isTrue();
        assertThat(codec.fromJson(mapper.writeValueAsString(root))).isEqualTo(event);
    }

    @Test
    void rejectsWrongSchemaVersion() {
        String json = codec.toJson(EventFixtures.death(1, 60L, 60.0))
                .replace("\"schema_version\":1", "\"schema_version\":2");
        assertThatThrownBy(() -> codec.fromJson(json))
                .isInstanceOf(EventSerializationException.class)
                .hasMessageContaining("unsupported schema_version");
    }

    @Test
    void rejectsMalformedJson() {
        assertThatThrownBy(() -> codec.fromJson("{"))
                .isInstanceOf(EventSerializationException.class)
                .hasMessageContaining("malformed event JSON");
    }

    @Test
    void rejectsInvalidPayloadValues() {
        String json = codec.toJson(EventFixtures.purchase(2, 61L, 61.0))
                .replace("\"cost\":4050", "\"cost\":-1");
        assertThatThrownBy(() -> codec.fromJson(json))
                .isInstanceOf(EventSerializationException.class)
                .hasMessageContaining("invalid payload");
    }

    @Test
    void rejectsMissingEnvelopeField() {
        String json = codec.toJson(EventFixtures.ability(4, 63L, 63.0))
                .replace("\"source\":\"combat_log\",", "");
        assertThatThrownBy(() -> codec.fromJson(json))
                .isInstanceOf(EventSerializationException.class)
                .hasMessageContaining("missing required envelope field");
    }

    private static Stream<GameEvent> events() {
        return EventFixtures.all().stream();
    }
}
