package dev.dotaanal.core.replay;

import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;

import java.util.Locale;
import java.util.Objects;

/**
 * The only place where a {@link Tick} becomes a {@link ReplayTime} (ADR-004).
 *
 * <p>Calibration uses two independent sources:
 * <ol>
 *   <li>{@code millisPerTick} from Clarity's {@code Context};</li>
 *   <li>{@code playbackTicks / playbackTime} from the DEM header.</li>
 * </ol>
 * If they disagree by more than 1%, the clock stays usable but is flagged as
 * not header-validated. Reverse conversion is allowed only for a validated,
 * in-range clock; otherwise it returns {@link Tick#UNKNOWN}.
 *
 * <p>No Clarity types appear here: the adapter in {@code core/replay} feeds
 * this class plain numbers.
 */
public final class TickClock {

    private static final double HEADER_TOLERANCE = 0.01;

    private final double millisPerTick;
    private final double ticksPerSecond;
    private final Integer playbackTicks;
    private final Double playbackTimeSeconds;
    private final boolean calibrated;
    private final boolean headerValidated;
    private final String calibrationNote;
    private final ReplayTime preGameEnd;

    private TickClock(double millisPerTick, Integer playbackTicks, Double playbackTimeSeconds,
                      ReplayTime preGameEnd, String forcedNote) {
        this.millisPerTick = millisPerTick;
        this.playbackTicks = playbackTicks;
        this.playbackTimeSeconds = playbackTimeSeconds;
        this.preGameEnd = Objects.requireNonNull(preGameEnd, "preGameEnd");

        boolean usable = Double.isFinite(millisPerTick) && millisPerTick > 0.0;
        this.calibrated = usable;
        this.ticksPerSecond = usable ? 1000.0 / millisPerTick : Double.NaN;

        String note;
        boolean validated = false;
        if (forcedNote != null) {
            note = forcedNote;
        } else if (!usable) {
            note = "millisPerTick is not a positive finite number; replay time is UNKNOWN";
        } else if (hasHeaderCalibration()) {
            double headerTps = playbackTicks / playbackTimeSeconds;
            double relativeError = Math.abs(headerTps - ticksPerSecond) / headerTps;
            validated = relativeError <= HEADER_TOLERANCE;
            note = validated
                    ? String.format(Locale.ROOT, "header cross-check passed (relative error %.4f)", relativeError)
                    : String.format(Locale.ROOT,
                            "header cross-check FAILED (relative error %.4f > %.2f); confidence reduced",
                            relativeError, HEADER_TOLERANCE);
        } else {
            note = "header calibration unavailable (playback ticks/time missing)";
        }
        this.headerValidated = usable && validated;
        this.calibrationNote = note;
    }

    private boolean hasHeaderCalibration() {
        return playbackTicks != null && playbackTicks > 0
                && playbackTimeSeconds != null && Double.isFinite(playbackTimeSeconds)
                && playbackTimeSeconds > 0.0;
    }

    public static TickClock create(double millisPerTick) {
        return new TickClock(millisPerTick, null, null, ReplayTime.UNKNOWN, null);
    }

    public static TickClock create(double millisPerTick, Integer playbackTicks, Double playbackTimeSeconds) {
        return new TickClock(millisPerTick, playbackTicks, playbackTimeSeconds, ReplayTime.UNKNOWN, null);
    }

    public static TickClock uncalibrated(String reason) {
        return new TickClock(Double.NaN, null, null, ReplayTime.UNKNOWN, reason);
    }

    /**
     * Seeds the clock from the DEM header before the first replay callback.
     * The runtime {@code millisPerTick} from Clarity is applied later when available.
     */
    public static TickClock fromHeader(Integer playbackTicks, Double playbackTimeSeconds) {
        if (playbackTicks == null || playbackTicks <= 0 || playbackTimeSeconds == null
                || !Double.isFinite(playbackTimeSeconds) || playbackTimeSeconds <= 0.0) {
            return uncalibrated("header playback ticks/time unavailable; replay time is UNKNOWN");
        }
        double ticksPerSecond = playbackTicks / playbackTimeSeconds;
        return create(1000.0 / ticksPerSecond, playbackTicks, playbackTimeSeconds);
    }

    /** Marks ticks before the first meaningful event as pre-game (ADR-004 §4). */
    public TickClock withPreGameEnd(ReplayTime preGameEnd) {
        Objects.requireNonNull(preGameEnd, "preGameEnd");
        return new TickClock(millisPerTick, playbackTicks, playbackTimeSeconds, preGameEnd,
                calibrated ? null : calibrationNote);
    }

    public boolean isCalibrated() {
        return calibrated;
    }

    public boolean isHeaderValidated() {
        return headerValidated;
    }

    public String calibrationNote() {
        return calibrationNote;
    }

    public double ticksPerSecond() {
        return ticksPerSecond;
    }

    public double millisPerTick() {
        return millisPerTick;
    }

    /** Converts a replay tick into replay-relative seconds. */
    public ReplayTime toReplayTime(Tick tick) {
        if (!calibrated || tick == null || !tick.isKnown()) {
            return ReplayTime.UNKNOWN;
        }
        return ReplayTime.ofSeconds(tick.value() / ticksPerSecond);
    }

    /** Reverse conversion; deliberately stricter than {@link #toReplayTime(Tick)}. */
    public Tick toTick(ReplayTime time) {
        if (!calibrated || !headerValidated || playbackTicks == null || playbackTicks <= 0
                || time == null || !time.isKnown()) {
            return Tick.UNKNOWN;
        }
        double maxSeconds = playbackTicks / ticksPerSecond;
        if (time.seconds() < 0.0 || time.seconds() > maxSeconds) {
            return Tick.UNKNOWN;
        }
        long tick = Math.round(time.seconds() * ticksPerSecond);
        if (tick < 0 || tick > playbackTicks) {
            return Tick.UNKNOWN;
        }
        return Tick.of(tick);
    }

    public boolean isPreGame(Tick tick) {
        if (!preGameEnd.isKnown() || tick == null || !tick.isKnown()) {
            return false;
        }
        ReplayTime time = toReplayTime(tick);
        return time.isKnown() && time.compareTo(preGameEnd) < 0;
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "TickClock[calibrated=%s, headerValidated=%s, tps=%.4f, note=%s]",
                calibrated, headerValidated, ticksPerSecond, calibrationNote);
    }
}
