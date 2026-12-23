package me.SuperRonanCraft.BetterRaids.raid.history;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Durable audit data only; no live player, world, claim provider or session objects. */
public final class RaidResult {
    public final UUID raidId, leader;
    public final Set<UUID> participants;
    public final String claimName, provider, mode, phase, reason, winner;
    public final long startedAt, endedAt;

    public RaidResult(UUID raidId, UUID leader, Set<UUID> participants, String claimName, String provider,
                      String mode, String phase, String reason, String winner, long startedAt, long endedAt) {
        this.raidId = Objects.requireNonNull(raidId, "raidId");
        this.leader = Objects.requireNonNull(leader, "leader");
        Set<UUID> roster = new LinkedHashSet<>(Objects.requireNonNull(participants, "participants"));
        if (roster.contains(null) || !roster.contains(leader))
            throw new IllegalArgumentException("Raid participants must contain the leader and no null IDs");
        this.participants = Collections.unmodifiableSet(roster);
        this.claimName = nonempty(claimName, "claimName");
        this.provider = nonempty(provider, "provider");
        this.mode = nonempty(mode, "mode");
        this.phase = nonempty(phase, "phase");
        this.reason = nonempty(reason, "reason");
        this.winner = nonempty(winner, "winner");
        if (startedAt < 0 || endedAt < startedAt)
            throw new IllegalArgumentException("Invalid raid start/end timestamps");
        this.startedAt = startedAt;
        this.endedAt = endedAt;
    }

    private static String nonempty(String value, String field) {
        if (Objects.requireNonNull(value, field).trim().isEmpty())
            throw new IllegalArgumentException(field + " must not be blank");
        return value;
    }
}
