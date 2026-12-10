package dev.dotaanal.core.replay.stats;

import dev.dotaanal.model.match.MatchPlayerStats;
import dev.dotaanal.model.match.MatchResult;
import dev.dotaanal.model.match.PlayerStatsSnapshot;
import skadistats.clarity.model.Entity;
import skadistats.clarity.model.FieldPath;
import skadistats.clarity.state.EntityState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads {@code CDOTA_PlayerResource}, {@code CDOTA_DataRadiant/Dire} and
 * {@code CDOTAGamerulesProxy} and builds the P3 statistics artifact.
 *
 * <p>Only confirmed entity fields are used. Missing fields stay UNKNOWN.
 */
public final class PlayerStatsCollector {

    private static final String PLAYER_RESOURCE = "CDOTA_PlayerResource";
    private static final String DATA_RADIANT = "CDOTA_DataRadiant";
    private static final String DATA_DIRE = "CDOTA_DataDire";
    private static final String GAME_RULES = "CDOTAGamerulesProxy";

    private static final int RADIANT_TEAM = MatchResult.RADIANT_TEAM;
    private static final int DIRE_TEAM = MatchResult.DIRE_TEAM;

    private Entity playerResource;
    private Entity radiantData;
    private Entity direData;
    private Entity gameRules;
    private double lastCombatSeconds = -1.0;
    private double lastStatsSeconds = -1.0;
    private double gameStartSeconds = -1.0;

    public void captureEntity(Entity entity) {
        String name = entity.getDtClass().getDtName();
        switch (name) {
            case PLAYER_RESOURCE -> playerResource = entity;
            case DATA_RADIANT -> radiantData = entity;
            case DATA_DIRE -> direData = entity;
            case GAME_RULES -> gameRules = entity;
            default -> { }
        }
    }

    public void observeCombatTime(float seconds) {
        if (Float.isFinite(seconds) && seconds > lastCombatSeconds) {
            lastCombatSeconds = seconds;
        }
    }

    /**
     * PLAYERSTATS snapshots stop at game end, so the last one is a better end
     * marker than arbitrary post-game combat-log lines (P3-01 evidence).
     */
    public void observeStatsTime(float seconds) {
        if (Float.isFinite(seconds) && seconds > lastStatsSeconds) {
            lastStatsSeconds = seconds;
        }
    }

