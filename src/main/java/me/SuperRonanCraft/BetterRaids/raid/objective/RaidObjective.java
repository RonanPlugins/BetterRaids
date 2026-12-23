package me.SuperRonanCraft.BetterRaids.raid.objective;

import java.util.UUID;

/**
 * A per-raid objective state machine. The serialized raid runtime owns all writes.
 * Implementations are independent of Bukkit and protection providers.
 */
public interface RaidObjective {
    enum Status { WAITING, INCOMPLETE, CAPTURING, CONTESTED, DEFENDED, CAPTURED }
    enum Outcome { IN_PROGRESS, ATTACKERS_WIN, DEFENDERS_WIN }

    String mode();
    ObjectivePoint point();
    int radius();
    int verticalTolerance();

    /**
     * Snapshot the objective geometry on the serialized runtime. Never capture mutable
     * objective state in the returned zone: entity threads can outlive the current round.
     */
    default ObjectiveZone zone() {
        final ObjectivePoint point = point();
        final int radius = radius(), verticalTolerance = verticalTolerance();
        return (world, x, y, z) -> point.contains(world, x, y, z, radius, verticalTolerance);
    }

    /** Spatial test for a player's immutable position sample. */
    default boolean contains(UUID world, double x, double y, double z) {
        return zone().contains(world, x, y, z);
    }

    /**
     * Apply at most one second of fresh, verified presence. The runtime must call this
     * at most once per observation interval, never replay an observation or catch up
     * missed intervals, and mark partial/unavailable observations incomplete.
     */
    void advance(int attackers, int defenders, boolean complete);

    int progressSeconds();
    int requiredSeconds();
    Status status();
    Outcome outcome();
    default boolean isComplete() { return outcome() != Outcome.IN_PROGRESS; }
}
