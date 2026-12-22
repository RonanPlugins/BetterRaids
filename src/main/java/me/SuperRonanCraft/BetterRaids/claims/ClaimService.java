package me.SuperRonanCraft.BetterRaids.claims;

import me.SuperRonanCraft.BetterRaids.claims.providers.BetterClaimsAdapter;
import me.SuperRonanCraft.BetterRaids.claims.providers.GriefDefenderAdapter;
import me.SuperRonanCraft.BetterRaids.claims.providers.GriefPreventionAdapter;
import me.SuperRonanCraft.BetterRaids.claims.providers.TownyAdapter;
import me.SuperRonanCraft.BetterRaids.claims.providers.WorldGuardAdapter;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

/** The single live provider binding. A reload replaces this instance and invalidates outstanding work. */
public final class ClaimService implements AutoCloseable {
    private final ClaimProvider provider;
    private final Plugin dependency;
    private final ClaimAdapter adapter;
    private final Logger logger;
    private final AtomicBoolean warned = new AtomicBoolean();
    private volatile boolean closed;

    public static ClaimService open(ClaimProvider provider, Logger logger) {
        Plugin dependency = provider.findDependency();
        if (dependency == null || !dependency.isEnabled())
            throw new IllegalStateException(provider.settingName() + " is not installed or enabled");
        ClaimAdapter adapter;
        // Lazy construction: only the selected upstream API needs to be present on the server.
        switch (provider) {
            case BETTERCLAIMS: adapter = new BetterClaimsAdapter(dependency); break;
            case TOWNY: adapter = new TownyAdapter(); break;
            case GRIEFPREVENTION: adapter = new GriefPreventionAdapter(dependency); break;
            case GRIEFDEFENDER: adapter = new GriefDefenderAdapter(dependency); break;
            case WORLDGUARD: adapter = new WorldGuardAdapter(); break;
            default: throw new IllegalArgumentException("Unsupported provider " + provider);
        }
        return new ClaimService(provider, dependency, adapter, logger);
    }

    private ClaimService(ClaimProvider provider, Plugin dependency, ClaimAdapter adapter, Logger logger) {
        this.provider = provider;
        this.dependency = dependency;
        this.adapter = adapter;
        this.logger = logger;
    }

    public ClaimProvider provider() { return provider; }
    public boolean available() { return !closed && dependency.isEnabled() && provider.findDependency() == dependency; }

    /** Retire the binding on reload/disable, including references held by outstanding work. */
    @Override public void close() { closed = true; }

    /**
     * Synchronous native read, on the provider-safe scheduler. Returns nearby snapshots (bounding
     * box candidates, not exact-radius results), which can be processed asynchronously.
     * Does not authorize any raid action, and does not fall back on failure.
     */
    public List<ClaimSnapshot> discover(ClaimQuery query) throws ClaimLookupException {
        try {
            if (!available()) throw new IllegalStateException("Primary claim provider is unavailable");
            List<ClaimSnapshot> snapshots = new ArrayList<>(adapter.discover(query));
            Set<ClaimKey> keys = new HashSet<>();
            for (ClaimSnapshot claim : snapshots) {
                if (claim.key().provider() != provider || !claim.key().worldId().equals(query.worldId())
                        || !claim.actor().equals(query.actor()) || !keys.add(claim.key()))
                    throw new IllegalStateException("Invalid or duplicate claim snapshot: " + claim.key());
            }
            if (!available()) throw new IllegalStateException("Primary claim provider changed during discovery");
            warned.set(false);
            return Collections.unmodifiableList(snapshots);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            String message = "Could not read " + provider.settingName() + " claims";
            if (warned.compareAndSet(false, true)) logger.log(Level.WARNING, message, error);
            throw new ClaimLookupException(message, error);
        }
    }
}