    public MatchPlayerStats build(long matchId, MatchResult result) {
        List<String> limitations = new ArrayList<>();
        if (playerResource == null) {
            limitations.add("CDOTA_PlayerResource is absent; kills/deaths/assists remain UNKNOWN");
        }
        if (radiantData == null || direData == null) {
            limitations.add("CDOTA_DataRadiant/Dire is absent; economy remains UNKNOWN");
        }

        Map<String, String> resource = fields(playerResource);
        if (gameRules != null) {
            Map<String, String> rules = fields(gameRules);
            gameStartSeconds = number(rules.get("m_pGameRules.m_flGameStartTime"));
        }

        Integer durationSeconds = null;
        String method = "UNKNOWN";
        if (lastStatsSeconds > 0.0 && gameStartSeconds > 0.0 && lastStatsSeconds > gameStartSeconds) {
            durationSeconds = (int) Math.round(lastStatsSeconds - gameStartSeconds);
            method = MatchPlayerStats.METHOD_LAST_PLAYERSTATS_MINUS_START;
        } else if (lastCombatSeconds > 0.0 && gameStartSeconds > 0.0
                && lastCombatSeconds > gameStartSeconds) {
            durationSeconds = (int) Math.round(lastCombatSeconds - gameStartSeconds);
            method = MatchPlayerStats.METHOD_LAST_COMBAT_MINUS_START;
            limitations.add("game end fell back to the last combat-log line; it may include post-game frames");
        } else {
            limitations.add("game duration is UNKNOWN: game start or last combat-log time is absent");
        }

        Map<String, String> radiant = fields(radiantData);
        Map<String, String> dire = fields(direData);

        List<PlayerStatsSnapshot> players = new ArrayList<>();
        for (int index = 0; index < 10; index++) {
            boolean radiantSide = index < 5;
            String prefix = String.format("m_vecPlayerTeamData.%04d.", index);
            Integer teamSlot = integer(resource.get(prefix + "m_iTeamSlot"));
            if (teamSlot == null || teamSlot < 0 || teamSlot > 4) {
                limitations.add("player index " + index + " has no confirmed team slot");
                continue;
            }
            int slot = radiantSide ? teamSlot : 5 + teamSlot;
            long accountId = longValue(resource.get(
                    String.format("m_vecPlayerData.%04d.m_iPlayerSteamID", index)));
            int team = radiantSide ? RADIANT_TEAM : DIRE_TEAM;
            String heroName = result.players().stream()
                    .filter(player -> player.steamId() == accountId)
                    .map(MatchResult.PlayerInfo::heroName)
                    .findFirst()
                    .orElse("UNKNOWN");

            Map<String, String> data = radiantSide ? radiant : dire;
            String dataPrefix = String.format("m_vecDataTeam.%04d.", teamSlot);

            Long earnedGold = longValue(data.get(dataPrefix + "m_iTotalEarnedGold"));
            Long earnedXp = longValue(data.get(dataPrefix + "m_iTotalEarnedXP"));
            Integer gpm = rate(earnedGold, durationSeconds);
            Integer xpm = rate(earnedXp, durationSeconds);

            Boolean win = accountId > 0L ? result.wonBy(accountId) : null;

            players.add(new PlayerStatsSnapshot(
                    slot,
                    radiantSide ? "radiant" : "dire",
                    heroName,
                    accountId > 0L ? accountId : null,
                    integer(resource.get(prefix + "m_iKills")),
                    integer(resource.get(prefix + "m_iDeaths")),
                    integer(resource.get(prefix + "m_iAssists")),
                    integer(resource.get(prefix + "m_iLevel")),
                    integer(data.get(dataPrefix + "m_iNetWorth")),
                    earnedGold,
                    earnedXp,
                    integer(data.get(dataPrefix + "m_iLastHitCount")),
                    integer(data.get(dataPrefix + "m_iDenyCount")),
                    gpm,
                    xpm,
                    round(data.get(dataPrefix + "m_flHeroDamage")),
                    round(data.get(dataPrefix + "m_flTowerDamage")),
                    round(data.get(dataPrefix + "m_fHealing")),
                    integer(data.get(dataPrefix + "m_iObserverWardsPlaced")),
                    integer(data.get(dataPrefix + "m_iSentryWardsPlaced")),
                    integer(data.get(dataPrefix + "m_iWardsPurchased")),
                    integer(data.get(dataPrefix + "m_iWardsDestroyed")),
                    integer(data.get(dataPrefix + "m_iCreepsStacked")),
                    integer(data.get(dataPrefix + "m_iCampsStacked")),
                    integer(data.get(dataPrefix + "m_iRunePickups")),
                    integer(data.get(dataPrefix + "m_iTPScrollsPurchased")),
                    win));
        }
        players.sort(java.util.Comparator.comparingInt(PlayerStatsSnapshot::slot));

        limitations.add("Economy comes from replay DataTeam entities; the canonical JSONL schema is unchanged.");
        limitations.add("GPM/XPM divide total earned gold/XP by the confirmed game duration; they are rates, not verdicts.");
        limitations.add("Role and lane are not stored in these artifacts and stay UNKNOWN.");
        return new MatchPlayerStats(matchId, result.gameWinner().isPresent()
                ? result.gameWinner().getAsInt() : null, durationSeconds, method, players, limitations);
    }

    private static Integer rate(Long total, Integer durationSeconds) {
        if (total == null || durationSeconds == null || durationSeconds <= 0) {
            return null;
        }
        double minutes = durationSeconds / 60.0;
        return (int) Math.round(total / minutes);
    }

    private static Integer round(String raw) {
        Double value = number(raw);
        return value == null ? null : (int) Math.round(value);
    }

    private static Map<String, String> fields(Entity entity) {
        Map<String, String> out = new LinkedHashMap<>();
        if (entity == null) {
            return out;
        }
        EntityState state = entity.getState();
        var iterator = state.fieldPathIterator();
        while (iterator.hasNext()) {
            FieldPath path = iterator.next();
            String name = entity.getNameForFieldPath(path);
            if (name == null || name.endsWith(".m_vecPlayerEventData")
                    || name.contains("m_vecPlayerEventData.")
                    || name.contains("m_vecPeriodicResources.")
                    || name.contains("m_nCandyPointsReason.")
                    || name.contains("m_nSuggestedHeroes.")
                    || name.contains("m_bBanSuggestedHeroes.")
                    || name.contains("m_iCaptainPlayerIDs.")
                    || name.contains("m_vecDisabledRandomHerosByPlayerID.")) {
                continue;
            }
            Optional<String> value = read(state, path);
            value.ifPresent(text -> out.put(name, text));
        }
        return out;
    }

    private static Optional<String> read(EntityState state, FieldPath path) {
        try {
            Object value = EntityState.getValueForFieldPath(state, path);
            return value == null ? Optional.empty() : Optional.of(String.valueOf(value));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private static Integer integer(String raw) {
        Long value = longValue(raw);
        return value == null ? null : value.intValue();
    }

    private static Long longValue(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ignored) {
            // EntityState may expose some 64-bit fields as floats; fall through.
        }
        Double value = number(raw);
        return value == null ? null : Math.round(value);
    }

    private static Double number(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            double value = Double.parseDouble(raw.trim());
            return Double.isFinite(value) ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
