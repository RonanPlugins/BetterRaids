package me.SuperRonanCraft.BetterRaids.claims.providers;

import me.SuperRonanCraft.BetterRaids.claims.ClaimArea;
import me.SuperRonanCraft.BetterRaids.claims.ClaimQuery;
import me.SuperRonanCraft.BetterRaids.claims.ClaimRelation;
import org.bukkit.Location;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;

final class ProviderSupport {
    private static final UUID ZERO_UUID = new UUID(0, 0);

    private ProviderSupport() { }

    static UUID owner(Object value) {
        return value instanceof UUID && !ZERO_UUID.equals(value) ? (UUID) value : null;
    }

    static Set<UUID> owners(UUID owner) {
        return owner == null ? Collections.emptySet() : Collections.singleton(owner);
    }

    static ClaimRelation relation(ClaimQuery query, UUID owner) {
        return owner == null ? ClaimRelation.UNKNOWN
                : owner.equals(query.actor()) ? ClaimRelation.OWNER : ClaimRelation.OUTSIDER;
    }

    static ClaimArea corners(ClaimQuery query, Location lo, Location hi) {
        if (lo == null || hi == null || !query.inWorld(lo.getWorld()) || !query.inWorld(hi.getWorld())) return null;
        return ClaimArea.blocks(lo.getBlockX(), lo.getBlockZ(), hi.getBlockX(), hi.getBlockZ());
    }
}
