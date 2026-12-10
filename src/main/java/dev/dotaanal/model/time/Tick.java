package dev.dotaanal.model.time;

import java.util.Objects;
import java.util.OptionalLong;

/**
 * Raw replay tick counter.
 *
 * <p>A tick is an ordinal counter, not a unit of time. Never divide it by 60 to
 * obtain "game minutes" — see ADR-004. Use {@link ReplayTime} for temporal
 * comparisons.
 */
public final class Tick implements Comparable<Tick> {

    /** No tick could be determined. Distinct from tick zero. */
    public static final Tick UNKNOWN = new Tick(false, -1L);

    public static final Tick ZERO = new Tick(true, 0L);

    private final boolean known;
    private final long value;

    private Tick(boolean known, long value) {
        this.known = known;
        this.value = value;
    }

    public static Tick of(long value) {
        if (value < 0) {
            throw new IllegalArgumentException("tick must be >= 0, got " + value);
        }
        return value == 0L ? ZERO : new Tick(true, value);
    }

    public boolean isKnown() {
        return known;
    }

    /**
     * @throws IllegalStateException if this tick is {@link #UNKNOWN}
     */
    public long value() {
        if (!known) {
            throw new IllegalStateException("tick is UNKNOWN");
        }
        return value;
    }

    public OptionalLong asOptional() {
        return known ? OptionalLong.of(value) : OptionalLong.empty();
    }

    /** UNKNOWN sorts before every known tick. */
    @Override
    public int compareTo(Tick other) {
        Objects.requireNonNull(other, "other");
        if (known != other.known) {
            return known ? 1 : -1;
        }
        return known ? Long.compare(value, other.value) : 0;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Tick other)) return false;
        return known == other.known && value == other.value;
    }

    @Override
    public int hashCode() {
        return Objects.hash(known, value);
    }

    @Override
    public String toString() {
        return known ? Long.toString(value) : "UNKNOWN";
    }
}
