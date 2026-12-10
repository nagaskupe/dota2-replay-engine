package dev.dotaanal.core.replay;

import dev.dotaanal.model.match.ReplayContext;
import dev.dotaanal.model.time.Tick;
import skadistats.clarity.event.Insert;
import skadistats.clarity.model.CombatLogEntry;
import skadistats.clarity.processor.gameevents.OnCombatLogEntry;
import skadistats.clarity.processor.runner.Context;

import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Captures runtime {@code Context} facts during one replay pass.
 *
 * <p>Lives inside the extraction layer and converts Clarity values to
 * {@link ReplayContext} immediately; it does not pass Clarity objects on.
 * The last tick is taken from combat-log callbacks, the same source validated
 * in Phase 0 (`docs/research/INSPECT_USAGE.md` §4.1).
 */
public final class ReplayContextProbe {

    @Insert
    private Context context;

    private int lastTick = -1;
    private boolean sawCombatLog;

    @OnCombatLogEntry
    public void onCombatLogEntry(CombatLogEntry entry) {
        sawCombatLog = true;
        int tick = context.getTick();
        if (tick > lastTick) {
            lastTick = tick;
        }
    }

    public ReplayContext result() {
        if (!sawCombatLog || context == null) {
            return ReplayContext.UNKNOWN;
        }
        return new ReplayContext(
                context.getEngineType() == null ? Optional.empty() : Optional.of(context.getEngineType().toString()),
                context.getBuildNumber() > 0 ? Optional.of(context.getBuildNumber()) : Optional.empty(),
                context.getGameVersion() > 0 ? Optional.of(context.getGameVersion()) : Optional.empty(),
                Float.isFinite(context.getMillisPerTick()) && context.getMillisPerTick() > 0.0f
                        ? OptionalDouble.of(context.getMillisPerTick()) : OptionalDouble.empty(),
                lastTick >= 0 ? Optional.of(Tick.of(lastTick)) : Optional.empty());
    }
}
