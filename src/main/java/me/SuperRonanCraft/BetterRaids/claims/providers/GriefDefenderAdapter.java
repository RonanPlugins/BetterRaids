package me.SuperRonanCraft.BetterRaids.claims.providers;

import me.SuperRonanCraft.BetterRaids.claims.ClaimAdapter;
import me.SuperRonanCraft.BetterRaids.claims.ClaimArea;
import me.SuperRonanCraft.BetterRaids.claims.ClaimKey;
import me.SuperRonanCraft.BetterRaids.claims.ClaimProvider;
import me.SuperRonanCraft.BetterRaids.claims.ClaimQuery;
import me.SuperRonanCraft.BetterRaids.claims.ClaimRelation;
import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static me.SuperRonanCraft.BetterRaids.claims.providers.ClaimApi.list;
import static me.SuperRonanCraft.BetterRaids.claims.providers.ClaimApi.unwrap;

public final class GriefDefenderAdapter implements ClaimAdapter {
    private final Plugin dependency;

    public GriefDefenderAdapter(Plugin dependency) { this.dependency = dependency; }

    @Override public List<ClaimSnapshot> discover(ClaimQuery query) throws ReflectiveOperationException {
        ClaimApi api = new ClaimApi(dependency);
        Object core = api.staticCall("com.griefdefender.api.GriefDefender", "getCore");
        Object manager = api.get(core, "getClaimManager", UUID.class, query.worldId());
        if (manager == null) return Collections.emptyList();
        List<ClaimSnapshot> result = new ArrayList<>();
        for (Object claim : list(api.get(manager, "getWorldClaims"))) {
            if (api.yes(claim, "isWilderness") || api.yes(claim, "isSubdivision")
                    || unwrap(api.get(claim, "getParent")) != null) continue;
            Object lo = api.get(claim, "getLesserBoundaryCorner"), hi = api.get(claim, "getGreaterBoundaryCorner");
            ClaimArea area = ClaimArea.blocks(api.integer(lo, "getX"), api.integer(lo, "getZ"),
                    api.integer(hi, "getX"), api.integer(hi, "getZ"));
            if (!query.intersects(area)) continue;
            Object id = api.get(claim, "getUniqueId");
            if (id == null) continue;
            UUID owner = ProviderSupport.owner(api.get(claim, "getOwnerUniqueId"));
            boolean playerOwned = !api.yes(claim, "isAdminClaim") && owner != null;
            ClaimRelation relation = playerOwned ? ProviderSupport.relation(query, owner) : ClaimRelation.UNKNOWN;
            if (relation == ClaimRelation.OUTSIDER) {
                if (api.yes(claim, "isTrusted", UUID.class, query.actor())) relation = ClaimRelation.MEMBER;
                else if (!list(api.get(claim, "getGroupTrusts")).isEmpty()) relation = ClaimRelation.UNKNOWN;
            }
            result.add(new ClaimSnapshot(new ClaimKey(ClaimProvider.GRIEFDEFENDER, query.worldId(), id.toString()),
                    null, playerOwned ? ClaimSnapshot.Kind.PLAYER_OWNED : ClaimSnapshot.Kind.NON_PLAYER,
                    query.actor(), relation, ProviderSupport.owners(owner), Collections.emptySet(),
                    Collections.emptySet(), Collections.singletonList(area)));
        }
        return result;
    }
}
