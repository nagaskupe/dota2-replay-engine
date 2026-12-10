package dev.dotaanal.core.replay.processors;

import dev.dotaanal.core.replay.extraction.ExtractionContext;
import dev.dotaanal.core.replay.extraction.ExtractionProcessor;
import dev.dotaanal.core.replay.extraction.ItemStateCollector;
import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.time.Tick;
import skadistats.clarity.event.Insert;
import skadistats.clarity.model.Entity;
import skadistats.clarity.processor.entities.Entities;
import skadistats.clarity.processor.entities.UsesEntities;
import skadistats.clarity.processor.reader.OnTickEnd;
import skadistats.clarity.processor.runner.Context;
import skadistats.clarity.processor.stringtables.StringTables;
import skadistats.clarity.processor.stringtables.UsesStringTable;

import java.util.Map;
import java.util.Optional;

/**
 * Samples raw hero item slots into match metadata (blueprint §7.8).
 *
 * <p>The Source 2 slot index ({@code m_hItems.N}) is preserved as-is. Mapping
 * those indices to inventory/backpack/stash is not confirmed and stays UNKNOWN.
 */
@UsesEntities
@UsesStringTable("EntityNames")
public final class ItemStateProcessor implements ExtractionProcessor {

    private static final String HERO_CLASS_PREFIX = "CDOTA_Unit_Hero_";
    private static final String ITEM_CLASS_PREFIX = "CDOTA_Item_";
    private static final int INVALID_HANDLE = 16777215;
    private static final int MAX_SLOT_INDEX = 23;
    private static final double SAMPLING_SECONDS = 30.0;

    @Insert
    private Context clarity;

    private final ExtractionContext extraction;
    private long nextSampleTick = -1L;

    public ItemStateProcessor(ExtractionContext extraction) {
        this.extraction = extraction;
    }

    @OnTickEnd
    public void onTickEnd(boolean synthetic) {
        if (synthetic || clarity == null) {
            return;
        }
        int tickValue = clarity.getTick();
        if (tickValue < 0) {
            return;
        }
        long tick = tickValue;
        long interval = samplingIntervalTicks();
        if (nextSampleTick < 0L) {
            nextSampleTick = tick + interval;
            return;
        }
        if (tick < nextSampleTick) {
            return;
        }
        nextSampleTick = tick + interval;
        sample(Tick.of(tick));
    }

    private long samplingIntervalTicks() {
        double ticksPerSecond = extraction.clock().isCalibrated()
                ? extraction.clock().ticksPerSecond() : 30.0;
        return Math.max(1L, Math.round(SAMPLING_SECONDS * ticksPerSecond));
    }

    private void sample(Tick tick) {
        Entities entities = clarity.getProcessor(Entities.class);
        entities.stream()
                .filter(entity -> entity.getDtClass().getDtName().startsWith(HERO_CLASS_PREFIX))
                .filter(entity -> entity.hasProperty("m_iPlayerID"))
                .forEach(entity -> sampleHero(tick, entities, entity));
    }

    private void sampleHero(Tick tick, Entities entities, Entity hero) {
        int playerId = hero.getInt("m_iPlayerID");
        if (playerId < 0 || playerId % 2 != 0
                || !extraction.heroes().isCanonical(playerId, hero.getIndex(), hero.getSerial())) {
            return;
        }
        Optional<HeroSlot> slot = extraction.players().byPlayerId(playerId);
        if (slot.isEmpty()) {
            return;
        }
        for (int slotIndex = 0; slotIndex <= MAX_SLOT_INDEX; slotIndex++) {
            String path = "m_hItems." + slotIndex;
            if (!hero.hasProperty(path)) {
                continue;
            }
            int handle;
            try {
                handle = hero.getInt(path);
            } catch (RuntimeException e) {
                extraction.diagnostics().increment("items.invalid_handle");
                continue;
            }
            if (handle == INVALID_HANDLE || handle < 0) {
                continue;
            }
            Entity item = entities.getByHandle(handle);
            if (item == null || !item.getDtClass().getDtName().startsWith(ITEM_CLASS_PREFIX)) {
                continue;
            }
            String itemName = resolveItemName(item);
            if (itemName == null || !itemName.startsWith("item_")) {
                continue;
            }
            extraction.items().add(new ItemStateCollector.Snapshot(
                    tick, slot.get(), slotIndex, itemName, handle));
        }
    }

    private String resolveItemName(Entity item) {
        if (!item.hasProperty("m_pEntity.m_nameStringTableIndex")) {
            return null;
        }
        int index = item.getInt("m_pEntity.m_nameStringTableIndex");
        StringTables tables = clarity.getProcessor(StringTables.class);
        var table = tables == null ? null : tables.forName("EntityNames");
        if (index < 0 || table == null || !table.hasIndex(index)) {
            extraction.diagnostics().increment("items.unresolved_name");
            return null;
        }
        String name = table.getNameByIndex(index);
        return name == null || name.isBlank() ? null : name.trim();
    }

    @Override
    public void finish(ExtractionContext context) {
        context.diagnostics().complete("ItemStateProcessor");
    }
}
