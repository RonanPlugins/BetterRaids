package me.SuperRonanCraft.BetterRaids.raid;

import me.SuperRonanCraft.BetterRaids.claims.ClaimRelation;
import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;
import java.util.List;

/** Target policy is shared across providers. Horizontal footprints are never native permission checks. */
final class RaidTargetPolicy {
    private RaidTargetPolicy() { }

    static boolean eligible(ClaimSnapshot claim, RaidSettings settings) {
        return claim.kind() == ClaimSnapshot.Kind.PLAYER_OWNED
                && claim.relation() == ClaimRelation.OUTSIDER
                && (!claim.ownerIds().isEmpty() || !claim.ownerNames().isEmpty())
                && !settings.blacklisted(claim);
    }

    static boolean outside(List<ClaimSnapshot> claims, RaidAnchor anchor) {
        for (ClaimSnapshot claim : claims)
            if (claim.distance(anchor.x, anchor.z) == 0) return false;
        return true;
    }

    static ClaimSnapshot nearest(List<ClaimSnapshot> claims, RaidAnchor anchor, RaidSettings settings) {
        if (!outside(claims, anchor)) return null;
        ClaimSnapshot nearest = null;
        double best = Double.POSITIVE_INFINITY;
        boolean tied = false;
        for (ClaimSnapshot claim : claims) {
            if (!eligible(claim, settings)) continue;
            double distance = claim.distance(anchor.x, anchor.z);
            if (distance > settings.startDistance) continue;
            if (distance < best - 0.000001) {
                nearest = claim;
                best = distance;
                tied = false;
            } else if (Math.abs(distance - best) <= 0.000001) tied = true;
        }
        return tied ? null : nearest;
    }

    static boolean sameOwners(ClaimSnapshot previous, ClaimSnapshot current) {
        return previous.key().equals(current.key()) && current.kind() == ClaimSnapshot.Kind.PLAYER_OWNED
                && previous.ownerIds().equals(current.ownerIds()) && previous.ownerNames().equals(current.ownerNames());
    }

    static boolean defending(ClaimSnapshot claim) {
        return claim.relation() == ClaimRelation.OWNER || claim.relation() == ClaimRelation.MEMBER;
    }
}
