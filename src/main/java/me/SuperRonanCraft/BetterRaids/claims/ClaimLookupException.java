package me.SuperRonanCraft.BetterRaids.claims;

/** Distinguishes unavailable/failed discovery from a successful query with no claims. */
public final class ClaimLookupException extends Exception {
    ClaimLookupException(String message, Throwable cause) { super(message, cause); }
}
