package dev.dotaanal.serialization.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import dev.dotaanal.event.schema.EventSchema;
import dev.dotaanal.model.event.EventSource;
import dev.dotaanal.model.event.EventType;
import dev.dotaanal.model.event.GameEvent;
import dev.dotaanal.model.time.Tick;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.Map;

/**
 * Deterministic Event ID strategy.
 *
 * <p>The ID is {@code evt_} plus the SHA-256 of a canonical, newline-delimited
 * string containing the schema version, match ID, tick, event type, source,
 * per-tick sequence and canonical payload JSON. Identical inputs always yield
 * the same ID; changing any input yields a different ID. The sequence makes
 * multiple events at one tick unique without relying on wall-clock time.
 */
public final class EventIdGenerator {

    private static final JsonMapper CANONICAL_MAPPER = JsonMapper.builder()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    private EventIdGenerator() {
    }

    public static String generate(GameEvent event, int sequence) {
        return generate(
                event.matchId(),
                event.tick(),
                event.eventType(),
                event.source(),
                sequence,
                EventJsonCodec.payloadOf(event));
    }

    public static String generate(
            long matchId,
            Tick tick,
            EventType eventType,
            EventSource source,
            int sequence,
            Map<String, Object> payload) {

        if (matchId <= 0) {
            throw new IllegalArgumentException("matchId must be > 0");
        }
        if (sequence < 0) {
            throw new IllegalArgumentException("sequence must be >= 0");
        }
        String canonicalPayload;
        try {
            canonicalPayload = CANONICAL_MAPPER.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new EventSerializationException("cannot canonicalize event payload", e);
        }
        String input = String.join("\n",
                "schema=" + EventSchema.SCHEMA_VERSION,
                "match_id=" + matchId,
                "tick=" + (tick.isKnown() ? tick.value() : "UNKNOWN"),
                "event_type=" + eventType.jsonValue(),
                "source=" + source.jsonValue(),
                "sequence=" + sequence,
                "data=" + canonicalPayload);
        return "evt_" + sha256Hex(input);
    }

    private static String sha256Hex(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                builder.append(String.format(Locale.ROOT, "%02x", value & 0xff));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
