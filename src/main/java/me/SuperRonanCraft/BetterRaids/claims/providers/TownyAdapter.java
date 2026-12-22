package me.SuperRonanCraft.BetterRaids.claims.providers;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownBlock;
import com.palmergames.bukkit.towny.object.TownyWorld;
import me.SuperRonanCraft.BetterRaids.claims.ClaimAdapter;
import me.SuperRonanCraft.BetterRaids.claims.ClaimArea;
import me.SuperRonanCraft.BetterRaids.claims.ClaimKey;
import me.SuperRonanCraft.BetterRaids.claims.ClaimProvider;
import me.SuperRonanCraft.BetterRaids.claims.ClaimQuery;
import me.SuperRonanCraft.BetterRaids.claims.ClaimRelation;
import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class TownyAdapter implements ClaimAdapter {
    @Override public List<ClaimSnapshot> discover(ClaimQuery query) {
        TownyWorld world = TownyAPI.getInstance().getTownyWorld(query.world().getName());
        if (world == null) return Collections.emptyList();
        int size = TownySettings.getTownBlockSize();
        if (size <= 0) throw new IllegalStateException("Invalid Towny block size");
        Map<Town, List<ClaimArea>> grouped = new HashMap<>();
        List<TownBlock> blocks = new ArrayList<>(world.getTownBlocks());
        // Identify nearby towns, then capture their entire world-local footprint, including
        // distant/disconnected parts. One snapshot per town, not one per town block.
        for (TownBlock block : blocks) {
            Town town = block.getTownOrNull();
            if (town == null || grouped.containsKey(town)) continue;
            double x = (double) block.getX() * size, z = (double) block.getZ() * size;
            if (query.intersectsBounds(x, z, x + size, z + size)) grouped.put(town, new ArrayList<>());
        }
        for (TownBlock block : blocks) {
            List<ClaimArea> areas = grouped.get(block.getTownOrNull());
            if (areas != null) areas.add(area(block, size));
        }
        List<ClaimSnapshot> result = new ArrayList<>();
        for (Map.Entry<Town, List<ClaimArea>> entry : grouped.entrySet()) {
            Town town = entry.getKey();
            UUID townId = town.getUUID();
            if (townId == null || entry.getValue().isEmpty()) continue;
            Resident mayor = town.getMayor();
            UUID owner = mayor == null || mayor.isNPC() ? null : ProviderSupport.owner(mayor.getUUID());
            ClaimSnapshot.Kind kind = town.isRuined() ? ClaimSnapshot.Kind.INACTIVE
                    : owner == null ? ClaimSnapshot.Kind.NON_PLAYER : ClaimSnapshot.Kind.PLAYER_OWNED;
            ClaimRelation relation = ProviderSupport.relation(query, owner);
            if (relation != ClaimRelation.OWNER && town.hasResident(query.actor())) relation = ClaimRelation.MEMBER;
            result.add(new ClaimSnapshot(new ClaimKey(ClaimProvider.TOWNY, query.worldId(), townId.toString()),
                    town.getName(), kind, query.actor(), relation, ProviderSupport.owners(owner),
                    Collections.emptySet(), Collections.emptySet(), entry.getValue()));
        }
        return result;
    }

    private ClaimArea area(TownBlock block, int size) {
        double x = (double) block.getX() * size, z = (double) block.getZ() * size;
        return ClaimArea.rectangle(x, z, x + size, z + size);
    }
}
