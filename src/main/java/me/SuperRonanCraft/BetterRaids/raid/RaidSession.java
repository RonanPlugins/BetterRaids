package me.SuperRonanCraft.BetterRaids.raid;

import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;
import me.SuperRonanCraft.BetterRaids.raid.objective.RaidObjective;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Mutable only within the serialized raid runtime. Claim snapshots contain no live provider records. */
final class RaidSession {
    enum Phase { PREPARING, ACTIVE }
    enum Side { ATTACKERS, DEFENDERS, NONE }
    enum End {
        OBJECTIVE_ATTACKERS_WON(Side.ATTACKERS), OBJECTIVE_DEFENDERS_WON(Side.DEFENDERS),
        DEFENDED(Side.DEFENDERS), ATTACKERS_ELIMINATED(Side.DEFENDERS), EXPIRED(Side.NONE),
        SURRENDERED(Side.DEFENDERS), DEFENDER_SURRENDERED(Side.ATTACKERS),
        CANCELLED(Side.NONE), INVALID_TARGET(Side.NONE), RELOADED(Side.NONE), SHUTDOWN(Side.NONE);

        final Side winner;
        End(Side winner) { this.winner = winner; }
    }

    final UUID id = UUID.randomUUID();
    final RaidActor leader;
    final RaidAnchor anchor;
    final ClaimSnapshot target;
    final RaidSettings settings;
    final RaidObjective objective;
    final long startedAt, preparationEnds, ends;
    final Map<UUID, RaidActor> attackers = new LinkedHashMap<>();
    final Map<UUID, RaidActor> defenders = new LinkedHashMap<>();
    final Set<UUID> invitations = new LinkedHashSet<>();
    // Retain past enrollment and losses for this session, even when a defender leaves/rejoins.
    final Map<UUID, RaidActor> knownParticipants = new LinkedHashMap<>();
    final Map<UUID, Integer> losses = new LinkedHashMap<>();
    final Set<UUID> contributors = new LinkedHashSet<>();
    Phase phase = Phase.PREPARING;
    long rosterRevision;
    RaidObservation observation;

    RaidSession(RaidActor leader, RaidAnchor anchor, ClaimSnapshot target, RaidSettings settings, long now) {
        this.leader = leader;
        this.anchor = anchor;
        this.target = target;
        this.settings = settings;
        objective = settings.objective(anchor);
        startedAt = now;
        preparationEnds = now + settings.preparation * 1000L;
        ends = preparationEnds + settings.duration * 1000L;
        attackers.put(leader.id, leader);
        knownParticipants.put(leader.id, leader);
    }

    End timeout() { return phase == Phase.ACTIVE ? End.DEFENDED : End.EXPIRED; }

    void rosterChanged() {
        rosterRevision++;
        observation = null;
        if (phase == Phase.ACTIVE) objective.advance(0, 0, false);
    }

    long remaining(long now) {
        long deadline = phase == Phase.PREPARING ? preparationEnds : ends;
        return Math.max(0, (deadline - now + 999) / 1000);
    }

    boolean rewardCandidate(UUID actor) {
        return (attackers.containsKey(actor) || defenders.containsKey(actor)) && !eliminated(actor) && contributors.contains(actor);
    }

    int losses(UUID actor) { return losses.getOrDefault(actor, 0); }

    boolean eliminated(UUID actor) {
        return settings.combatEnabled && settings.deathLimit > 0 && losses(actor) >= settings.deathLimit;
    }

    Set<UUID> eliminated() {
        Set<UUID> eliminated = new LinkedHashSet<>();
        for (UUID actor : losses.keySet()) if (eliminated(actor)) eliminated.add(actor);
        return eliminated;
    }

    boolean allAttackersEliminated() {
        if (attackers.isEmpty()) return false;
        for (UUID attacker : attackers.keySet()) if (!eliminated(attacker)) return false;
        return true;
    }

    Set<UUID> scoringParticipants() {
        Set<UUID> active = participants();
        active.removeAll(eliminated());
        return active;
    }

    Set<UUID> participants() {
        Set<UUID> ids = new LinkedHashSet<>(attackers.keySet());
        ids.addAll(defenders.keySet());
        return ids;
    }
}
