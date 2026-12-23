package me.SuperRonanCraft.BetterRaids.raid.combat;

import java.util.Objects;
import java.util.UUID;

/** Immutable event report; the raid runtime revalidates the session and serializes the actual loss. */
public final class CombatLoss {
    public enum Kind { DEATH, DISCONNECT }

    public final UUID raidId, playerId;
    public final long occurredAt;
    public final Kind kind;

    public CombatLoss(UUID raidId, UUID playerId, long occurredAt, Kind kind) {
        this.raidId = Objects.requireNonNull(raidId, "raidId");
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.occurredAt = occurredAt;
        this.kind = Objects.requireNonNull(kind, "kind");
    }
}
