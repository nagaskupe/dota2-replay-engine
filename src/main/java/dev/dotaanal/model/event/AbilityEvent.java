package dev.dotaanal.model.event;

import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;

import java.util.Locale;
import java.util.Objects;

/** An ability cast or level-up. */
public record AbilityEvent(
        String eventId,
        long matchId,
        Tick tick,
        ReplayTime gameTime,
        EventSource source,
        HeroSlot player,
        String abilityName,
        Kind kind) implements GameEvent {

    public enum Kind {
        CAST("cast"),
        LEVEL_UP("level_up");

        private final String jsonValue;

        Kind(String jsonValue) {
            this.jsonValue = jsonValue;
        }

        public String jsonValue() {
            return jsonValue;
        }

        public static Kind fromJsonValue(String value) {
            if (value == null) {
                throw new IllegalArgumentException("ability kind is null");
            }
            String normalized = value.trim().toLowerCase(Locale.ROOT);
            for (Kind kind : values()) {
                if (kind.jsonValue.equals(normalized)) {
                    return kind;
                }
            }
            throw new IllegalArgumentException("unknown ability kind: " + value);
        }
    }

    public AbilityEvent {
        EventFields.requireCommon(eventId, matchId, tick, gameTime, source);
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(kind, "kind");
        abilityName = EventFields.name(abilityName, "abilityName");
    }

    @Override
    public EventType eventType() {
        return EventType.ABILITY;
    }
}
