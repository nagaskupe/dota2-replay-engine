package dev.dotaanal.core.replay.extraction;

import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.event.validation.EventSchemaValidator;

import java.util.Optional;

/**
 * Converts Source 2 cell/vector coordinates to Dota world-space coordinates.
 *
 * <p>Confirmed on F001: {@code x = (cellX - 128) * 128 + vecX} and the same for
 * Y matches combat-log {@code locationX/Y} within ~0.004 units (Phase 3 probe).
 */
public final class Source2Coordinates {

    private static final int CELL_CENTER = 128;
    private static final int CELL_SIZE = 128;
    private static final int MISSING_CELL = Integer.MIN_VALUE;

    private Source2Coordinates() {
    }

    public static Optional<Vec2> fromBody(int cellX, int cellY, float vecX, float vecY) {
        if (cellX == MISSING_CELL || cellY == MISSING_CELL
                || !Float.isFinite(vecX) || !Float.isFinite(vecY)) {
            return Optional.empty();
        }
        double x = (double) (cellX - CELL_CENTER) * CELL_SIZE + vecX;
        double y = (double) (cellY - CELL_CENTER) * CELL_SIZE + vecY;
        if (!Double.isFinite(x) || !Double.isFinite(y)
                || Math.abs(x) > EventSchemaValidator.MAX_ABS_COORDINATE
                || Math.abs(y) > EventSchemaValidator.MAX_ABS_COORDINATE) {
            return Optional.empty();
        }
        return Optional.of(new Vec2(x, y));
    }
}
