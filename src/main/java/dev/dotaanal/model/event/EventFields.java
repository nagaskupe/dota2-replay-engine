package dev.dotaanal.model.event;

import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;

import java.util.Objects;

/** Validation shared by all concrete events. */
final class EventFields {

    private EventFields() {
    }

    static String eventId(String value) {
        return EventIdFormat.requireValid(value);
    }

    static long matchId(long value) {
        if (value <= 0) {
            throw new IllegalArgumentException("matchId must be > 0");
        }
        return value;
    }

    static void requireCommon(String eventId, long matchId, Tick tick, ReplayTime gameTime, EventSource source) {
        EventIdFormat.requireValid(eventId);
        matchId(matchId);
        Objects.requireNonNull(tick, "tick");
        Objects.requireNonNull(gameTime, "gameTime");
        Objects.requireNonNull(source, "source");
    }

    static String name(String value, String field) {
        Objects.requireNonNull(value, field);
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return trimmed;
    }
}
