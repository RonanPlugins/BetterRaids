package me.SuperRonanCraft.BetterRaids.raid.objective;

import java.util.Objects;
import java.util.UUID;

/** Immutable world/position snapshot. Never retains a native world, block or entity. */
public final class ObjectivePoint {
    public final UUID world;
    public final double x, y, z;

    public ObjectivePoint(UUID world, double x, double y, double z) {
        this.world = Objects.requireNonNull(world, "world");
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z))
            throw new IllegalArgumentException("Non-finite objective coordinates");
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /**
     * Tests membership in a horizontal circle with a separate vertical limit.
     * Both boundaries are inclusive; invalid coordinates never count.
     */
    public boolean contains(UUID sampleWorld, double sampleX, double sampleY, double sampleZ,
                            int radius, int verticalTolerance) {
        return world.equals(sampleWorld)
                && Double.isFinite(sampleX) && Double.isFinite(sampleY) && Double.isFinite(sampleZ)
                && Math.abs(sampleY - y) <= verticalTolerance
                && Math.hypot(sampleX - x, sampleZ - z) <= radius;
    }
}
