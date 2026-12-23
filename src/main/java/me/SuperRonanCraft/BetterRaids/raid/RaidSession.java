package me.SuperRonanCraft.BetterRaids.raid;

import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Mutable only within the serialized raid runtime. Claim snapshots contain no live provider records. */
final class RaidSession {
    enum Phase { PREPARING, ACTIVE }
    enum End { EXPIRED, SURRENDERED, DEFENDER_SURRENDERED, CANCELLED, INVALID_TARGET, RELOADED }

    final UUID id = UUID.randomUUID();
    final RaidActor leader;
    final RaidAnchor anchor;
    final ClaimSnapshot target;
    final RaidSettings settings;
    final long preparationEnds, ends;
    final Map<UUID, RaidActor> attackers = new LinkedHashMap<>();
    final Map<UUID, RaidActor> defenders = new LinkedHashMap<>();
    final Set<UUID> invitations = new LinkedHashSet<>();
    Phase phase = Phase.PREPARING;

    RaidSession(RaidActor leader, RaidAnchor anchor, ClaimSnapshot target, RaidSettings settings, long now) {
        this.leader = leader;
        this.anchor = anchor;
        this.target = target;
        this.settings = settings;
        preparationEnds = now + settings.preparation * 1000L;
        ends = preparationEnds + settings.duration * 1000L;
        attackers.put(leader.id, leader);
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
