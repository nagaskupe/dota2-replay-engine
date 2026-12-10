package dev.dotaanal.model.event;

import java.util.Locale;

/** Discriminator stored in the {@code event_type} envelope field. */
public enum EventType {
    DEATH("death"),
    PURCHASE("purchase"),
    DAMAGE("damage"),
    ABILITY("ability"),
    POSITION_SAMPLE("position_sample"),
    WARD("ward"),
    OBJECTIVE("objective");

    private final String jsonValue;

    EventType(String jsonValue) {
        this.jsonValue = jsonValue;
    }

    public String jsonValue() {
        return jsonValue;
    }

    public static EventType fromJsonValue(String value) {
        if (value == null) {
            throw new IllegalArgumentException("event_type is null");
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (EventType type : values()) {
            if (type.jsonValue.equals(normalized)) {
                return type;
            }
        }
        throw new IllegalArgumentException("unknown event_type: " + value);
    }
}
