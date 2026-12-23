package me.SuperRonanCraft.BetterRaids.raid;

import java.util.UUID;

/** Primitive snapshot captured on the requester's owning thread. No native world/entity is retained. */
final class RaidAnchor {
    final UUID world;
    final double x, y, z;

    RaidAnchor(UUID world, double x, double y, double z) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
    }
}
