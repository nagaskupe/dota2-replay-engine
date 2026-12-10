package dev.dotaanal.core.replay.processors;

import dev.dotaanal.core.replay.extraction.ExtractionContext;
import dev.dotaanal.core.replay.extraction.ExtractionProcessor;
import dev.dotaanal.core.replay.stats.TimelineCollector;
import skadistats.clarity.event.Insert;
import skadistats.clarity.model.CombatLogEntry;
import skadistats.clarity.model.Entity;
import skadistats.clarity.processor.entities.Entities;
import skadistats.clarity.processor.gameevents.OnCombatLogEntry;
import skadistats.clarity.processor.stringtables.StringTables;
import skadistats.clarity.processor.stringtables.UsesStringTable;
import skadistats.clarity.processor.entities.OnEntityCreated;
import skadistats.clarity.processor.entities.UsesEntities;
import skadistats.clarity.processor.reader.OnTickEnd;
import skadistats.clarity.processor.runner.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * Samples per-player economy and inventory once a game minute from the same
 * entities as P3 stats, and records item activations from the combat log.
 */
@UsesEntities
@UsesStringTable("EntityNames")
public final class TimelineProcessor implements ExtractionProcessor {

    private static final int INVALID_HANDLE = 16777215;
    private static final int INVENTORY_SLOTS = 6;
    /** Dota keeps the ultimate in the sixth ability slot. */
    private static final int ULTIMATE_INDEX = 5;

    @Insert
    private Context clarity;

    private final TimelineCollector collector = new TimelineCollector();
    private Entity playerResource;
    private Entity radiantData;
    private Entity direData;
    private Entity gameRules;

    public TimelineCollector timeline() {
        return collector;
    }

    @OnEntityCreated
    public void onEntityCreated(Entity entity) {
        switch (entity.getDtClass().getDtName()) {
            case "CDOTA_PlayerResource" -> playerResource = entity;
            case "CDOTA_DataRadiant" -> radiantData = entity;
            case "CDOTA_DataDire" -> direData = entity;
            case "CDOTAGamerulesProxy" -> gameRules = entity;
            default -> { }
        }
    }

    @OnCombatLogEntry
    public void onCombatLogEntry(CombatLogEntry entry) {
        if (clarity == null || clarity.getTick() < 0 || !entry.hasType()
                || !"DOTA_COMBATLOG_ITEM".equals(entry.getType().name())
                || !entry.hasAttackerName() || !entry.hasInflictorName()) {
            return;
        }
        collector.itemUsed(seconds(), entry.getAttackerName(), entry.getInflictorName());
    }

    private double seconds() {
        return clarity.getTick() * clarity.getMillisPerTick() / 1000.0;
    }

    @OnTickEnd
    public void onTickEnd(boolean synthetic) {
        if (synthetic || clarity == null || gameRules == null || clarity.getTick() < 0) {
            return;
        }
        double now = seconds();
        if (gameRules.hasProperty("m_pGameRules.m_flGameStartTime")
                && ((Number) gameRules.getProperty("m_pGameRules.m_flGameStartTime")).floatValue() > 0f) {
            collector.start(now);
        }
        collector.paused(now, gameRules.hasProperty("m_pGameRules.m_bGamePaused")
                && Boolean.TRUE.equals(gameRules.getProperty("m_pGameRules.m_bGamePaused")));
        collector.offer(now, this::read);
    }

    private List<TimelineCollector.PlayerSample> read() {
        List<TimelineCollector.PlayerSample> players = new ArrayList<>();
        for (int index = 0; index < 10; index++) {
            boolean radiant = index < 5;
            Integer teamSlot = integer(playerResource,
                    String.format("m_vecPlayerTeamData.%04d.m_iTeamSlot", index));
            if (teamSlot == null || teamSlot < 0 || teamSlot > 4) {
                continue;
            }
            Entity data = radiant ? radiantData : direData;
            String prefix = String.format("m_vecDataTeam.%04d.", teamSlot);
            int slot = radiant ? teamSlot : 5 + teamSlot;
            Entity hero = entity(playerResource,
                    String.format("m_vecPlayerTeamData.%04d.m_hSelectedHero", index));
            collector.ultimate(slot, name(entity(hero, "m_vecAbilities." + String.format("%04d", ULTIMATE_INDEX))));
            players.add(new TimelineCollector.PlayerSample(
                    slot,
                    integer(data, prefix + "m_iNetWorth"),
                    integer(data, prefix + "m_iTotalEarnedGold"),
                    integer(data, prefix + "m_iTotalEarnedXP"),
                    integer(data, prefix + "m_iLastHitCount"),
                    integer(data, prefix + "m_iDenyCount"),
                    inventory(hero)));
        }
        return players;
    }

    /** Names of the six main inventory slots, or null when the hero is unknown. */
    private List<String> inventory(Entity hero) {
        if (hero == null) {
            return null;
        }
        List<String> items = new ArrayList<>();
        for (int index = 0; index < INVENTORY_SLOTS; index++) {
            String item = name(entity(hero, "m_hItems." + String.format("%04d", index)));
            if (item != null) {
                items.add(item);
            }
        }
        return items;
    }

    private Entity entity(Entity owner, String property) {
        Integer handle = integer(owner, property);
        if (handle == null || handle < 0 || handle == INVALID_HANDLE) {
            return null;
        }
        return clarity.getProcessor(Entities.class).getByHandle(handle);
    }

    private String name(Entity entity) {
        Integer index = integer(entity, "m_pEntity.m_nameStringTableIndex");
        var table = clarity.getProcessor(StringTables.class).forName("EntityNames");
        if (index == null || index < 0 || table == null || !table.hasIndex(index)) {
            return null;
        }
        String name = table.getNameByIndex(index);
        return name == null || name.isBlank() ? null : name;
    }

    private static Integer integer(Entity entity, String name) {
        if (entity == null || !entity.hasProperty(name)) {
            return null;
        }
        Object value = entity.getProperty(name);
        return value instanceof Number number ? number.intValue() : null;
    }

    @Override
    public void finish(ExtractionContext context) {
        context.diagnostics().fact("timeline.samples", collector.samples().size());
        context.diagnostics().complete("TimelineProcessor");
    }
}
