package dev.dotaanal.core.replay.processors;

import dev.dotaanal.core.replay.extraction.ExtractionContext;
import dev.dotaanal.core.replay.extraction.ExtractionProcessor;
import dev.dotaanal.model.match.HeroSlot;
import skadistats.clarity.event.Insert;
import skadistats.clarity.model.Entity;
import skadistats.clarity.model.FieldPath;
import skadistats.clarity.processor.entities.Entities;
import skadistats.clarity.processor.entities.OnEntityCreated;
import skadistats.clarity.processor.entities.OnEntityPropertyChanged;
import skadistats.clarity.processor.entities.UsesEntities;
import skadistats.clarity.processor.runner.Context;
import skadistats.clarity.processor.stringtables.StringTables;
import skadistats.clarity.processor.stringtables.UsesStringTable;

import java.util.Locale;
import java.util.Optional;

/**
 * Maps Source 2 player ids to normalized slots (blueprint §7.5).
 *
 * <p>Controllers supply identity and account ids; hero entities supply hero
 * names via {@code UnitNames}. Either side may arrive first.
 */
@UsesEntities
@UsesStringTable("UnitNames")
public final class PlayerRegistryProcessor implements ExtractionProcessor {

    private static final String HERO_CLASS_PREFIX = "CDOTA_Unit_Hero_";

    @Insert
    private Context clarity;

    private final ExtractionContext extraction;

    public PlayerRegistryProcessor(ExtractionContext extraction) {
        this.extraction = extraction;
    }

    @OnEntityCreated
    public void onEntityCreated(Entity entity) {
        String dtName = entity.getDtClass().getDtName();
        if ("CDOTAPlayerController".equals(dtName)) {
            registerController(entity);
        } else if (dtName.startsWith(HERO_CLASS_PREFIX)) {
            registerHero(entity);
        }
    }

    @OnEntityPropertyChanged(classPattern = "CDOTAPlayerController",
            propertyPattern = "m_nPlayerID|m_iTeamNum|m_steamID|m_iszPlayerName")
    public void onControllerChanged(Entity entity, FieldPath fieldPath) {
        registerController(entity);
    }

    @OnEntityPropertyChanged(classPattern = "CDOTA_Unit_Hero_.*",
            propertyPattern = "m_iPlayerID|m_iTeamNum|m_iUnitNameStringTableIndex")
    public void onHeroChanged(Entity entity, FieldPath fieldPath) {
        registerHero(entity);
    }

    private void registerController(Entity entity) {
        int playerId = intProp(entity, "m_nPlayerID", -1);
        if (!isPlayerId(playerId)) {
            return;
        }
        int team = intProp(entity, "m_iTeamNum", -1);
        long steamId = longProp(entity, "m_steamID", -1L);
        String name = stringProp(entity, "m_iszPlayerName", null);
        extraction.players().registerController(playerId, team, steamId, name);
    }

    private void registerHero(Entity entity) {
        int playerId = intProp(entity, "m_iPlayerID", -1);
        if (!isPlayerId(playerId)) {
            return;
        }
        int team = intProp(entity, "m_iTeamNum", -1);
        String heroName = resolveHeroName(entity);
        extraction.heroes().trackEntity(playerId, entity.getIndex(), entity.getSerial());
        extraction.players().registerHero(playerId, team, heroName);
        Optional<HeroSlot> slot = extraction.players().byPlayerId(playerId);
        slot.ifPresent(value -> extraction.heroes().bindSlot(playerId, value));
    }

    private String resolveHeroName(Entity entity) {
        if (entity.hasProperty("m_iUnitNameStringTableIndex")) {
            int index = entity.getInt("m_iUnitNameStringTableIndex");
            StringTables tables = clarity != null ? clarity.getProcessor(StringTables.class) : null;
            var table = tables == null ? null : tables.forName("UnitNames");
            if (index >= 0 && table != null && table.hasIndex(index)) {
                String name = table.getNameByIndex(index);
                if (name != null && !name.isBlank()) {
                    return name.trim();
                }
            }
        }
        String dtName = entity.getDtClass().getDtName();
        return "npc_dota_hero_" + dtName.substring(HERO_CLASS_PREFIX.length()).toLowerCase(Locale.ROOT);
    }

    private static boolean isPlayerId(int playerId) {
        return playerId >= 0 && playerId % 2 == 0;
    }

    private static int intProp(Entity entity, String name, int fallback) {
        try {
            return entity.hasProperty(name) ? entity.getInt(name) : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static long longProp(Entity entity, String name, long fallback) {
        try {
            return entity.hasProperty(name) ? entity.getLong(name) : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static String stringProp(Entity entity, String name, String fallback) {
        try {
            if (!entity.hasProperty(name)) {
                return fallback;
            }
            Object value = entity.getProperty(name);
            String result = value == null ? "" : String.valueOf(value).trim();
            return result.isEmpty() ? fallback : result;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    @Override
    public void finish(ExtractionContext context) {
        context.diagnostics().complete("PlayerRegistryProcessor");
    }
}
