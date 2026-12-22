package me.SuperRonanCraft.BetterRaids;

import org.bukkit.Location;

import java.util.ArrayList;
import java.util.UUID;

import static me.SuperRonanCraft.BetterRaids.ClaimApi.list;
import static me.SuperRonanCraft.BetterRaids.ClaimApi.unwrap;

/** Read-only claim-list adapters. None of these methods load terrain or query online owners. */
final class RectangularClaimProviders {
    private RectangularClaimProviders() { }

    static void griefPrevention(ClaimDiscovery d) throws ReflectiveOperationException {
        ClaimApi a = d.api;
        Object store = a.field(d.dependency, "dataStore");
        for (Object c : list(a.get(store, "getClaims"))) {
            if (a.yes(c, "isAdminClaim") || !d.otherOwner(a.get(c, "getOwnerID"))
                    || d.blacklisted(a.get(c, "getID"))) continue;
            Location lo = (Location) a.get(c, "getLesserBoundaryCorner");
            Location hi = (Location) a.get(c, "getGreaterBoundaryCorner");
            if (!d.inWorld(lo.getWorld())) continue;
            // GP's explicit grants can be UUIDs, names, public or permission groups.
            // Avoid targeting any claim whose group membership we cannot prove.
            ArrayList<String> builders = new ArrayList<>(), containers = new ArrayList<>(),
                    accessors = new ArrayList<>(), managers = new ArrayList<>();
            a.get(c, "getPermissions", new Class<?>[]{ArrayList.class, ArrayList.class, ArrayList.class, ArrayList.class},
                    builders, containers, accessors, managers);
            builders.addAll(containers); builders.addAll(accessors); builders.addAll(managers);
            boolean trusted = false;
            for (String grant : builders) {
                if (grant.equalsIgnoreCase(d.player.toString()) || grant.equalsIgnoreCase(d.name)
                        || grant.equalsIgnoreCase("public") || grant.startsWith("[")) {
                    trusted = true; break;
                }
            }
            if (!trusted) d.add(d.corners(lo, hi));
        }
    }

    static void griefDefender(ClaimDiscovery d) throws ReflectiveOperationException {
        ClaimApi a = d.api;
        Object core = a.staticCall("com.griefdefender.api.GriefDefender", "getCore");
        Object manager = a.get(core, "getClaimManager", UUID.class, d.world.getUID());
        if (manager == null) return;
        for (Object c : list(a.get(manager, "getWorldClaims"))) {
            // Subdivisions share a parent footprint. Never target admin/wilderness claims.
            if (a.yes(c, "isAdminClaim") || a.yes(c, "isWilderness") || a.yes(c, "isSubdivision")
                    || unwrap(a.get(c, "getParent")) != null || !d.otherOwner(a.get(c, "getOwnerUniqueId")) || a.yes(c, "isTrusted", UUID.class, d.player)
                    || !list(a.get(c, "getGroupTrusts")).isEmpty() || d.blacklisted(a.get(c, "getUniqueId"))) continue;
            Object lo = a.get(c, "getLesserBoundaryCorner"), hi = a.get(c, "getGreaterBoundaryCorner");
            d.add(d.blocks(a.integer(lo, "getX"), a.integer(lo, "getZ"),
                    a.integer(hi, "getX"), a.integer(hi, "getZ")));
        }
    }

    static void betterClaims(ClaimDiscovery d) throws ReflectiveOperationException {
        ClaimApi a = d.api;
        // BetterClaims guards mutable claim data with its shared task state lock,
        // including updates from Folia region threads. Copy geometry while holding it.
        Object lock = a.get(a.get(d.dependency, "getTasks"), "stateLock");
        synchronized (lock) {
            Object manager = a.get(d.dependency, "getClaimHandler");
            for (Object c : list(a.get(manager, "getClaimsMain"))) {
                if (!d.inWorld(a.get(c, "getWorld")) || a.yes(c, "isAdminClaim") || !d.otherOwner(a.get(c, "getOwnerID"))
                        || d.blacklisted(a.get(c, "getClaimName"), a.field(c, "claimId"))) continue;
                boolean trusted = false;
                for (Object member : list(a.get(c, "getMembers"))) {
                    if (d.player.equals(a.get(member, "getId"))) { trusted = true; break; }
                }
                if (!trusted) d.add(d.corners((Location) a.get(c, "getLesserBoundaryCorner"),
                        (Location) a.get(c, "getGreaterBoundaryCorner")));
            }
        }
    }

}
