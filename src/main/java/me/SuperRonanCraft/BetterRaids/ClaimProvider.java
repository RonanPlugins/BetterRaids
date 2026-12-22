package me.SuperRonanCraft.BetterRaids;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/** The supported primary claim providers, independent of BetterRTP. */
enum ClaimProvider {
    BETTERCLAIMS("BetterClaims"),
    TOWNY("Towny"),
    GRIEFPREVENTION("GriefPrevention"),
    GRIEFDEFENDER("GriefDefender"),
    WORLDGUARD("WorldGuard");

    private final String settingName;

    ClaimProvider(String name) { this.settingName = name; }

    String settingName() { return settingName; }

    Plugin findDependency() { return Bukkit.getPluginManager().getPlugin(settingName); }

    boolean available() {
        Plugin plugin = findDependency();
        return plugin != null && plugin.isEnabled();
    }
}
