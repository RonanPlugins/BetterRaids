package me.SuperRonanCraft.BetterRaids.claims;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Immutable, actor-relative, discovery-time copy. Never stores a provider object or Bukkit World/Player. */
public final class ClaimSnapshot {
    public enum Kind { PLAYER_OWNED, NON_PLAYER, INACTIVE }

    private final ClaimKey key;
    private final String name;
    private final Kind kind;
    private final UUID actor;
    private final ClaimRelation relation;
    private final Set<UUID> ownerIds;
    private final Set<String> ownerNames, identifiers;
    private final List<ClaimArea> areas;

    public ClaimSnapshot(ClaimKey key, String name, Kind kind, UUID actor, ClaimRelation relation,
                         Collection<UUID> ownerIds, Collection<String> ownerNames,
                         Collection<String> aliases, Collection<ClaimArea> areas) {
        this.key = Objects.requireNonNull(key);
        this.name = name == null || name.isEmpty() ? key.id() : name;
        this.kind = Objects.requireNonNull(kind);
        this.actor = Objects.requireNonNull(actor);
        this.relation = Objects.requireNonNull(relation);
        this.ownerIds = immutableSet(ownerIds);
        this.ownerNames = immutableSet(ownerNames);
        Set<String> ids = new LinkedHashSet<>();
        ids.add(key.id());
        ids.add(this.name);
        ids.addAll(aliases);
        this.identifiers = immutableSet(ids);
        this.areas = Collections.unmodifiableList(new ArrayList<>(areas));
        if (this.areas.isEmpty() || this.areas.contains(null))
            throw new IllegalArgumentException("A claim must have a finite footprint");
    }

    private static <T> Set<T> immutableSet(Collection<T> values) {
        Set<T> copy = new LinkedHashSet<>(values);
        copy.remove(null);
        return Collections.unmodifiableSet(copy);
    }

    public ClaimKey key() { return key; }
    public String name() { return name; }
    public Kind kind() { return kind; }
    public UUID actor() { return actor; }
    public ClaimRelation relation() { return relation; }
    /** Known explicit owner identifiers; not necessarily a complete roster. */
    public Set<UUID> ownerIds() { return ownerIds; }
    public Set<String> ownerNames() { return ownerNames; }
    /** Native ID, name and relevant inherited identifiers for filtering. */
    public Set<String> identifiers() { return identifiers; }
    public List<ClaimArea> areas() { return areas; }

    public double distance(double x, double z) {
        double distance = Double.POSITIVE_INFINITY;
        for (ClaimArea area : areas) {
            if (area.boxDistance(x, z) >= distance) continue;
            distance = Math.min(distance, area.distance(x, z));
            if (distance == 0) return 0;
        }
        return distance;
    }
}
