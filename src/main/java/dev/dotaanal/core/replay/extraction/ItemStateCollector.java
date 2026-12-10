package dev.dotaanal.core.replay.extraction;

import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.time.Tick;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Bounded collection of observed hero item slots (blueprint §7.8). */
public final class ItemStateCollector {

    /** Raw Source 2 slot index; its inventory/backpack/stash meaning is UNKNOWN. */
    public record Snapshot(Tick tick, HeroSlot player, int slotIndex, String itemName, int entityHandle) {
        public Snapshot {
            Objects.requireNonNull(tick, "tick");
            Objects.requireNonNull(player, "player");
            Objects.requireNonNull(itemName, "itemName");
            if (slotIndex < 0 || entityHandle < 0) {
                throw new IllegalArgumentException("slotIndex and entityHandle must be >= 0");
            }
        }
    }

    private static final int MAX_SNAPSHOTS = 10_000;

    private final ParserDiagnostics diagnostics;
    private final List<Snapshot> snapshots = new ArrayList<>();

    public ItemStateCollector(ParserDiagnostics diagnostics) {
        this.diagnostics = Objects.requireNonNull(diagnostics, "diagnostics");
    }

    public boolean add(Snapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        if (snapshots.size() >= MAX_SNAPSHOTS) {
            diagnostics.increment("items.snapshot_limit_reached");
            return false;
        }
        snapshots.add(snapshot);
        diagnostics.increment("items.snapshots");
        return true;
    }

    public List<Snapshot> snapshots() {
        return List.copyOf(snapshots);
    }

    public int size() {
        return snapshots.size();
    }
}
