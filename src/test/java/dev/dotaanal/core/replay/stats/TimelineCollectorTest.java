package dev.dotaanal.core.replay.stats;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TimelineCollectorTest {

    private final TimelineCollector collector = new TimelineCollector();
    private final AtomicInteger reads = new AtomicInteger();

    private void offer(double replaySeconds) {
        collector.offer(replaySeconds, () -> {
            reads.incrementAndGet();
            return new ArrayList<>();
        });
    }

    private List<Integer> seconds() {
        return collector.samples().stream().map(TimelineCollector.Sample::gameSeconds).toList();
    }

    @Test
    void writesOneSamplePerGameMinuteAfterTheStart() {
        offer(50);
        collector.start(100);
        offer(100);
        offer(130);
        offer(160);
        offer(221);

        assertEquals(List.of(0, 60, 120), seconds());
        assertEquals(3, reads.get());
    }

    @Test
    void secondStartDoesNotMoveTheClock() {
        collector.start(100);
        collector.start(500);
        offer(160);

        assertEquals(100.0, collector.startSeconds());
        assertEquals(List.of(0), seconds());
        offer(161);
        assertEquals(List.of(0, 60), seconds());
    }

    @Test
    void pauseStopsTheGameClock() {
        collector.start(100);
        offer(100);
        collector.paused(130, true);
        offer(400);
        collector.paused(430, false);
        offer(459);
        assertEquals(List.of(0), seconds());
        offer(460);

        assertEquals(List.of(0, 60), seconds());
        assertEquals(List.of(List.of(130.0, 430.0)), collector.pauses());
    }

    @Test
    void keepsItemUsesInOrder() {
        collector.itemUsed(10, "npc_dota_hero_a", "item_blink");
        collector.itemUsed(11, "npc_dota_hero_b", "item_black_king_bar");

        assertEquals(List.of(
                new TimelineCollector.ItemUse(10, "npc_dota_hero_a", "item_blink"),
                new TimelineCollector.ItemUse(11, "npc_dota_hero_b", "item_black_king_bar")),
                collector.itemUses());
    }

    @Test
    void remembersTheFirstUltimateSeenForASlot() {
        collector.ultimate(3, null);
        collector.ultimate(3, "dark_seer_wall_of_replica");
        collector.ultimate(3, "other");

        assertEquals("dark_seer_wall_of_replica", collector.ultimateOf(3));
        assertEquals(null, collector.ultimateOf(4));
    }
}
