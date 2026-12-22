package me.SuperRonanCraft.BetterRaids;

import me.SuperRonanCraft.BetterRaids.claims.ClaimProvider;

import org.bukkit.command.CommandSender;

/** Optional integration boundary; no BetterRTP classes in its public signatures. */
interface RaidIntegration {
    void start();
    void reload();
    void stop();
    boolean respects(ClaimProvider provider);
    void send(CommandSender sender, String message, String label);
}
