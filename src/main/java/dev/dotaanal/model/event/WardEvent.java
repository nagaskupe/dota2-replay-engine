package dev.dotaanal.model.event;

import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;

import java.util.Locale;
import java.util.Objects;

/** Observer/sentry ward lifecycle event. */
public record WardEvent(
        String eventId,
        long matchId,
        Tick tick,
        ReplayTime gameTime,
        EventSource source,
        HeroSlot player,
        WardType wardType,
        Action action,
        Vec2 position) implements GameEvent {

    public enum WardType implements JsonValued {
        OBSERVER("observer"),
        SENTRY("sentry");

        private final String jsonValue;

        WardType(String jsonValue) {
            this.jsonValue = jsonValue;
        }

        public String jsonValue() {
            return jsonValue;
        }

        public static WardType fromJsonValue(String value) {
            return parse(value, WardType.values(), "ward type");
        }
    }

    public enum Action implements JsonValued {
        PLACED("placed"),
        DESTROYED("destroyed"),
        EXPIRED("expired");

        private final String jsonValue;

        Action(String jsonValue) {
            this.jsonValue = jsonValue;
        }

        public String jsonValue() {
            return jsonValue;
        }

        public static Action fromJsonValue(String value) {
            return parse(value, Action.values(), "ward action");
        }
    }

    public WardEvent {
        EventFields.requireCommon(eventId, matchId, tick, gameTime, source);
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(wardType, "wardType");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(position, "position");
    }

    private static <E extends Enum<E> & JsonValued> E parse(String value, E[] values, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is null");
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (E candidate : values) {
            if (candidate.jsonValue().equals(normalized)) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("unknown " + field + ": " + value);
    }

    @Override
    public EventType eventType() {
        return EventType.WARD;
    }
}
