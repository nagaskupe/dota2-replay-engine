package dev.dotaanal.model.spatial;

/** A finite 2D world-space position on the Dota map. */
public record Vec2(double x, double y) {

    public static final Vec2 ORIGIN = new Vec2(0.0, 0.0);

    public Vec2 {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("position coordinates must be finite");
        }
    }

    public double distanceTo(Vec2 other) {
        return Math.hypot(x - other.x(), y - other.y());
    }
}
