package me.SuperRonanCraft.BetterRaids.raid;

import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;
import me.SuperRonanCraft.BetterRaids.raid.objective.RaidObjectives;
import me.SuperRonanCraft.BetterRaids.raid.objective.RaidObjective;
import me.SuperRonanCraft.BetterRaids.raid.objective.ObjectivePoint;
import org.bukkit.configuration.file.FileConfiguration;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Seconds for time settings, horizontal blocks for the start distance. */
public final class RaidSettings {
    final boolean enabled, requireOnlineDefenders, bossBar;
    final boolean combatEnabled, friendlyFire, protectNonParticipants, countDisconnectAsDeath;
    final int deathLimit;
    private final RaidObjectives.Configured objective;
    final int preparation, duration, maxAttackers, cooldown, shield, startDistance;
    private final Set<String> blacklist;
    private final boolean validTypes;

    public RaidSettings(FileConfiguration config) {
        boolean types = booleanOrMissing(config, "Enabled") && booleanOrMissing(config, "RequireOnlineDefenders")
                && booleanOrMissing(config, "BossBar")
                && booleanOrMissing(config, "Combat.Enabled")
                && booleanOrMissing(config, "Combat.FriendlyFire")
                && booleanOrMissing(config, "Combat.ProtectNonParticipants")
                && booleanOrMissing(config, "Combat.CountDisconnectAsDeath");
        for (String key : new String[]{"PreparationTime", "Duration", "MaxAttackers", "Cooldown", "ShieldDuration", "StartDistance", "Combat.DeathLimit"}) {
            Object value = config.get("Raids." + key);
            if (value != null && !(value instanceof Integer)) types = false;
        }
        Object list = config.get("Raids.Blacklist");
        if (list != null) {
            if (!(list instanceof java.util.List)) types = false;
            else for (Object value : (java.util.List<?>) list) if (!(value instanceof String)) types = false;
        }
        if (config.get("Raids") != null && !config.isConfigurationSection("Raids")) types = false;
        if (config.get("Raids.Combat") != null && !config.isConfigurationSection("Raids.Combat")) types = false;
        enabled = config.getBoolean("Raids.Enabled", true);
        bossBar = config.getBoolean("Raids.BossBar", true);
        combatEnabled = config.getBoolean("Raids.Combat.Enabled", false);
        friendlyFire = config.getBoolean("Raids.Combat.FriendlyFire", false);
        protectNonParticipants = config.getBoolean("Raids.Combat.ProtectNonParticipants", true);
        deathLimit = config.getInt("Raids.Combat.DeathLimit", 0);
        countDisconnectAsDeath = config.getBoolean("Raids.Combat.CountDisconnectAsDeath", false);
        preparation = config.getInt("Raids.PreparationTime", 60);
        duration = config.getInt("Raids.Duration", 900);
        RaidObjectives.Configured configured = null;
        try { configured = RaidObjectives.configure(config::get, config::isConfigurationSection, duration); }
        catch (IllegalArgumentException invalidObjective) { types = false; }
        objective = configured;
        validTypes = types;
        maxAttackers = config.getInt("Raids.MaxAttackers", 5);
        cooldown = config.getInt("Raids.Cooldown", 3600);
        shield = config.getInt("Raids.ShieldDuration", 86400);
        startDistance = config.getInt("Raids.StartDistance", 64);
        requireOnlineDefenders = config.getBoolean("Raids.RequireOnlineDefenders", true);
        Set<String> entries = new HashSet<>();
        for (String entry : config.getStringList("Raids.Blacklist"))
            entries.add(entry.trim().toLowerCase(Locale.ROOT));
        blacklist = Collections.unmodifiableSet(entries);
    }

    boolean valid() {
        return validTypes && preparation >= 1 && preparation <= 3600 && duration >= 1 && duration <= 86400
                && maxAttackers >= 1 && maxAttackers <= 50 && cooldown >= 0 && cooldown <= 2592000
                && shield >= 0 && shield <= 2592000 && startDistance >= 1 && startDistance <= 256
                && objective != null && deathLimit >= 0 && deathLimit <= 50;
    }

    RaidObjective objective(RaidAnchor anchor) {
        return objective.create(new ObjectivePoint(anchor.world, anchor.x, anchor.y, anchor.z));
    }

    private static boolean booleanOrMissing(FileConfiguration config, String key) {
        Object value = config.get("Raids." + key);
        return value == null || value instanceof Boolean;
    }

    boolean blacklisted(ClaimSnapshot claim) {
        for (String id : claim.identifiers())
            if (blacklist.contains((claim.key().provider().settingName() + ":" + id).toLowerCase(Locale.ROOT)))
                return true;
        return false;
    }
}
