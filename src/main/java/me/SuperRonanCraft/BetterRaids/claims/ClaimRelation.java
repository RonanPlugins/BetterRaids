package me.SuperRonanCraft.BetterRaids.claims;

/**
 * Relationship of the query's actor to a claim, not a protection authorization.
 * UNKNOWN includes unresolved group/public grants; it must not be treated as OUTSIDER.
 */
public enum ClaimRelation {
    OWNER, MEMBER, OUTSIDER, UNKNOWN
}
