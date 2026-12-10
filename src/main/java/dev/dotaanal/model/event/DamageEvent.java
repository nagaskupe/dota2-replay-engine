package dev.dotaanal.model.event;

import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;

import java.util.Objects;
import java.util.Optional;

/** A normalized damage instance. Unknown attacker/ability stay empty, not false. */
public record DamageEvent(
        String eventId,
        long matchId,
        Tick tick,
        ReplayTime gameTime,
        EventSource source,
        Optional<HeroSlot> attacker,
        HeroSlot victim,
        long amount,
        String damageType,
        Optional<String> abilityName) implements GameEvent {

    public DamageEvent {
        EventFields.requireCommon(eventId, matchId, tick, gameTime, source);
        Objects.requireNonNull(attacker, "attacker");
        Objects.requireNonNull(victim, "victim");
        Objects.requireNonNull(abilityName, "abilityName");
        damageType = EventFields.name(damageType, "damageType");
        if (amount < 0) {
            throw new IllegalArgumentException("amount must be >= 0");
        }
        abilityName = abilityName.map(value -> EventFields.name(value, "abilityName"));
    }

    @Override
    public EventType eventType() {
        return EventType.DAMAGE;
    }
}
