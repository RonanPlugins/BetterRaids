package me.SuperRonanCraft.BetterRaids.raid.combat;

import me.SuperRonanCraft.BetterRaids.raid.objective.ObjectivePoint;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.Assert.*;

public class CombatPolicyTest {
    private static final long NOW = 1000L, DEADLINE = 2000L;
    private final UUID raid = UUID.randomUUID(), world = UUID.randomUUID();
    private final UUID a1 = UUID.randomUUID(), a2 = UUID.randomUUID();
    private final UUID d1 = UUID.randomUUID(), d2 = UUID.randomUUID();
    private final UUID outsider = UUID.randomUUID(), outsider2 = UUID.randomUUID();
    private final ObjectivePoint center = new ObjectivePoint(world, 10, 64, 20);

    private CombatSnapshot snapshot(boolean friendlyFire, boolean protect, Set<UUID> eliminated,
                                    int deathLimit, boolean disconnect) {
        return snapshot(set(a1, a2), set(d1, d2), eliminated, friendlyFire, protect, deathLimit, disconnect, DEADLINE);
    }

    private CombatSnapshot snapshot(Set<UUID> attackers, Set<UUID> defenders, Set<UUID> eliminated,
                                    boolean friendlyFire, boolean protect, int deathLimit, boolean disconnect, long deadline) {
        return new CombatSnapshot(raid, deadline, (w, x, y, z) -> center.contains(w, x, y, z, 5, 2),
                attackers, defenders, eliminated, friendlyFire, protect, deathLimit, disconnect);
    }

    private static Set<UUID> set(UUID... ids) { return new HashSet<>(Arrays.asList(ids)); }

    private boolean cancel(CombatSnapshot combat, UUID attacker, UUID victim) {
        return combat.shouldCancel(attacker, victim, world, 10, 64, 20, NOW);
    }

    private CombatLoss loss(CombatSnapshot combat, UUID player, CombatLoss.Kind kind) {
        return combat.loss(player, world, 10, 64, 20, NOW, kind);
    }

    @Test
    public void onlyFriendlyFireAndProtectedThirdPartiesAreDeniedByDefault() {
        CombatSnapshot combat = snapshot(false, true, set(), 0, false);
        assertTrue(cancel(combat, a1, a2));
        assertTrue(cancel(combat, d2, d1));
        assertFalse(cancel(combat, a1, d1));
        assertFalse(cancel(combat, d1, a1));
        assertTrue(cancel(combat, outsider, a1));
        assertTrue(cancel(combat, d1, outsider));
        assertFalse(cancel(combat, outsider, outsider2));
        assertFalse(cancel(combat, a1, a1));
        assertFalse(cancel(combat, null, a1));
        assertFalse(cancel(combat, a1, null));
    }

    @Test
    public void disablingRestrictionsNeverGrantsPermissionButReturnsNoDenial() {
        CombatSnapshot combat = snapshot(true, false, set(), 0, false);
        assertFalse(cancel(combat, a1, a2));
        assertFalse(cancel(combat, d1, d2));
        assertFalse(cancel(combat, outsider, a1));
        assertFalse(cancel(combat, a1, outsider));
        assertFalse(cancel(combat, a1, d1));
    }

    @Test
    public void combatIsBoundToVictimZoneAndActiveDeadline() {
        CombatSnapshot combat = snapshot(false, true, set(), 2, true);
        assertTrue(combat.shouldCancel(a1, a2, world, 13, 66, 24, DEADLINE - 1));
        assertFalse(combat.shouldCancel(a1, a2, world, 13.01, 64, 24, NOW));
        assertFalse(combat.shouldCancel(a1, a2, world, 10, 66.01, 20, NOW));
        assertFalse(combat.shouldCancel(a1, a2, UUID.randomUUID(), 10, 64, 20, NOW));
        assertFalse(combat.shouldCancel(a1, a2, world, 10, 64, 20, DEADLINE));
        assertFalse(combat.shouldCancel(a1, a2, world, 10, 64, 20, DEADLINE + 1));
    }

