package dev.dotaanal.model.event;

import java.util.regex.Pattern;

/** Shared format for deterministic event identifiers. */
public final class EventIdFormat {

    public static final Pattern PATTERN = Pattern.compile("^evt_[0-9a-f]{64}$");

    private EventIdFormat() {
    }

    public static boolean isValid(String eventId) {
        return eventId != null && PATTERN.matcher(eventId).matches();
    }

    public static String requireValid(String eventId) {
        if (!isValid(eventId)) {
            throw new IllegalArgumentException("eventId must match " + PATTERN.pattern() + ", got " + eventId);
        }
        return eventId;
    }
}
