package me.SuperRonanCraft.BetterRaids.claims;

import org.bukkit.World;
import java.util.Objects;
import java.util.UUID;

/** World-local, actor-relative query. Capture actor coordinates before calling on the provider's safe thread. */
public final class ClaimQuery {
    private final World world;
    private final UUID worldId, actor;
    private final String actorName;
    private final double x, z, radius;

    public ClaimQuery(World world, UUID actor, String actorName, double x, double z, double radius) {
        this.world = Objects.requireNonNull(world);
        this.worldId = world.getUID();
        this.actor = Objects.requireNonNull(actor);
        this.actorName = Objects.requireNonNull(actorName);
        if (actorName.isEmpty()) throw new IllegalArgumentException("Actor name is needed for legacy trust lookups");
        if (!Double.isFinite(x) || !Double.isFinite(z) || !Double.isFinite(radius) || radius < 0)
            throw new IllegalArgumentException("Invalid claim query bounds");
        this.x = x;
        this.z = z;
        this.radius = radius;
    }

    public World world() { return world; }
    public UUID worldId() { return worldId; }
    public UUID actor() { return actor; }
    public String actorName() { return actorName; }

    public boolean inWorld(Object value) {
        return world.equals(value) || worldId.equals(value) || world.getName().equals(value);
    }

    /** Cheap conservative prefilter. The service checks exact horizontal distance. */
    public boolean intersects(ClaimArea area) { return area.boxDistance(x, z) <= radius; }

    public boolean intersectsBounds(double minX, double minZ, double maxX, double maxZ) {
        return Math.hypot(Math.max(0, Math.max(minX - x, x - maxX)),
                Math.max(0, Math.max(minZ - z, z - maxZ))) <= radius;
    }

}
