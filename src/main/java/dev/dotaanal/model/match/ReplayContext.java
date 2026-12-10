package dev.dotaanal.model.match;

import dev.dotaanal.model.time.Tick;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Runtime facts gathered during one replay pass (engine, build, tick interval).
 *
 * <p>Extracted inside {@code core/replay} from Clarity's {@code Context}, but
 * expressed only with domain types.
 */
public record ReplayContext(
        Optional<String> engineType,
        Optional<Integer> buildNumber,
        Optional<Integer> gameVersion,
        OptionalDouble millisPerTick,
        Optional<Tick> lastTick) {

    public static final ReplayContext UNKNOWN = new ReplayContext(
            Optional.empty(), Optional.empty(), Optional.empty(), OptionalDouble.empty(), Optional.empty());

    public ReplayContext {
        Objects.requireNonNull(engineType, "engineType");
        Objects.requireNonNull(buildNumber, "buildNumber");
        Objects.requireNonNull(gameVersion, "gameVersion");
        Objects.requireNonNull(millisPerTick, "millisPerTick");
        Objects.requireNonNull(lastTick, "lastTick");
    }
}
