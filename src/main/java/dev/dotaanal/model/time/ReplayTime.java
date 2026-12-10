package dev.dotaanal.model.time;

import java.util.Locale;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Seconds elapsed since the start of the replay.
 *
 * <p>This is the confirmed replay-relative scale from ADR-004: derived from
 * {@code millisPerTick} and calibrated against the DEM header. It is
 * <strong>not</strong> the Dota in-game clock ({@link MatchClock}).
 */
public final class ReplayTime implements Comparable<ReplayTime> {

    public static final ReplayTime UNKNOWN = new ReplayTime(false, Double.NaN);

    private final boolean known;
    private final double seconds;

    private ReplayTime(boolean known, double seconds) {
        this.known = known;
        this.seconds = seconds;
    }

    public static ReplayTime ofSeconds(double seconds) {
        if (!Double.isFinite(seconds) || seconds < 0.0) {
            throw new IllegalArgumentException("replay time must be finite and >= 0, got " + seconds);
        }
        return new ReplayTime(true, seconds);
    }

    public boolean isKnown() {
        return known;
    }

    /**
     * @throws IllegalStateException if this value is {@link #UNKNOWN}
     */
    public double seconds() {
        if (!known) {
            throw new IllegalStateException("replay time is UNKNOWN");
        }
        return seconds;
    }

    public OptionalDouble asOptional() {
        return known ? OptionalDouble.of(seconds) : OptionalDouble.empty();
    }

    /** Formats as {@code mm:ss.ss} for human-readable reports. */
    public String format() {
        if (!known) {
            return "UNKNOWN";
        }
        long minutes = (long) (seconds / 60.0);
        return String.format(Locale.ROOT, "%d:%05.2f", minutes, seconds - minutes * 60.0);
    }

    /** UNKNOWN sorts before every known time. */
    @Override
    public int compareTo(ReplayTime other) {
        Objects.requireNonNull(other, "other");
        if (known != other.known) {
            return known ? 1 : -1;
        }
        return known ? Double.compare(seconds, other.seconds) : 0;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ReplayTime other)) return false;
        return known == other.known && Double.compare(seconds, other.seconds) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(known, seconds);
    }

    @Override
    public String toString() {
        return known ? String.format(Locale.ROOT, "%.3fs", seconds) : "UNKNOWN";
    }
}
