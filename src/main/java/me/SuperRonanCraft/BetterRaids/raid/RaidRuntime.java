package me.SuperRonanCraft.BetterRaids.raid;

import me.SuperRonanCraft.BetterRaids.claims.ClaimLookupException;
import me.SuperRonanCraft.BetterRaids.claims.ClaimQuery;
import me.SuperRonanCraft.BetterRaids.claims.ClaimRelation;
import me.SuperRonanCraft.BetterRaids.claims.ClaimService;
import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Level;

import static me.SuperRonanCraft.BetterRaids.raid.RaidRejected.Reason.*;

/** Serializes raid transitions and native claim discovery on the global scheduler. */
public final class RaidRuntime implements CommandExecutor, TabCompleter {
    private static final String USE = "betterraids.raid.use", ADMIN = "betterraids.raid.admin";
    private final JavaPlugin plugin;
    private final Supplier<ClaimService> claims;
    private final BooleanSupplier reloadConfig;
    private final Function<String, String> text;
    private final RaidScheduler scheduler;
    private RaidSettings settings;
    private ClaimService binding;
    private RaidEngine engine;
    private Runnable cancelTicker;
    private volatile boolean closed;
    private long nextValidation;

    public RaidRuntime(JavaPlugin plugin, Supplier<ClaimService> claims, BooleanSupplier reloadConfig,
                       Function<String, String> text, RaidSettings settings) throws ReflectiveOperationException {
        this.plugin = plugin;
        this.claims = claims;
        this.reloadConfig = reloadConfig;
        this.text = text;
        this.settings = settings;
        scheduler = new RaidScheduler(plugin);
    }

    public synchronized void start() {
        PluginCommand command = Objects.requireNonNull(plugin.getCommand("raid"), "raid command");
        open(settings);
        command.setExecutor(this);
        command.setTabCompleter(this);
        cancelTicker = scheduler.repeat(this::tick);
    }

    public synchronized void stop() {
        closed = true;
        try { if (cancelTicker != null) cancelTicker.run(); }
        finally { closeSessions(false); engine = null; }
    }

    public synchronized void reload(RaidSettings next) {
        if (closed) return;
        closeSessions(true);
        open(next);
    }

    private void open(RaidSettings next) {
        settings = next;
        binding = claims.get();
        engine = null;
        if (!next.enabled) return;
        if (!next.valid()) {
            plugin.getLogger().warning("Invalid Raids settings; standalone raid commands disabled. See config.yml.");
            return;
        }
        try {
            engine = new RaidEngine(new RaidLedger(plugin.getDataFolder().toPath().resolve("raid-state.properties"), now()));
        } catch (IOException | RuntimeException error) {
            fail(error);
        }
    }

