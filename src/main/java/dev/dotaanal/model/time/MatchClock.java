package dev.dotaanal.model.time;

import java.util.Locale;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Dota in-game clock (the mm:ss shown to the viewer).
 *
 * <p>No reliable source was found in Phase 0, so instances stay
 * {@link #UNKNOWN}. The factory below exists only for a future ADR that
 * confirms an in-game time source; until then analyzers must handle an
 * unknown clock and use {@link ReplayTime} for temporal comparisons.
 */
public final class MatchClock {

    public static final MatchClock UNKNOWN = new MatchClock(false, Double.NaN);

    private final boolean known;
    private final double seconds;

    private MatchClock(boolean known, double seconds) {
        this.known = known;
        this.seconds = seconds;
    }

    /** Only callable after a separate validation of an in-game clock source. */
    public static MatchClock ofSeconds(double seconds) {
        if (!Double.isFinite(seconds) || seconds < 0.0) {
            throw new IllegalArgumentException("match clock must be finite and >= 0, got " + seconds);
        }
        return new MatchClock(true, seconds);
    }

    public boolean isKnown() {
        return known;
    }

    /**
     * @throws IllegalStateException if the clock is {@link #UNKNOWN}
     */
    public double seconds() {
        if (!known) {
            throw new IllegalStateException("match clock is UNKNOWN");
        }
        return seconds;
    }

    public OptionalDouble asOptional() {
        return known ? OptionalDouble.of(seconds) : OptionalDouble.empty();
    }

    public String format() {
        if (!known) {
            return "UNKNOWN";
        }
        long minutes = (long) (seconds / 60.0);
        return String.format(Locale.ROOT, "%d:%05.2f", minutes, seconds - minutes * 60.0);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MatchClock other)) return false;
        return known == other.known && Double.compare(seconds, other.seconds) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(known, seconds);
    }

    @Override
    public String toString() {
        return format();
    }
}
