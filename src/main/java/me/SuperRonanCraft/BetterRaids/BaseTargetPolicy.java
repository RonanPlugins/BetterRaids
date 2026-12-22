package me.SuperRonanCraft.BetterRaids;

import me.SuperRonanCraft.BetterRaids.claims.ClaimRelation;
import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;

/** Feature policy, not part of any native claim provider. Unknown relationships never qualify. */
final class BaseTargetPolicy {
    private BaseTargetPolicy() { }

    static boolean eligible(ClaimSnapshot claim, BaseSettings settings) {
        if (claim.kind() != ClaimSnapshot.Kind.PLAYER_OWNED || claim.relation() != ClaimRelation.OUTSIDER)
            return false;
        for (String id : claim.identifiers())
            if (settings.blacklisted(claim.key().provider().settingName(), id)) return false;
        return true;
    }
}
