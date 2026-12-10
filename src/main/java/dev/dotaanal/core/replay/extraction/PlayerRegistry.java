package dev.dotaanal.core.replay.extraction;

import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.match.Team;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Stable Source 2 player-id → normalized slot mapping (blueprint §7.5).
 *
 * <p>The Source 2 {@code PlayerID_t} is not a Dota player slot: real DEMs use
 * even ids {@code 0..18}. Controllers provide identity, heroes provide the
 * hero name; either side may arrive first, so the slot is finalized when both
 * the playable team and hero name are known.
 */
public final class PlayerRegistry {

    public record PlayerEntry(int playerId, HeroSlot heroSlot, long accountId, String displayName) {
    }

    private static final class Entry {
        private final int playerId;
        private Integer teamNumber;
        private String heroName;
        private String displayName;
        private long accountId = -1L;
        private HeroSlot slot;

        private Entry(int playerId) {
            this.playerId = playerId;
        }
    }

    private final ParserDiagnostics diagnostics;
    private final Map<Integer, Entry> entries = new LinkedHashMap<>();

    public PlayerRegistry(ParserDiagnostics diagnostics) {
        this.diagnostics = Objects.requireNonNull(diagnostics, "diagnostics");
    }

    public void registerController(int playerId, int teamNumber, long steamId, String displayName) {
        if (!validatePlayerId(playerId) || !isPlayableTeam(teamNumber)) {
            return;
        }
        Entry entry = entries.computeIfAbsent(playerId, Entry::new);
        if (entry.teamNumber != null && entry.teamNumber != teamNumber) {
            diagnostics.warn("team conflict for Source 2 player id " + playerId
                    + ": " + entry.teamNumber + " vs " + teamNumber);
            diagnostics.increment("players.team_conflicts");
            return;
        }
        entry.teamNumber = teamNumber;
        if (steamId > 0L) {
            entry.accountId = steamId;
        }
        if (displayName != null && !displayName.isBlank()) {
            entry.displayName = displayName.trim();
        }
        finalizeSlot(entry);
    }

    public void registerHero(int playerId, int teamNumber, String heroName) {
        if (!validatePlayerId(playerId) || !isPlayableTeam(teamNumber)
                || heroName == null || heroName.isBlank()) {
            return;
        }
        Entry entry = entries.computeIfAbsent(playerId, Entry::new);
        if (entry.teamNumber != null && entry.teamNumber != teamNumber) {
            diagnostics.warn("team conflict for Source 2 player id " + playerId
                    + ": " + entry.teamNumber + " vs " + teamNumber);
            diagnostics.increment("players.team_conflicts");
            return;
        }
        entry.teamNumber = teamNumber;
        if (entry.heroName == null) {
            entry.heroName = heroName.trim();
        } else if (!entry.heroName.equalsIgnoreCase(heroName.trim())) {
            diagnostics.warn("hero name conflict for Source 2 player id " + playerId
                    + ": " + entry.heroName + " vs " + heroName);
            diagnostics.increment("players.hero_name_conflicts");
        }
        finalizeSlot(entry);
    }

    public Optional<HeroSlot> byPlayerId(int playerId) {
        Entry entry = entries.get(playerId);
        return entry == null || entry.slot == null ? Optional.empty() : Optional.of(entry.slot);
    }

    /** Resolves combat-log names (internal hero names, then display names). */
    public Optional<HeroSlot> byName(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        String needle = name.trim().toLowerCase(Locale.ROOT);
        for (Entry entry : entries.values()) {
            if (entry.slot != null && entry.heroName != null
                    && entry.heroName.toLowerCase(Locale.ROOT).equals(needle)) {
                return Optional.of(entry.slot);
            }
        }
        for (Entry entry : entries.values()) {
            if (entry.slot != null && entry.displayName != null
                    && entry.displayName.toLowerCase(Locale.ROOT).equals(needle)) {
                return Optional.of(entry.slot);
            }
        }
        return Optional.empty();
    }

    public List<PlayerEntry> players() {
        List<PlayerEntry> result = new ArrayList<>();
        entries.values().forEach(entry -> {
            if (entry.slot != null) {
                result.add(new PlayerEntry(entry.playerId, entry.slot, entry.accountId, entry.displayName));
            }
        });
        result.sort(Comparator.comparingInt(value -> value.heroSlot().slot()));
        return List.copyOf(result);
    }

    public int mappedCount() {
        return players().size();
    }

    private void finalizeSlot(Entry entry) {
        if (entry.slot != null || entry.teamNumber == null || entry.heroName == null) {
            return;
        }
        Team team = Team.fromDotaTeamNumber(entry.teamNumber);
        try {
            HeroSlot candidate = HeroSlot.fromSource2PlayerId(entry.playerId, team, entry.heroName);
            for (Entry other : entries.values()) {
                if (other != entry && other.slot != null && candidate.slot() == other.slot.slot()) {
                    diagnostics.warn("normalized slot conflict for player ids "
                            + other.playerId + " and " + entry.playerId + ": slot " + candidate.slot());
                    diagnostics.increment("players.slot_conflicts");
                    return;
                }
            }
            entry.slot = candidate;
            diagnostics.increment("players.mapped");
        } catch (IllegalArgumentException e) {
            diagnostics.warn("cannot map Source 2 player id " + entry.playerId
                    + " for team " + entry.teamNumber + ": " + e.getMessage());
            diagnostics.increment("players.unmapped");
        }
    }

    private boolean validatePlayerId(int playerId) {
        if (playerId < 0 || playerId % 2 != 0) {
            diagnostics.increment("players.non_player_ids_ignored");
            return false;
        }
        return true;
    }

    private static boolean isPlayableTeam(int teamNumber) {
        return teamNumber == 2 || teamNumber == 3;
    }
}
