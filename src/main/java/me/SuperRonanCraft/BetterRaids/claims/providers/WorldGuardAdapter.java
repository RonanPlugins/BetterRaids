package me.SuperRonanCraft.BetterRaids.claims.providers;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector2;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.domains.DefaultDomain;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedPolygonalRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import me.SuperRonanCraft.BetterRaids.claims.ClaimAdapter;
import me.SuperRonanCraft.BetterRaids.claims.ClaimArea;
import me.SuperRonanCraft.BetterRaids.claims.ClaimKey;
import me.SuperRonanCraft.BetterRaids.claims.ClaimProvider;
import me.SuperRonanCraft.BetterRaids.claims.ClaimQuery;
import me.SuperRonanCraft.BetterRaids.claims.ClaimRelation;
import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class WorldGuardAdapter implements ClaimAdapter {
    @Override public List<ClaimSnapshot> discover(ClaimQuery query) {
        RegionManager manager = WorldGuard.getInstance().getPlatform().getRegionContainer()
                .get(BukkitAdapter.adapt(query.world()));
        if (manager == null) return Collections.emptyList();
        List<ClaimSnapshot> result = new ArrayList<>();
        for (ProtectedRegion region : manager.getRegions().values()) {
            if (region.getId().equalsIgnoreCase("__global__")) continue;
            ClaimArea area = footprint(region);
            if (area == null || !query.intersects(area)) continue;

            DefaultDomain owners = region.getOwners();
            boolean playerOwned = !owners.getUniqueIds().isEmpty() || !owners.getPlayers().isEmpty();
            Set<UUID> ownerIds = new HashSet<>();
            Set<String> ownerNames = new HashSet<>(), aliases = new HashSet<>();
            boolean owner = false, member = false, unknown = false;
            for (ProtectedRegion r = region; r != null; r = r.getParent()) {
                ownerIds.addAll(r.getOwners().getUniqueIds());
                ownerNames.addAll(r.getOwners().getPlayers());
                aliases.add(r.getId());
                owner |= matches(r.getOwners(), query);
                member |= matches(r.getMembers(), query);
                unknown |= !r.getOwners().getGroups().isEmpty() || !r.getMembers().getGroups().isEmpty();
            }
            ClaimRelation relation = owner ? ClaimRelation.OWNER : member ? ClaimRelation.MEMBER
                    : unknown ? ClaimRelation.UNKNOWN : ClaimRelation.OUTSIDER;
            result.add(new ClaimSnapshot(new ClaimKey(ClaimProvider.WORLDGUARD, query.worldId(), region.getId()),
                    region.getId(), playerOwned ? ClaimSnapshot.Kind.PLAYER_OWNED : ClaimSnapshot.Kind.NON_PLAYER,
                    query.actor(), relation, ownerIds, ownerNames, aliases, Collections.singletonList(area)));
        }
        return result;
    }

    private boolean matches(DefaultDomain domain, ClaimQuery query) {
        return domain.contains(query.actor()) || domain.contains(query.actorName());
    }

    private ClaimArea footprint(ProtectedRegion region) {
        if (region instanceof ProtectedCuboidRegion) {
            BlockVector3 min = region.getMinimumPoint(), max = region.getMaximumPoint();
            return ClaimArea.blocks(min.getBlockX(), min.getBlockZ(), max.getBlockX(), max.getBlockZ());
        }
        if (region instanceof ProtectedPolygonalRegion) {
            List<BlockVector2> points = region.getPoints();
            if (points.size() < 3) return null;
            double[] px = new double[points.size()], pz = new double[points.size()];
            for (int i = 0; i < points.size(); i++) {
                // Polygon vertices are represented at block centers; Base keeps its safety margin.
                px[i] = points.get(i).getBlockX() + 0.5;
                pz[i] = points.get(i).getBlockZ() + 0.5;
            }
            return new ClaimArea(px, pz);
        }
        return null;
    }
}
