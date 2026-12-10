package dev.dotaanal.model.event;

import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;

/**
 * Normalized event contract (blueprint §5.5).
 *
 * <p>{@code tick} is an ordinal counter and {@code gameTime} is confirmed
 * replay-relative time ({@link ReplayTime}), never the Dota in-game clock
 * (ADR-004). Both may be {@code UNKNOWN}; serialization represents that as
 * {@code null}, not {@code 0}.
 */
public sealed interface GameEvent
        permits DeathEvent,
                PurchaseEvent,
                DamageEvent,
                AbilityEvent,
                PositionSample,
                WardEvent,
                ObjectiveEvent {

    String eventId();

    long matchId();

    Tick tick();

    ReplayTime gameTime();

    EventSource source();

    EventType eventType();
}
