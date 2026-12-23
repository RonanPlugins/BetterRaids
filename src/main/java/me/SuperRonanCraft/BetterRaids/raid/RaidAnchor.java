package me.SuperRonanCraft.BetterRaids.raid;

import java.util.UUID;

/** Primitive snapshot captured on the requester's owning thread. No native world/entity is retained. */
final class RaidAnchor {
    final UUID world;
    final double x, z;

    RaidAnchor(UUID world, double x, double z) {
        this.world = world;
        this.x = x;
        this.z = z;
    }
}
