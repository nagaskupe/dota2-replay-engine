package dev.dotaanal.model.event;

import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;

import java.util.Objects;

/** An item purchase by a hero. */
public record PurchaseEvent(
        String eventId,
        long matchId,
        Tick tick,
        ReplayTime gameTime,
        EventSource source,
        HeroSlot player,
        String itemName,
        long cost) implements GameEvent {

    public PurchaseEvent {
        EventFields.requireCommon(eventId, matchId, tick, gameTime, source);
        Objects.requireNonNull(player, "player");
        itemName = EventFields.name(itemName, "itemName");
        if (cost < 0) {
            throw new IllegalArgumentException("cost must be >= 0");
        }
    }

    @Override
    public EventType eventType() {
        return EventType.PURCHASE;
    }
}
