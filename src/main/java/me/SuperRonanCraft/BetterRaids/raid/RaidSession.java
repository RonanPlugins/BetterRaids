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
        DEFENDED(Side.DEFENDERS), EXPIRED(Side.NONE),
        SURRENDERED(Side.DEFENDERS), DEFENDER_SURRENDERED(Side.ATTACKERS),
        CANCELLED(Side.NONE), INVALID_TARGET(Side.NONE), RELOADED(Side.NONE);

        final Side winner;
        End(Side winner) { this.winner = winner; }
    }

    final UUID id = UUID.randomUUID();
    final RaidActor leader;
    final RaidAnchor anchor;
    final ClaimSnapshot target;
    final RaidSettings settings;
    final RaidObjective objective;
    final long preparationEnds, ends;
    final Map<UUID, RaidActor> attackers = new LinkedHashMap<>();
    final Map<UUID, RaidActor> defenders = new LinkedHashMap<>();
    final Set<UUID> invitations = new LinkedHashSet<>();
    Phase phase = Phase.PREPARING;
    long rosterRevision;
    RaidObservation observation;

    RaidSession(RaidActor leader, RaidAnchor anchor, ClaimSnapshot target, RaidSettings settings, long now) {
        this.leader = leader;
        this.anchor = anchor;
        this.target = target;
        this.settings = settings;
        objective = settings.objective(anchor);
        preparationEnds = now + settings.preparation * 1000L;
        ends = preparationEnds + settings.duration * 1000L;
        attackers.put(leader.id, leader);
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

    Set<UUID> participants() {
        Set<UUID> ids = new LinkedHashSet<>(attackers.keySet());
        ids.addAll(defenders.keySet());
        return ids;
    }
}
