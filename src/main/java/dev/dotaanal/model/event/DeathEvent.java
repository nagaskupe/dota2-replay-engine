package dev.dotaanal.model.event;

import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;

import java.util.Objects;
import java.util.Optional;

/** A hero death. A missing killer is represented by {@link Optional#empty()}. */
public record DeathEvent(
        String eventId,
        long matchId,
        Tick tick,
        ReplayTime gameTime,
        EventSource source,
        HeroSlot victim,
        Optional<HeroSlot> killer,
        Vec2 position) implements GameEvent {

    public DeathEvent {
        EventFields.requireCommon(eventId, matchId, tick, gameTime, source);
        Objects.requireNonNull(victim, "victim");
        Objects.requireNonNull(killer, "killer");
        Objects.requireNonNull(position, "position");
    }

    @Override
    public EventType eventType() {
        return EventType.DEATH;
    }
}
