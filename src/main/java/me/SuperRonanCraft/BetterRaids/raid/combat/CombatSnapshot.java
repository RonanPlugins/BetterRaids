package me.SuperRonanCraft.BetterRaids.raid.combat;

import me.SuperRonanCraft.BetterRaids.raid.objective.ObjectiveZone;

import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Immutable, Bukkit-free combat view of one enabled active raid. Safe to read from entity threads. */
public final class CombatSnapshot {
    public final UUID raidId;
    public final long deadline;
    private final ObjectiveZone zone;
    private final Set<UUID> attackers, defenders, eliminated;
    private final boolean friendlyFire, protectNonParticipants, countDisconnect;
    private final int deathLimit;

    public CombatSnapshot(UUID raidId, long deadline, ObjectiveZone zone,
                          Set<UUID> attackers, Set<UUID> defenders, Set<UUID> eliminated,
                          boolean friendlyFire, boolean protectNonParticipants, int deathLimit, boolean countDisconnect) {
        this.raidId = Objects.requireNonNull(raidId, "raidId");
        this.deadline = deadline;
        // ObjectiveZone's contract guarantees the runtime supplies an immutable spatial view.
        this.zone = Objects.requireNonNull(zone, "zone");
        this.attackers = copy(attackers);
        this.defenders = copy(defenders);
        this.eliminated = copy(eliminated);
        this.friendlyFire = friendlyFire;
        this.protectNonParticipants = protectNonParticipants;
        this.countDisconnect = countDisconnect;
        if (deathLimit < 0) throw new IllegalArgumentException("deathLimit must be non-negative");
        this.deathLimit = deathLimit;
    }

    /** A denial only; a false result must never be interpreted as permission to uncancel damage. */
    public boolean shouldCancel(UUID attacker, UUID victim, UUID world, double x, double y, double z, long now) {
        if (attacker == null || victim == null || attacker.equals(victim) || now >= deadline) return false;
        boolean attackingEnrolled = enrolled(attacker), victimEnrolled = enrolled(victim);
        if (!attackingEnrolled && !victimEnrolled) return false;
        if (!zone.contains(world, x, y, z)) return false;
        // Elimination survives leaving the roster; an eliminated former member cannot
        // attack or be attacked by a current member in this zone.
        if ((attackingEnrolled && eliminated.contains(victim))
                || (victimEnrolled && eliminated.contains(attacker))) return true;
        if (attackingEnrolled != victimEnrolled) return protectNonParticipants;
        return !friendlyFire && ((attackers.contains(attacker) && attackers.contains(victim))
                || (defenders.contains(attacker) && defenders.contains(victim)));
    }

    /** Overlapping active zones cannot turn another raid's denial into permission. */
    public static boolean shouldCancelAny(Iterable<CombatSnapshot> snapshots, UUID attacker, UUID victim,
                                          UUID world, double x, double y, double z, long now) {
        for (CombatSnapshot snapshot : snapshots)
            if (snapshot.shouldCancel(attacker, victim, world, x, y, z, now)) return true;
        return false;
    }

    /** Produce a loss report if an eligible enrolled player died/quit within this objective zone. */
    public CombatLoss loss(UUID player, UUID world, double x, double y, double z, long now, CombatLoss.Kind kind) {
        if (kind == null || (kind == CombatLoss.Kind.DISCONNECT && !countDisconnect) || now >= deadline
                || deathLimit == 0 || player == null || !enrolled(player) || eliminated.contains(player)
                || !zone.contains(world, x, y, z)) return null;
        return new CombatLoss(raidId, player, now, kind);
    }

    private boolean enrolled(UUID player) {
        return attackers.contains(player) || defenders.contains(player);
    }

    private static Set<UUID> copy(Set<UUID> source) {
        return Collections.unmodifiableSet(new HashSet<>(Objects.requireNonNull(source, "roster")));
    }
}
