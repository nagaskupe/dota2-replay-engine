package dev.dotaanal.core.replay.extraction;

import dev.dotaanal.model.event.AbilityEvent;
import dev.dotaanal.model.event.DamageEvent;
import dev.dotaanal.model.event.DeathEvent;
import dev.dotaanal.model.event.EventSource;
import dev.dotaanal.model.event.EventType;
import dev.dotaanal.model.event.GameEvent;
import dev.dotaanal.model.event.PositionSample;
import dev.dotaanal.model.event.PurchaseEvent;
import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;
import dev.dotaanal.serialization.event.EventIdGenerator;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/** Builds normalized events with deterministic IDs and hands them to the sink. */
public final class EventEmitter {

    private static final String PLACEHOLDER_ID = "evt_" + "0".repeat(64);

    private final ExtractionContext context;
    private final Map<Long, Integer> tickSequences = new HashMap<>();

    public EventEmitter(ExtractionContext context) {
        this.context = Objects.requireNonNull(context, "context");
    }

    public void death(Tick tick, HeroSlot victim, Optional<HeroSlot> killer, Vec2 position) {
        emit(tick, EventType.DEATH, EventSource.COMBAT_LOG,
                id -> new DeathEvent(id, context.matchId(), tick, time(tick), EventSource.COMBAT_LOG,
                        victim, killer, position));
    }

    public void purchase(Tick tick, HeroSlot player, String itemName, long cost) {
        emit(tick, EventType.PURCHASE, EventSource.COMBAT_LOG,
                id -> new PurchaseEvent(id, context.matchId(), tick, time(tick), EventSource.COMBAT_LOG,
                        player, itemName, cost));
    }

    public void damage(Tick tick, Optional<HeroSlot> attacker, HeroSlot victim, long amount,
                       String damageType, Optional<String> abilityName) {
        emit(tick, EventType.DAMAGE, EventSource.COMBAT_LOG,
                id -> new DamageEvent(id, context.matchId(), tick, time(tick), EventSource.COMBAT_LOG,
                        attacker, victim, amount, damageType, abilityName));
    }

    public void ability(Tick tick, HeroSlot player, String abilityName, AbilityEvent.Kind kind) {
        emit(tick, EventType.ABILITY, EventSource.COMBAT_LOG,
                id -> new AbilityEvent(id, context.matchId(), tick, time(tick), EventSource.COMBAT_LOG,
                        player, abilityName, kind));
    }

    public void position(Tick tick, HeroSlot player, Vec2 position, double health, double maxHealth) {
        emit(tick, EventType.POSITION_SAMPLE, EventSource.POSITION_SAMPLER,
                id -> new PositionSample(id, context.matchId(), tick, time(tick), EventSource.POSITION_SAMPLER,
                        player, position, health, maxHealth));
    }

    private ReplayTime time(Tick tick) {
        return context.clock().toReplayTime(tick);
    }

    private <T extends GameEvent> void emit(Tick tick, EventType type, EventSource source,
                                            Function<String, T> factory) {
        long key = tick.isKnown() ? tick.value() : -1L;
        int sequence = tickSequences.merge(key, 1, Integer::sum) - 1;
        T draft = factory.apply(PLACEHOLDER_ID);
        String eventId = EventIdGenerator.generate(draft, sequence);
        T event = factory.apply(eventId);
        context.sink().accept(event);
        context.diagnostics().increment("events." + type.jsonValue());
    }
}
