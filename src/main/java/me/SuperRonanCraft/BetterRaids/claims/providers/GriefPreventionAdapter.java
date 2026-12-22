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

public final class GriefPreventionAdapter implements ClaimAdapter {
    private final Plugin dependency;

    public GriefPreventionAdapter(Plugin dependency) { this.dependency = dependency; }

    @Override public List<ClaimSnapshot> discover(ClaimQuery query) throws ReflectiveOperationException {
        ClaimApi api = new ClaimApi(dependency);
        List<ClaimSnapshot> result = new ArrayList<>();
        for (Object claim : list(api.get(api.field(dependency, "dataStore"), "getClaims"))) {
            ClaimArea area = ProviderSupport.corners(query, (Location) api.get(claim, "getLesserBoundaryCorner"),
                    (Location) api.get(claim, "getGreaterBoundaryCorner"));
            if (area == null || !query.intersects(area)) continue;
            Object id = api.get(claim, "getID");
            if (id == null) continue; // An unpersisted claim has no reliable identity.
            UUID owner = ProviderSupport.owner(api.get(claim, "getOwnerID"));
            boolean playerOwned = !api.yes(claim, "isAdminClaim") && owner != null;
            ClaimRelation relation = playerOwned ? ProviderSupport.relation(query, owner) : ClaimRelation.UNKNOWN;
            if (relation == ClaimRelation.OUTSIDER) relation = trust(api, claim, query);
            result.add(new ClaimSnapshot(new ClaimKey(ClaimProvider.GRIEFPREVENTION, query.worldId(), id.toString()),
                    null, playerOwned ? ClaimSnapshot.Kind.PLAYER_OWNED : ClaimSnapshot.Kind.NON_PLAYER,
                    query.actor(), relation, ProviderSupport.owners(owner), Collections.emptySet(),
                    Collections.emptySet(), Collections.singletonList(area)));
        }
        return result;
    }

    private ClaimRelation trust(ClaimApi api, Object claim, ClaimQuery query) throws ReflectiveOperationException {
        ArrayList<String> builders = new ArrayList<>(), containers = new ArrayList<>(),
                accessors = new ArrayList<>(), managers = new ArrayList<>();
        api.get(claim, "getPermissions", new Class<?>[]{ArrayList.class, ArrayList.class, ArrayList.class, ArrayList.class},
                builders, containers, accessors, managers);
        builders.addAll(containers);
        builders.addAll(accessors);
        builders.addAll(managers);
        boolean unknown = false;
        for (String grant : builders) {
            if (grant.equalsIgnoreCase(query.actor().toString()) || grant.equalsIgnoreCase(query.actorName()))
                return ClaimRelation.MEMBER;
            // Public and group grants do not establish exact actor membership/permission.
            if (grant.equalsIgnoreCase("public") || grant.startsWith("[")) unknown = true;
        }
        return unknown ? ClaimRelation.UNKNOWN : ClaimRelation.OUTSIDER;
    }
}
