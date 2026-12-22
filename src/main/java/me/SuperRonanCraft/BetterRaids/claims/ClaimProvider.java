package me.SuperRonanCraft.BetterRaids.claims;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/** The supported primary claim providers, independent of BetterRTP. */
public enum ClaimProvider {
    BETTERCLAIMS("BetterClaims"),
    TOWNY("Towny"),
    GRIEFPREVENTION("GriefPrevention"),
    GRIEFDEFENDER("GriefDefender"),
    WORLDGUARD("WorldGuard");

    private final String settingName;

    ClaimProvider(String name) { this.settingName = name; }

    public String settingName() { return settingName; }

    public Plugin findDependency() { return Bukkit.getPluginManager().getPlugin(settingName); }

    public boolean available() {
        Plugin plugin = findDependency();
        return plugin != null && plugin.isEnabled();
    }
}
