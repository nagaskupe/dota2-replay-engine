package dev.dotaanal.model.event;

import dev.dotaanal.model.match.Team;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;

import java.util.Locale;
import java.util.Objects;

/** Objective lifecycle event (tower, barracks, Roshan, etc.). */
public record ObjectiveEvent(
        String eventId,
        long matchId,
        Tick tick,
        ReplayTime gameTime,
        EventSource source,
        String objectiveName,
        Team team,
        Action action,
        Vec2 position) implements GameEvent {

    public enum Action {
        DESTROYED("destroyed"),
        TAKEN("taken"),
        SPAWNED("spawned"),
        UNAVAILABLE("unavailable");

        private final String jsonValue;

        Action(String jsonValue) {
            this.jsonValue = jsonValue;
        }

        public String jsonValue() {
            return jsonValue;
        }

        public static Action fromJsonValue(String value) {
            if (value == null) {
                throw new IllegalArgumentException("objective action is null");
            }
            String normalized = value.trim().toLowerCase(Locale.ROOT);
            for (Action action : values()) {
                if (action.jsonValue.equals(normalized)) {
                    return action;
                }
            }
            throw new IllegalArgumentException("unknown objective action: " + value);
        }
    }

    public ObjectiveEvent {
        EventFields.requireCommon(eventId, matchId, tick, gameTime, source);
        objectiveName = EventFields.name(objectiveName, "objectiveName");
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(position, "position");
    }

    @Override
    public EventType eventType() {
        return EventType.OBJECTIVE;
    }
}
