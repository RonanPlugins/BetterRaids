package me.SuperRonanCraft.BetterRaids;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/** Stable provider identifiers, independent of any teleport implementation. */
enum ClaimProvider {
    WORLDGUARD("WorldGuard"), TOWNY("Towny"), DOMINION("Dominion"),
    GRIEFPREVENTION("GriefPrevention"), GRIEFDEFENDER("GriefDefender"),
    HUSKCLAIMS("HuskClaims"), HUSKTOWNS("HuskTowns"), LANDS("Lands"),
    PUEBLOS("Pueblos"), REDPROTECT("RedProtect"), RESIDENCE("Residence"),
    ULTIMATECLAIMS("UltimateClaims"), XCLAIM("XClaim"),
    KINGDOMSX("KingdomsX", "Kingdoms"),
    FACTIONSUUID("FactionsUUID", "Factions"), SABERFACTIONS("SaberFactions", "Factions");

    private final String settingName;
    private final String pluginName;

    ClaimProvider(String name) { this(name, name); }

    ClaimProvider(String settingName, String pluginName) {
        this.settingName = settingName;
        this.pluginName = pluginName;
    }

    String settingName() { return settingName; }

    Plugin findDependency() { return Bukkit.getPluginManager().getPlugin(pluginName); }
}
