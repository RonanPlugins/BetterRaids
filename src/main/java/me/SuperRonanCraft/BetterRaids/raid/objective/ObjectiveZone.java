package me.SuperRonanCraft.BetterRaids.raid.objective;

import java.util.UUID;

/** An immutable spatial snapshot that may be tested from any entity's owning thread. */
@FunctionalInterface
public interface ObjectiveZone {
    boolean contains(UUID world, double x, double y, double z);
}
