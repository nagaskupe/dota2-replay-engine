package dev.dotaanal.model.event;

import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;

import java.util.Objects;

/** A periodically sampled hero position (blueprint §5.7). */
public record PositionSample(
        String eventId,
        long matchId,
        Tick tick,
        ReplayTime gameTime,
        EventSource source,
        HeroSlot player,
        Vec2 position,
        double health,
        double maxHealth) implements GameEvent {

    public PositionSample {
        EventFields.requireCommon(eventId, matchId, tick, gameTime, source);
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(position, "position");
        if (!Double.isFinite(health) || !Double.isFinite(maxHealth) || health < 0.0 || maxHealth < 0.0) {
            throw new IllegalArgumentException("health values must be finite and >= 0");
        }
        if (health > maxHealth) {
            throw new IllegalArgumentException("health must be <= maxHealth");
        }
    }

    @Override
    public EventType eventType() {
        return EventType.POSITION_SAMPLE;
    }
}