    private void closeSessions(boolean notify) {
        if (engine == null) return;
        try {
            for (RaidSession raid : engine.all()) {
                engine.end(raid, now());
                if (notify) scheduler.global(() -> ended(raid, RaidSession.End.RELOADED));
            }
        } catch (IOException | RuntimeException error) {
            fail(error);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        final String[] input = args.clone();
        if (sender instanceof Player) {
            Player player = (Player) sender;
            scheduler.player(player, () -> {
                if (closed || !player.isOnline()) return;
                RaidActor actor = new RaidActor(player.getUniqueId(), player.getName());
                boolean use = player.hasPermission(USE), admin = player.hasPermission(ADMIN);
                RaidAnchor anchor = null;
                if (input.length > 0 && input[0].equalsIgnoreCase("start")) {
                    Location loc = player.getLocation();
                    anchor = new RaidAnchor(loc.getWorld().getUID(), loc.getX(), loc.getZ());
                }
                final RaidAnchor snapshot = anchor;
                scheduler.global(() -> handle(actor, snapshot, use, admin, input, (key, values) -> tell(actor.id, key, values)));
            });
        } else {
            boolean admin = sender.hasPermission(ADMIN);
            scheduler.global(() -> handle(null, null, false, admin, input, (key, values) -> send(sender, key, values)));
        }
        return true;
    }

    private interface Reply { void send(String key, String... values); }

    private synchronized void handle(RaidActor actor, RaidAnchor anchor, boolean use, boolean admin, String[] args, Reply reply) {
        if (closed) return;
        String action = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        try {
            if ("reload".equals(action) && args.length == 1) {
                if (!admin) { reply.send("Permission"); return; }
                if (reloadConfig.getAsBoolean()) reply.send(engine != null ? "Reloaded" : "ReloadedDisabled");
                return;
            }
            if ("admin".equals(action)) {
                if (!admin) { reply.send("Permission"); return; }
                if (engine == null) { reply.send("Disabled"); return; }
                if (args.length == 2 && args[1].equalsIgnoreCase("list")) {
                    List<RaidSession> all = engine.all();
                    if (all.isEmpty()) reply.send("Empty");
                    for (RaidSession raid : all) status(raid, reply);
                } else if (args.length == 3 && args[1].equalsIgnoreCase("cancel")) {
                    finish(requireRaid(args[2]), RaidSession.End.CANCELLED);
                    reply.send("Cancelled");
                } else reply.send("AdminHelp");
                return;
            }
            if ("help".equals(action)) {
                if (use) reply.send("Help");
                if (admin) reply.send("AdminHelp");
                if (!use && !admin) reply.send("Permission");
                return;
            }
            if (actor == null) { reply.send("PlayerOnly"); return; }
            if (!use) { reply.send("Permission"); return; }
            if (!ready()) { reply.send("Disabled"); return; }
            long now = now();
            for (RaidSession raid : engine.all())
                if (now >= raid.ends) finish(raid, RaidSession.End.EXPIRED);
            if (args.length != (action.equals("invite") || action.equals("defend") ? 2 : 1)) {
                reply.send("Help"); return;
            }
            switch (action) {
                case "start": {
                    ClaimSnapshot target = RaidTargetPolicy.nearest(discover(actor, anchor, settings.startDistance), anchor, settings);
                    if (target == null) throw new RaidRejected(INVALID_TARGET);
                    if (settings.requireOnlineDefenders && !onlineOwner(target)) throw new RaidRejected(NO_DEFENDER);
                    RaidSession raid = engine.start(actor, anchor, target, settings, now);
                    broadcast(raid, "Started", "%claim%", target.name(), "%id%", raid.id.toString(), "%seconds%", String.valueOf(raid.settings.preparation));
                    break;
                }
                case "invite": {
                    Player target = Bukkit.getPlayerExact(args[1]);
                    if (target == null) { reply.send("NotOnline"); break; }
                    RaidSession raid = engine.invite(actor.id, target.getUniqueId(), now);
                    tell(target.getUniqueId(), "Invitation", "%player%", actor.name, "%claim%", raid.target.name());
                    reply.send("Invited", "%player%", args[1]);
                    break;
                }
                case "accept": {
                    RaidSession raid = engine.requireInvitation(actor.id);
                    engine.accept(actor, fresh(raid, actor), now);
                    broadcast(raid, "Joined", "%player%", actor.name);
                    break;
                }
                case "decline": {
                    RaidSession raid = engine.decline(actor.id);
                    tell(raid.leader.id, "Declined", "%player%", actor.name);
                    reply.send("DeclinedSelf");
                    break;
                }
                case "defend": {
                    RaidSession raid = requireRaid(args[1]);
                    engine.defend(raid, actor, fresh(raid, actor), now);
                    broadcast(raid, "Defending", "%player%", actor.name);
                    break;
                }
                case "status": status(engine.requireParticipation(actor.id), reply); break;
                case "leave": {
                    RaidSession raid = engine.requireParticipation(actor.id);
                    if (raid.leader.id.equals(actor.id)) finish(raid, RaidSession.End.SURRENDERED);
                    else {
                        engine.leave(raid, actor.id);
                        broadcast(raid, "Left", "%player%", actor.name);
                        reply.send("LeftSelf");
                    }
                    break;
                }
                case "surrender": {
                    RaidSession raid = engine.requireParticipation(actor.id);
                    if (raid.leader.id.equals(actor.id)) finish(raid, RaidSession.End.SURRENDERED);
                    else {
                        ClaimSnapshot fresh = fresh(raid, actor);
                        if (!raid.defenders.containsKey(actor.id) || fresh == null
                                || !RaidTargetPolicy.sameOwners(raid.target, fresh) || fresh.relation() != ClaimRelation.OWNER)
                            throw new RaidRejected(NOT_OWNER);
                        finish(raid, RaidSession.End.DEFENDER_SURRENDERED);
                    }
                    break;
                }
                default: reply.send("Help");
            }
        } catch (RaidRejected rejected) {
            reply.send(rejected.reason.name(), "%seconds%", String.valueOf(rejected.seconds));
        } catch (ClaimLookupException error) {
            reply.send("INVALID_TARGET");
        } catch (IOException | RuntimeException | LinkageError error) {
            fail(error);
            reply.send("Disabled");
        }
    }

    private boolean ready() { return engine != null && binding != null && claims.get() == binding && binding.available(); }

    private List<ClaimSnapshot> discover(RaidActor actor, RaidAnchor anchor, int distance) throws ClaimLookupException, RaidRejected {
        if (anchor == null || !ready()) throw new RaidRejected(INVALID_TARGET);
        World world = Bukkit.getWorld(anchor.world);
        if (world == null) throw new RaidRejected(INVALID_TARGET);
        return binding.discover(new ClaimQuery(world, actor.id, actor.name, anchor.x, anchor.z, distance));
    }

    private ClaimSnapshot fresh(RaidSession raid, RaidActor actor) {
        try {
            List<ClaimSnapshot> candidates = discover(actor, raid.anchor, raid.settings.startDistance);
            if (!RaidTargetPolicy.outside(candidates, raid.anchor)) return null;
            for (ClaimSnapshot claim : candidates)
                if (claim.key().equals(raid.target.key()) && claim.distance(raid.anchor.x, raid.anchor.z) <= raid.settings.startDistance)
                    return claim;
        } catch (ClaimLookupException | RaidRejected ignored) { }
        return null;
    }

    private boolean onlineOwner(ClaimSnapshot claim) {
        for (UUID id : claim.ownerIds()) if (Bukkit.getPlayer(id) != null) return true;
        for (String name : claim.ownerNames()) if (Bukkit.getPlayerExact(name) != null) return true;
        return false;
    }

    private boolean onlineDefender(RaidSession raid) {
        if (onlineOwner(raid.target)) return true;
        for (RaidActor actor : raid.defenders.values()) {
            if (Bukkit.getPlayer(actor.id) == null) continue;
            ClaimSnapshot fresh = fresh(raid, actor);
            if (fresh != null && RaidTargetPolicy.sameOwners(raid.target, fresh) && RaidTargetPolicy.defending(fresh)) return true;
        }
        return false;
    }

    private synchronized void tick() {
        if (closed || engine == null) return;
        try {
            long now = now();
            boolean validate = now >= nextValidation;
            if (validate) nextValidation = now + 10000;
            for (RaidSession raid : engine.all()) {
                if (!ready()) { finish(raid, RaidSession.End.INVALID_TARGET); continue; }
                if (now >= raid.ends) { finish(raid, RaidSession.End.EXPIRED); continue; }
                boolean activate = raid.phase == RaidSession.Phase.PREPARING && now >= raid.preparationEnds;
                if (validate || activate) {
                    boolean valid = true;
                    for (RaidActor attacker : activate ? raid.attackers.values() : Collections.singleton(raid.leader))
                        if (!engine.validAttacker(raid, fresh(raid, attacker), attacker.id)) { valid = false; break; }
                    if (!valid) { finish(raid, RaidSession.End.INVALID_TARGET); continue; }
                }
                if (activate) {
                    if (raid.settings.requireOnlineDefenders && !onlineDefender(raid)) {
                        broadcast(raid, "NO_DEFENDER");
                        finish(raid, RaidSession.End.CANCELLED);
                        continue;
                    }
                    engine.activate(raid, now);
                    broadcast(raid, "Active", "%claim%", raid.target.name(), "%seconds%", String.valueOf(raid.remaining(now)));
                }
            }
        } catch (IOException | RuntimeException | LinkageError error) { fail(error); }
    }

    private RaidSession requireRaid(String id) throws RaidRejected {
        try {
            RaidSession raid = engine.byId(UUID.fromString(id));
            if (raid != null) return raid;
        } catch (IllegalArgumentException ignored) { }
        throw new RaidRejected(NO_RAID);
    }

    private void status(RaidSession raid, Reply reply) {
        reply.send("Status", "%id%", raid.id.toString(), "%claim%", raid.target.name(),
                "%phase%", raid.phase.name(), "%seconds%", String.valueOf(raid.remaining(now())),
                "%attackers%", String.valueOf(raid.attackers.size()), "%defenders%", String.valueOf(raid.defenders.size()));
    }

    private void finish(RaidSession raid, RaidSession.End reason) throws IOException {
        engine.end(raid, now());
        ended(raid, reason);
    }

    private void ended(RaidSession raid, RaidSession.End reason) {
        broadcast(raid, "End." + reason.name(), "%claim%", raid.target.name(), "%id%", raid.id.toString());
    }

    private void fail(Throwable error) {
        plugin.getLogger().log(Level.SEVERE, "Standalone raids stopped; check raid-state.properties and reload. Claim protections remain unchanged.", error);
        RaidEngine previous = engine;
        engine = null;
        if (previous != null) {
            List<RaidSession> sessions = previous.all();
            previous.abandonAll();
            if (!closed) {
                try { scheduler.global(() -> {
                    for (RaidSession raid : sessions) broadcast(raid, "Disabled");
                }); } catch (RuntimeException schedulingError) {
                    plugin.getLogger().log(Level.WARNING, "Could not notify participants of raid shutdown.", schedulingError);
                }
            }
        }
    }

    private void broadcast(RaidSession raid, String key, String... values) {
        Set<UUID> ids = raid.participants();
        ids.addAll(raid.target.ownerIds());
        for (String name : raid.target.ownerNames()) {
            Player player = Bukkit.getPlayerExact(name);
            if (player != null) ids.add(player.getUniqueId());
        }
        for (UUID id : ids) tell(id, key, values);
    }

    private void tell(UUID id, String key, String... values) {
        Player player = Bukkit.getPlayer(id);
        if (player != null) scheduler.player(player, () -> {
            if (!closed && player.isOnline()) send(player, key, values);
        });
    }

    private void send(CommandSender sender, String key, String... values) {
        String message = text.apply("Raid.Messages." + key);
        if (message.isEmpty()) return;
        for (int i = 0; i + 1 < values.length; i += 2) message = message.replace(values[i], values[i + 1]);
        sender.sendMessage(ChatColor.translateAlternateColorCodes('&', text.apply("Raid.Prefix") + message));
    }

    @Override
    public synchronized List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        boolean use = sender instanceof Player && sender.hasPermission(USE), admin = sender.hasPermission(ADMIN);
        if (args.length == 1) {
            List<String> options = new ArrayList<>();
            if (use) Collections.addAll(options, "help", "start", "invite", "accept", "decline", "defend", "status", "leave", "surrender");
            if (admin) Collections.addAll(options, "help", "admin", "reload");
            return matching(options, args[0]);
        }
        if (args.length == 2 && use && args[0].equalsIgnoreCase("invite")) return null; // Bukkit's player completion.
        if (args.length == 2 && admin && args[0].equalsIgnoreCase("admin"))
            return matching(Arrays.asList("list", "cancel"), args[1]);
        if (args.length == 3 && admin && args[0].equalsIgnoreCase("admin") && args[1].equalsIgnoreCase("cancel") && engine != null) {
            List<String> ids = new ArrayList<>();
            for (RaidSession raid : engine.all()) ids.add(raid.id.toString());
            return matching(ids, args[2]);
        }
        return Collections.emptyList();
    }

    private static List<String> matching(List<String> options, String prefix) {
        Set<String> results = new LinkedHashSet<>();
        for (String option : options) if (option.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))) results.add(option);
        return new ArrayList<>(results);
    }

    private static long now() { return System.currentTimeMillis(); }
}
