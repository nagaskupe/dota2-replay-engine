package dev.dotaanal.model.event;

import java.util.Locale;

/** Provenance of a normalized event (blueprint §5.6, §5.8). */
public enum EventSource {
    COMBAT_LOG("combat_log"),
    ENTITY_STATE("entity_state"),
    ITEM_STATE("item_state"),
    POSITION_SAMPLER("position_sampler"),
    OBJECTIVE_STATE("objective_state"),
    PLAYER_STATE("player_state"),
    UNKNOWN("unknown");

    private final String jsonValue;

    EventSource(String jsonValue) {
        this.jsonValue = jsonValue;
    }

    public String jsonValue() {
        return jsonValue;
    }

    public static EventSource fromJsonValue(String value) {
        if (value == null) {
            return UNKNOWN;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (EventSource source : values()) {
            if (source.jsonValue.equals(normalized)) {
                return source;
            }
        }
        throw new IllegalArgumentException("unknown event source: " + value);
    }
}