    @Test
    public void eliminatedMembersCannotInteractWithCurrentMembersEvenIfTheyLeaveRoster() {
        // d2 has left the raid after being eliminated. d1 remains enrolled but eliminated.
        CombatSnapshot combat = snapshot(set(a1, a2), set(d1), set(d1, d2), true, false, 2, false, DEADLINE);
        assertTrue(cancel(combat, d1, a1));
        assertTrue(cancel(combat, a1, d1));
        assertTrue(cancel(combat, d2, a2));
        assertTrue(cancel(combat, a2, d2));
        assertTrue(cancel(combat, d1, d2));
        assertFalse(cancel(combat, d2, outsider)); // Neither is currently enrolled.
        assertFalse(cancel(combat, outsider, d2));
        assertFalse(cancel(combat, d1, outsider)); // Ordinary third-party rules are still respected.
        assertFalse(cancel(combat, a1, a2));
        assertFalse(cancel(combat, d1, d1));
    }

    @Test
    public void oneOverlappingDenialWinsAndInactiveZonesHaveNoEffect() {
        CombatSnapshot permits = snapshot(set(a1), set(outsider2), set(), true, false, 0, false, DEADLINE);
        CombatSnapshot denies = snapshot(set(d1), set(a2), set(), true, true, 0, false, DEADLINE);
        assertFalse(cancel(permits, a1, d1));
        assertTrue(cancel(denies, a1, d1));
        assertTrue(CombatSnapshot.shouldCancelAny(Arrays.asList(permits, denies), a1, d1,
                world, 10, 64, 20, NOW));
        assertTrue(CombatSnapshot.shouldCancelAny(Arrays.asList(denies, permits), a1, d1,
                world, 10, 64, 20, NOW));
        assertFalse(CombatSnapshot.shouldCancelAny(Collections.emptyList(), a1, d1,
                world, 10, 64, 20, NOW));
        assertFalse(CombatSnapshot.shouldCancelAny(Arrays.asList(permits, denies), a1, d1,
                world, 10, 64, 20, DEADLINE));
    }

    @Test
    public void lossReportsRequirePositiveLimitEnrolledLiveRaidAndInZone() {
        CombatSnapshot combat = snapshot(false, true, set(d2), 2, true);
        CombatLoss death = loss(combat, a1, CombatLoss.Kind.DEATH);
        assertTrue(death != null);
        assertEquals(raid, death.raidId);
        assertEquals(a1, death.playerId);
        assertEquals(NOW, death.occurredAt);
        assertEquals(CombatLoss.Kind.DEATH, death.kind);
        CombatLoss disconnect = loss(combat, d1, CombatLoss.Kind.DISCONNECT);
        assertTrue(disconnect != null);
        assertEquals(CombatLoss.Kind.DISCONNECT, disconnect.kind);
        assertNull(loss(combat, d2, CombatLoss.Kind.DEATH));
        assertNull(loss(combat, outsider, CombatLoss.Kind.DEATH));
        assertNull(combat.loss(a1, world, 10, 70, 20, NOW, CombatLoss.Kind.DEATH));
        assertNull(combat.loss(a1, UUID.randomUUID(), 10, 64, 20, NOW, CombatLoss.Kind.DEATH));
        assertNull(combat.loss(a1, world, 10, 64, 20, DEADLINE, CombatLoss.Kind.DEATH));
        assertNull(loss(snapshot(false, true, set(), 0, true), a1, CombatLoss.Kind.DEATH));
        assertNull(loss(snapshot(false, true, set(), 0, true), a1, CombatLoss.Kind.DISCONNECT));
        assertNull(loss(snapshot(false, true, set(), 2, false), a1, CombatLoss.Kind.DISCONNECT));
    }

    @Test
    public void rosterAndEliminationChangesCannotMutatePublishedSnapshot() {
        Set<UUID> attackers = set(a1, a2), defenders = set(d1), eliminated = set(d1);
        CombatSnapshot combat = snapshot(attackers, defenders, eliminated, false, false, 2, true, DEADLINE);
        attackers.clear(); defenders.clear(); eliminated.clear();
        attackers.add(outsider); eliminated.add(a1);
        assertTrue(cancel(combat, a1, a2));
        assertFalse(cancel(combat, a1, outsider));
        assertTrue(cancel(combat, a1, d1));
        assertTrue(loss(combat, a1, CombatLoss.Kind.DEATH) != null);
        assertNull(loss(combat, d1, CombatLoss.Kind.DEATH));
        assertNull(loss(combat, outsider, CombatLoss.Kind.DEATH));
    }
}
