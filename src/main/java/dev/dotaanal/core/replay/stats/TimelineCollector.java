package dev.dotaanal.core.replay.stats;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * One economy sample per game minute. The game clock starts at the horn and
 * stands still while the match is paused, unlike the replay clock.
 */
public final class TimelineCollector {

    private static final int INTERVAL_SECONDS = 60;

    public record PlayerSample(int slot, Integer netWorth, Integer earnedGold, Integer earnedXp,
                               Integer lastHits, Integer denies, List<String> items) {
    }

    /** An item activation, in replay seconds. */
    public record ItemUse(double seconds, String hero, String item) {
    }

    public record Sample(int gameSeconds, List<PlayerSample> players) {
    }

    private final List<Sample> samples = new ArrayList<>();
    private final List<List<Double>> pauses = new ArrayList<>();
    private final List<ItemUse> itemUses = new ArrayList<>();
    private final Map<Integer, String> ultimates = new HashMap<>();
    private Double startSeconds;
    private Double pausedSince;
    private double pausedTotal;
    private int next;

    public void start(double replaySeconds) {
        if (startSeconds == null) {
            startSeconds = replaySeconds;
        }
    }

    /** Pauses before the horn do not move the game clock, so they are ignored. */
    public void paused(double replaySeconds, boolean paused) {
        if (startSeconds == null) {
            return;
        }
        if (paused && pausedSince == null) {
            pausedSince = replaySeconds;
        } else if (!paused && pausedSince != null) {
            pauses.add(List.of(pausedSince, replaySeconds));
            pausedTotal += replaySeconds - pausedSince;
            pausedSince = null;
        }
    }

    public void offer(double replaySeconds, Supplier<List<PlayerSample>> read) {
        if (startSeconds == null || pausedSince != null
                || replaySeconds - startSeconds - pausedTotal < next) {
            return;
        }
        samples.add(new Sample(next, read.get()));
        next += INTERVAL_SECONDS;
    }

    public void itemUsed(double replaySeconds, String hero, String item) {
        itemUses.add(new ItemUse(replaySeconds, hero, item));
    }

    public void ultimate(int slot, String ability) {
        if (ability != null) {
            ultimates.putIfAbsent(slot, ability);
        }
    }

    public List<ItemUse> itemUses() {
        return List.copyOf(itemUses);
    }

    public String ultimateOf(int slot) {
        return ultimates.get(slot);
    }

    /** Replay-relative time of the horn, or null if it never sounded. */
    public Double startSeconds() {
        return startSeconds;
    }

    public List<Sample> samples() {
        return List.copyOf(samples);
    }

    /** Finished pauses as [from, to] in replay seconds. */
    public List<List<Double>> pauses() {
        return List.copyOf(pauses);
    }
}
