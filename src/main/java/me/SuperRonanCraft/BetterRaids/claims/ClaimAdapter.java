package me.SuperRonanCraft.BetterRaids.claims;

import java.util.List;

/**
 * Read-only bridge for one native claim API. Only called on a scheduler safe for that API.
 * Return finite world-local footprints and actor relationships, without feature-specific filters.
 * Return no partial results after an API failure. Never load terrain or retain native claim objects.
 */
public interface ClaimAdapter {
    List<ClaimSnapshot> discover(ClaimQuery query) throws ReflectiveOperationException;
}
