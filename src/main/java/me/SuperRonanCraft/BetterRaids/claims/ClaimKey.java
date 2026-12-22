package me.SuperRonanCraft.BetterRaids.claims;

import java.util.Objects;
import java.util.UUID;

/** Provider-local claim identifier qualified by world. Names/IDs may be reused by upstream plugins. */
public final class ClaimKey {
    private final ClaimProvider provider;
    private final UUID worldId;
    private final String id;

    public ClaimKey(ClaimProvider provider, UUID worldId, String id) {
        this.provider = Objects.requireNonNull(provider);
        this.worldId = Objects.requireNonNull(worldId);
        this.id = Objects.requireNonNull(id);
        if (id.isEmpty()) throw new IllegalArgumentException("Empty claim identifier");
    }

    public ClaimProvider provider() { return provider; }
    public UUID worldId() { return worldId; }
    public String id() { return id; }

    @Override public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof ClaimKey)) return false;
        ClaimKey key = (ClaimKey) other;
        return provider == key.provider && worldId.equals(key.worldId) && id.equals(key.id);
    }

    @Override public int hashCode() { return Objects.hash(provider, worldId, id); }

    @Override public String toString() { return provider.settingName() + ":" + worldId + ":" + id; }
}
