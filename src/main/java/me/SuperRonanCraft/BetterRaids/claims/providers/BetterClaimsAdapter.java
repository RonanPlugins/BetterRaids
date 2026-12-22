package me.SuperRonanCraft.BetterRaids.claims.providers;

import me.SuperRonanCraft.BetterRaids.claims.ClaimAdapter;
import me.SuperRonanCraft.BetterRaids.claims.ClaimArea;
import me.SuperRonanCraft.BetterRaids.claims.ClaimKey;
import me.SuperRonanCraft.BetterRaids.claims.ClaimProvider;
import me.SuperRonanCraft.BetterRaids.claims.ClaimQuery;
import me.SuperRonanCraft.BetterRaids.claims.ClaimRelation;
import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;
import org.bukkit.Location;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static me.SuperRonanCraft.BetterRaids.claims.providers.ClaimApi.list;

public final class BetterClaimsAdapter implements ClaimAdapter {
    private final Plugin dependency;

    public BetterClaimsAdapter(Plugin dependency) { this.dependency = dependency; }

    @Override public List<ClaimSnapshot> discover(ClaimQuery query) throws ReflectiveOperationException {
        ClaimApi api = new ClaimApi(dependency);
        List<ClaimSnapshot> result = new ArrayList<>();
        // Copy claim geometry and relationship under BetterClaims' shared Folia state lock.
        Object lock = api.get(api.get(dependency, "getTasks"), "stateLock");
        synchronized (lock) {
            Object manager = api.get(dependency, "getClaimHandler");
            for (Object claim : list(api.get(manager, "getClaimsMain"))) {
                if (!query.inWorld(api.get(claim, "getWorld"))) continue;
                ClaimArea area = ProviderSupport.corners(query, (Location) api.get(claim, "getLesserBoundaryCorner"),
                        (Location) api.get(claim, "getGreaterBoundaryCorner"));
                if (area == null || !query.intersects(area)) continue;
                Object id = api.field(claim, "claimId");
                if (id == null) continue;
                UUID owner = ProviderSupport.owner(api.get(claim, "getOwnerID"));
                boolean playerOwned = !api.yes(claim, "isAdminClaim") && owner != null;
                ClaimRelation relation = playerOwned ? ProviderSupport.relation(query, owner) : ClaimRelation.UNKNOWN;
                if (relation == ClaimRelation.OUTSIDER) {
                    for (Object member : list(api.get(claim, "getMembers"))) {
                        if (query.actor().equals(api.get(member, "getId"))) {
                            relation = ClaimRelation.MEMBER;
                            break;
                        }
                    }
                }
                result.add(new ClaimSnapshot(new ClaimKey(ClaimProvider.BETTERCLAIMS, query.worldId(), id.toString()),
                        (String) api.get(claim, "getClaimName"),
                        playerOwned ? ClaimSnapshot.Kind.PLAYER_OWNED : ClaimSnapshot.Kind.NON_PLAYER,
                        query.actor(), relation, ProviderSupport.owners(owner), Collections.emptySet(),
                        Collections.emptySet(), Collections.singletonList(area)));
            }
        }
        return result;
    }
}
