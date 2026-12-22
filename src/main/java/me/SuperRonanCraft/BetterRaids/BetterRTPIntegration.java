package me.SuperRonanCraft.BetterRaids;

import me.SuperRonanCraft.BetterRaids.claims.ClaimProvider;

import me.SuperRonanCraft.BetterRTP.BetterRTP;
import me.SuperRonanCraft.BetterRTP.player.commands.RTPCommand;
import me.SuperRonanCraft.BetterRTP.player.commands.types.CmdReload;
import me.SuperRonanCraft.BetterRTP.references.customEvents.RTP_CommandEvent_After;
import me.SuperRonanCraft.BetterRTP.references.customEvents.RTP_TeleportPostEvent;
import me.SuperRonanCraft.BetterRTP.references.helpers.HelperRTP_Command;
import me.SuperRonanCraft.BetterRTP.references.messages.Message;
import me.SuperRonanCraft.BetterRTP.references.messages.Message_RTP;
import me.SuperRonanCraft.BetterRTP.versions.AsyncHandler;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.HandlerList;
import me.SuperRonanCraft.BetterRTP.references.depends.regionPlugins.REGIONPLUGINS;


/** Only loaded when the optional, enabled BetterRTP dependency is present. */
final class BetterRTPIntegration implements RaidIntegration, Listener {
    private final Main plugin;
    private NearCommand near;
    private BaseCommand base;
    private RaidInventoryViews inventoryViews;

    static RaidIntegration create(Main plugin) {
        return new BetterRTPIntegration(plugin);
    }

    private BetterRTPIntegration(Main plugin) { this.plugin = plugin; }

    @Override
    public void start() {
        inventoryViews = new RaidInventoryViews(plugin);
        near = new NearCommand(plugin, inventoryViews);
        base = new BaseCommand(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        reload();
    }

    @Override
    public void stop() {
        HandlerList.unregisterAll(this);
        if (near != null) near.clear();
        if (base != null) base.clear();
        try {
            if (inventoryViews != null) inventoryViews.stop();
        } finally {
            unregister();
        }
    }

    @Override
    public void reload() {
        near.clear();
        base.clear();
        inventoryViews.clear();
        unregister();
        if (near.enabled()) register(near);
        if (base.enabled()) {
            register(base);
            if (!plugin.canUseRtpBase(plugin.primaryProvider()))
                plugin.getLogger().warning("RTP Base requires an active BetterRTP protection hook for "
                        + plugin.primaryProvider().settingName() + "; Base requests will be refused.");
        }
    }

    @EventHandler
    public void onReload(RTP_CommandEvent_After event) {
        if (event.getCmd() instanceof CmdReload) plugin.load();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        near.quit(event.getPlayer());
        base.quit(event.getPlayer());
        inventoryViews.quit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTeleport(RTP_TeleportPostEvent event) {
        inventoryViews.onSuccess(event);
    }

    @Override
    public boolean respects(ClaimProvider provider) {
        // BetterClaims is not the old Pueblos plugin. Never treat the legacy hook
        // as evidence of a live BetterClaims protection check.
        for (REGIONPLUGINS coreProvider : REGIONPLUGINS.values()) {
            if (coreProvider.name().equals(provider.name()))
                return coreProvider.getPlugin().isRespecting() && coreProvider.isEnabled();
        }
        return false;
    }

    private void register(RTPCommand command) {
        for (RTPCommand existing : BetterRTP.getInstance().getCmd().commands) {
            if (existing.getName().equalsIgnoreCase(command.getName())) {
                plugin.getLogger().warning("/rtp " + command.getName() + " is already registered; not replacing another plugin's command.");
                return;
            }
        }
        HelperRTP_Command.registerCommand(command, false);
    }

    private void unregister() {
        BetterRTP core = BetterRTP.getInstance();
        if (core != null && core.getCmd() != null) {
            core.getCmd().commands.remove(near);
            core.getCmd().commands.remove(base);
        }
    }

    @Override
    public void send(CommandSender sender, String message, String label) {
        Runnable display = () -> {
            if (sender instanceof Player && !((Player) sender).isOnline()) return;
            String formatted = Message.placeholder(sender, Message_RTP.getPrefix() + message, label);
            if (formatted != null) sender.sendMessage(formatted);
        };
        if (sender instanceof Player && !AsyncHandler.isOwnedByCurrentRegion((Player) sender))
            AsyncHandler.syncAtEntity((Player) sender, display, () -> {});
        else display.run();
    }
}
