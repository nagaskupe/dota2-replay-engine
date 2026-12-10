package dev.dotaanal.core.replay.processors;

import dev.dotaanal.core.replay.extraction.ExtractionContext;
import dev.dotaanal.core.replay.extraction.ExtractionProcessor;
import dev.dotaanal.core.replay.stats.PlayerStatsCollector;
import dev.dotaanal.model.match.MatchPlayerStats;
import dev.dotaanal.model.match.MatchResult;
import skadistats.clarity.model.CombatLogEntry;
import skadistats.clarity.model.Entity;
import skadistats.clarity.processor.entities.OnEntityCreated;
import skadistats.clarity.processor.entities.UsesEntities;
import skadistats.clarity.processor.gameevents.OnCombatLogEntry;

/**
 * Collects P3 facts from replay entities in the same pass as events.
 *
 * <p>Confirmed sources (see {@code docs/research/P3_METRICS_SOURCES.md}):
 * {@code CDOTA_PlayerResource} for K/D/A, {@code CDOTA_DataRadiant/Dire} for
 * economy, {@code CDOTAGamerulesProxy.m_flGameStartTime} for the duration
 * offset, and the DEM header for the winner.
 */
@UsesEntities
public final class PlayerStatsProcessor implements ExtractionProcessor {

    private final ExtractionContext extraction;
    private final MatchResult result;
    private final PlayerStatsCollector collector = new PlayerStatsCollector();
    private MatchPlayerStats stats;

    public PlayerStatsProcessor(ExtractionContext extraction, MatchResult result) {
        this.extraction = extraction;
        this.result = result == null ? MatchResult.unknown() : result;
    }

    public MatchPlayerStats stats() {
        return stats;
    }

    @OnEntityCreated
    public void onEntityCreated(Entity entity) {
        collector.captureEntity(entity);
    }

    @OnCombatLogEntry
    public void onCombatLogEntry(CombatLogEntry entry) {
        if (!entry.hasTimestamp()) {
            return;
        }
        collector.observeCombatTime(entry.getTimestamp());
        if (entry.hasType() && "DOTA_COMBATLOG_PLAYERSTATS".equals(entry.getType().name())) {
            collector.observeStatsTime(entry.getTimestamp());
        }
    }

    @Override
    public void finish(ExtractionContext context) {
        stats = collector.build(context.matchId(), result);
        context.diagnostics().fact("player_stats.players", stats.players().size());
        context.diagnostics().fact("player_stats.result",
                stats.gameWinner() == null ? "UNKNOWN" : stats.gameWinner());
        context.diagnostics().fact("player_stats.duration_seconds",
                stats.durationSeconds() == null ? "UNKNOWN" : stats.durationSeconds());
        if (stats.players().size() != 10) {
            context.diagnostics().warn("player stats contain " + stats.players().size()
                    + " players (expected 10)");
        }
        context.diagnostics().complete("PlayerStatsProcessor");
    }
}
