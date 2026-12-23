package me.SuperRonanCraft.BetterRaids.raid;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * One generation of entity-owned position samples. Writes are safe from separate
 * Folia regions; the runtime consumes this generation once on its global tick.
 * Incomplete or stale generations never grant capture progress.
 */
final class RaidObservation {
    private static final long MIN_AGE = TimeUnit.MILLISECONDS.toNanos(900);
    private static final long MAX_AGE = TimeUnit.MILLISECONDS.toNanos(2500);
    final long rosterRevision;
    final long started;
    private final Set<UUID> expected;
    private final Map<UUID, Presence> samples = new ConcurrentHashMap<>();

    RaidObservation(RaidSession raid, long started) {
        rosterRevision = raid.rosterRevision;
        expected = Collections.unmodifiableSet(raid.scoringParticipants());
        this.started = started;
    }

    static final class Presence {
        final Object connection;
        final boolean present;

        Presence(Object connection, boolean present) {
            this.connection = connection;
            this.present = present;
        }
    }

    boolean ready(long now) {
        return now - started >= MIN_AGE;
    }

    void record(UUID id, Object connection, boolean present) {
        if (expected.contains(id)) samples.putIfAbsent(id, new Presence(connection, present));
    }

    /** Null means no reliable observation; never turn a missing defender into an absent one. */
    Map<UUID, Presence> complete(RaidSession raid, long now) {
        long age = now - started;
        if (age < MIN_AGE || age > MAX_AGE || raid.rosterRevision != rosterRevision
                || samples.size() != expected.size()) return null;
        return new LinkedHashMap<>(samples);
    }
}
