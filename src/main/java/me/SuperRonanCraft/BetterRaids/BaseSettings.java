package me.SuperRonanCraft.BetterRaids;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

final class BaseSettings {
    final boolean enabled;
    final int searchRadius, minDistance, maxDistance;
    private final Set<String> blacklist;

    BaseSettings(FileConfiguration config) {
        enabled = config.getBoolean("Base.Enabled", true);
        searchRadius = config.getInt("Base.SearchRadius", 5000);
        minDistance = config.getInt("Base.MinDistance", 10);
        maxDistance = config.getInt("Base.MaxDistance", 50);
        Set<String> entries = new HashSet<>();
        for (String entry : config.getStringList("Base.Blacklist"))
            entries.add(entry.trim().toLowerCase(Locale.ROOT));
        blacklist = Collections.unmodifiableSet(entries);
    }

    boolean valid() {
        return searchRadius >= 3 && searchRadius <= 30_000_000 && minDistance >= 0
                && maxDistance <= 30_000_000 && maxDistance - (long) minDistance >= 5;
    }

    boolean blacklisted(String provider, String name) {
        return blacklist.contains((provider + ":" + name).toLowerCase(Locale.ROOT));
    }
}
