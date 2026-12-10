package dev.dotaanal.core.replay;

import dev.dotaanal.model.time.MatchClock;
import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** ADR-004: tick is not game time, and calibration is evidence-based. */
class TickClockTest {

    // Fixture F001 (9095699806.dem), see docs/research/REPLAY_FIXTURES.md.
    private static final double MILLIS_PER_TICK = 33.333336;
    private static final int PLAYBACK_TICKS = 89828;
    private static final double PLAYBACK_TIME = 2994.2668;

    @Test
    void calibratesAgainstHeaderOnRealFixtureValues() {
        TickClock clock = TickClock.create(MILLIS_PER_TICK, PLAYBACK_TICKS, PLAYBACK_TIME);

        assertThat(clock.isCalibrated()).isTrue();
        assertThat(clock.isHeaderValidated()).isTrue();
        assertThat(clock.ticksPerSecond()).isCloseTo(30.0, org.assertj.core.data.Offset.offset(0.001));

        ReplayTime last = clock.toReplayTime(Tick.of(PLAYBACK_TICKS));
        assertThat(last.isKnown()).isTrue();
        assertThat(last.seconds()).isCloseTo(PLAYBACK_TIME, org.assertj.core.data.Offset.offset(PLAYBACK_TIME * 0.01));
    }

    @Test
    void reverseConversionIsRestrictedToValidatedInRangeClocks() {
        TickClock clock = TickClock.create(MILLIS_PER_TICK, PLAYBACK_TICKS, PLAYBACK_TIME);

        assertThat(clock.toTick(ReplayTime.ofSeconds(PLAYBACK_TIME)).value())
                .isCloseTo(PLAYBACK_TICKS, org.assertj.core.data.Offset.offset(2L));
        assertThat(clock.toTick(ReplayTime.ofSeconds(PLAYBACK_TIME + 60))).isEqualTo(Tick.UNKNOWN);
        assertThat(clock.toTick(ReplayTime.UNKNOWN)).isEqualTo(Tick.UNKNOWN);
    }

    @Test
    void nanIntervalYieldsUnknownReplayTimeAndNoReverseConversion() {
        TickClock clock = TickClock.uncalibrated("no Context in info-only mode");

        assertThat(clock.isCalibrated()).isFalse();
        assertThat(clock.calibrationNote()).contains("no Context");
        assertThat(clock.toReplayTime(Tick.of(100))).isEqualTo(ReplayTime.UNKNOWN);
        assertThat(clock.toTick(ReplayTime.ofSeconds(1))).isEqualTo(Tick.UNKNOWN);
    }

    @Test
    void headerMismatchReducesConfidenceButKeepsForwardConversion() {
        TickClock clock = TickClock.create(MILLIS_PER_TICK, 1000, 100.0);

        assertThat(clock.isCalibrated()).isTrue();
        assertThat(clock.isHeaderValidated()).isFalse();
        assertThat(clock.calibrationNote()).contains("FAILED");
        assertThat(clock.toReplayTime(Tick.of(30)).isKnown()).isTrue();
        assertThat(clock.toTick(ReplayTime.ofSeconds(1))).isEqualTo(Tick.UNKNOWN);
    }

    @Test
    void preGameTicksAreMarkedNotDropped() {
        TickClock clock = TickClock.create(MILLIS_PER_TICK, PLAYBACK_TICKS, PLAYBACK_TIME)
                .withPreGameEnd(ReplayTime.ofSeconds(21.77));

        assertThat(clock.isPreGame(Tick.of(600))).isTrue();   // 20.0 s
        assertThat(clock.isPreGame(Tick.of(900))).isFalse();  // 30.0 s
        assertThat(clock.isPreGame(Tick.UNKNOWN)).isFalse();
    }

    @Test
    void timeTypesKeepUnknownDistinctFromZero() {
        assertThat(Tick.UNKNOWN.isKnown()).isFalse();
        assertThat(Tick.ZERO.isKnown()).isTrue();
        assertThat(ReplayTime.UNKNOWN.isKnown()).isFalse();
        assertThat(ReplayTime.ofSeconds(0.0).isKnown()).isTrue();
        assertThat(MatchClock.UNKNOWN.isKnown()).isFalse();
        assertThat(MatchClock.UNKNOWN.format()).isEqualTo("UNKNOWN");
        assertThatThrownBy(Tick.UNKNOWN::value).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(ReplayTime.UNKNOWN::seconds).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ReplayTime.ofSeconds(Double.NaN)).isInstanceOf(IllegalArgumentException.class);
    }
}
