package me.SuperRonanCraft.BetterRaids.raid;

import me.SuperRonanCraft.BetterRaids.claims.ClaimLookupException;
import me.SuperRonanCraft.BetterRaids.claims.ClaimQuery;
import me.SuperRonanCraft.BetterRaids.claims.ClaimRelation;
import me.SuperRonanCraft.BetterRaids.claims.ClaimService;
import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import me.SuperRonanCraft.BetterRaids.raid.objective.RaidObjective;
import me.SuperRonanCraft.BetterRaids.raid.objective.ObjectivePoint;
import me.SuperRonanCraft.BetterRaids.raid.objective.ObjectiveZone;
import me.SuperRonanCraft.BetterRaids.raid.combat.CombatLoss;
import me.SuperRonanCraft.BetterRaids.raid.combat.CombatSnapshot;
import me.SuperRonanCraft.BetterRaids.raid.combat.RaidCombatListener;
import me.SuperRonanCraft.BetterRaids.raid.history.RaidHistory;
import me.SuperRonanCraft.BetterRaids.raid.history.RaidResult;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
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
    private final RaidBossBars bossBars;
    private final RaidCombatListener combatListener;
    private final Queue<CombatLoss> pendingLosses = new ConcurrentLinkedQueue<>();
    private volatile List<CombatSnapshot> combatSnapshots = Collections.emptyList();
    private RaidSettings settings;
    private ClaimService binding;
    private RaidEngine engine;
    private RaidHistory history;
    private static final int HISTORY_PAGE_SIZE = 10;
    private static final DateTimeFormatter HISTORY_DATE = DateTimeFormatter
            .ofPattern("uuuu-MM-dd HH:mm 'UTC'", Locale.ROOT).withZone(ZoneOffset.UTC);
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
        bossBars = new RaidBossBars(plugin, scheduler);
        combatListener = new RaidCombatListener(() -> combatSnapshots, this::queueCombatLoss);
    }

    public synchronized void start() {
        PluginCommand command = Objects.requireNonNull(plugin.getCommand("raid"), "raid command");
        open(settings);
        command.setExecutor(this);
        command.setTabCompleter(this);
        Bukkit.getPluginManager().registerEvents(combatListener, plugin);
        cancelTicker = scheduler.repeat(this::tick);
    }

    public synchronized void stop() {
        closed = true;
        combatSnapshots = Collections.emptyList();
        pendingLosses.clear();
        HandlerList.unregisterAll(combatListener);
        try { if (cancelTicker != null) cancelTicker.run(); }
        finally {
            try { closeSessions(false); }
            finally { engine = null; bossBars.close(); }
        }
    }

    public synchronized void reload(RaidSettings next) {
        if (closed) return;
        combatSnapshots = Collections.emptyList();
        pendingLosses.clear();
        closeSessions(true);
        bossBars.clear();
        open(next);
    }

    private void open(RaidSettings next) {
        settings = next;
        binding = claims.get();
        engine = null;
        history = null;
        if (!next.valid()) {
            plugin.getLogger().warning("Invalid Raids settings; standalone raid commands disabled. See config.yml.");
            return;
        }
        if (next.historyEnabled) {
            try { history = new RaidHistory(plugin.getDataFolder().toPath().resolve("raid-history.dat"), next.historyMaxEntries); }
            catch (IOException | RuntimeException error) { historyFailure(error); }
        }
        if (!next.enabled) return;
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
                long endedAt = now();
                engine.end(raid, endedAt);
                recordResult(raid, notify ? RaidSession.End.RELOADED : RaidSession.End.SHUTDOWN, endedAt);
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
                if (use && input.length > 0 && input[0].equalsIgnoreCase("start")) {
                    if (!eligiblePlayer(player)) { send(player, "NotEligible"); return; }
                    Location loc = player.getLocation();
                    anchor = new RaidAnchor(loc.getWorld().getUID(), loc.getX(), loc.getY(), loc.getZ());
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
            drainCombatLosses();
            if ("reload".equals(action) && args.length == 1) {
                if (!admin) { reply.send("Permission"); return; }
                if (reloadConfig.getAsBoolean()) reply.send(engine != null ? "Reloaded" : "ReloadedDisabled");
                return;
            }
            if ("admin".equals(action)) {
                if (!admin) { reply.send("Permission"); return; }
                if (args.length >= 2 && args[1].equalsIgnoreCase("history")) {
                    history(null, args, 2, reply);
                    return;
                }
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
            if ("history".equals(action)) {
                history(actor.id, args, 1, reply);
                return;
            }
            if (!ready()) { reply.send("Disabled"); return; }
            long now = now();
            for (RaidSession raid : engine.all())
                if (now >= raid.ends) finish(raid, raid.timeout());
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
                    broadcast(raid, objectiveKey(raid, "Point"), objectiveValues(raid));
                    broadcast(raid, objectiveKey(raid, "Instructions"), objectiveValues(raid));
                    showBossBar(raid, now);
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
                    reply.send(objectiveKey(raid, "Point"), objectiveValues(raid));
                    reply.send(objectiveKey(raid, "Instructions"), objectiveValues(raid));
                    if (raid.settings.combatEnabled) reply.send("Combat.Rules");
                    combatStatus(raid, actor.id, reply);
                    showBossBar(raid, now);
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
                    reply.send(objectiveKey(raid, "Point"), objectiveValues(raid));
                    reply.send(objectiveKey(raid, "Instructions"), objectiveValues(raid));
                    if (raid.settings.combatEnabled) reply.send("Combat.Rules");
                    combatStatus(raid, actor.id, reply);
                    showBossBar(raid, now);
                    break;
                }
                case "status": {
                    RaidSession raid = engine.requireParticipation(actor.id);
                    status(raid, reply);
                    if (raid.settings.combatEnabled) reply.send("Combat.Rules");
                    combatStatus(raid, actor.id, reply);
                    break;
                }
                case "leave": {
                    RaidSession raid = engine.requireParticipation(actor.id);
                    if (raid.leader.id.equals(actor.id)) finish(raid, RaidSession.End.SURRENDERED);
                    else {
                        engine.leave(raid, actor.id);
                        broadcast(raid, "Left", "%player%", actor.name);
                        reply.send("LeftSelf");
                        if (raid.allAttackersEliminated()) finishEliminated(raid);
                        else showBossBar(raid, now);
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
        } finally {
            publishCombat();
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
            drainCombatLosses();
            if (engine == null) return;
            long now = now();
            boolean validate = now >= nextValidation;
            if (validate) nextValidation = now + 10000;
            for (RaidSession raid : engine.all()) {
                if (!ready()) { finish(raid, RaidSession.End.INVALID_TARGET); continue; }
                if (now >= raid.ends) { finish(raid, raid.timeout()); continue; }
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
                    broadcast(raid, objectiveKey(raid, "Point"), objectiveValues(raid));
                    broadcast(raid, objectiveKey(raid, "Instructions"), objectiveValues(raid));
                    if (raid.settings.combatEnabled) broadcast(raid, "Combat.Rules");
                    publishCombat();
                }
                if (raid.phase == RaidSession.Phase.ACTIVE) {
                    RaidSession.End result = sampleObjective(raid);
                    if (result != null) { finish(raid, result); continue; }
                }
                showBossBar(raid, now);
            }
        } catch (IOException | RuntimeException | LinkageError error) { fail(error); }
        finally { publishCombat(); }
    }

    /**
     * Publish immutable, deny-only combat views from the serialized runtime. Events
     * read only this volatile list on the victim's owning thread.
     */
    private void publishCombat() {
        if (closed || engine == null || !settings.combatEnabled) {
            combatSnapshots = Collections.emptyList();
            return;
        }
        List<CombatSnapshot> next = new ArrayList<>();
        for (RaidSession raid : engine.all()) {
            if (raid.phase != RaidSession.Phase.ACTIVE || !raid.settings.combatEnabled) continue;
            next.add(new CombatSnapshot(raid.id, raid.ends, raid.objective.zone(),
                    raid.attackers.keySet(), raid.defenders.keySet(), raid.eliminated(),
                    raid.settings.friendlyFire, raid.settings.protectNonParticipants,
                    raid.settings.deathLimit, raid.settings.countDisconnectAsDeath));
        }
        combatSnapshots = Collections.unmodifiableList(next);
    }

    private void queueCombatLoss(CombatLoss loss) {
        if (closed) return;
        pendingLosses.add(loss);
        // Also drained before commands and scoring ticks, so delayed callbacks do
        // not normally allow a pre-death presence sample to advance the objective.
        try { scheduler.global(this::processCombatLosses); }
        catch (RuntimeException | LinkageError error) {
            if (!closed) plugin.getLogger().log(Level.FINE, "Combat loss queued for next raid tick.", error);
        }
    }

    private synchronized void processCombatLosses() {
        if (closed || engine == null) { pendingLosses.clear(); return; }
        try { drainCombatLosses(); }
        catch (IOException | RuntimeException | LinkageError error) { fail(error); }
        finally { publishCombat(); }
    }

    private void drainCombatLosses() throws IOException {
        CombatLoss loss;
        while ((loss = pendingLosses.poll()) != null) {
            if (engine == null || !ready()) continue;
            RaidSession raid = engine.byId(loss.raidId);
            if (raid == null || (loss.kind == CombatLoss.Kind.DISCONNECT && !raid.settings.countDisconnectAsDeath)
                    || !engine.recordLoss(raid, loss.playerId, loss.occurredAt, now())) continue;
            RaidActor actor = raid.knownParticipants.get(loss.playerId);
            String[] values = combatValues(raid, actor);
            broadcast(raid, "Combat.Loss", values);
            if (raid.eliminated(actor.id)) broadcast(raid, "Combat.Eliminated", values);
            if (raid.allAttackersEliminated()) finishEliminated(raid);
            else publishCombat();
        }
    }

    private void finishEliminated(RaidSession raid) throws IOException {
        RaidSession.End result = engine.validAttacker(raid, fresh(raid, raid.leader), raid.leader.id)
                ? RaidSession.End.ATTACKERS_ELIMINATED : RaidSession.End.INVALID_TARGET;
        finish(raid, result);
    }

    private static String[] combatValues(RaidSession raid, RaidActor actor) {
        int losses = raid.losses(actor.id), limit = raid.settings.deathLimit;
        return new String[]{"%player%", actor.name, "%losses%", String.valueOf(losses),
                "%limit%", String.valueOf(limit), "%remaining%", String.valueOf(Math.max(0, limit - losses))};
    }

    private void combatStatus(RaidSession raid, UUID actor, Reply reply) {
        if (!raid.settings.combatEnabled || raid.settings.deathLimit == 0) return;
        RaidActor participant = raid.knownParticipants.get(actor);
        if (participant != null) reply.send("Combat.Lives", combatValues(raid, participant));
        if (raid.eliminated(actor)) reply.send("Combat.EliminatedSelf");
    }

    /**
     * Consume only the prior complete generation, then request the next one. Position,
     * mode, life and permission are read on each entity owner; claims and state changes
     * remain on the global scheduler. No cross-region waits or native locations retained.
     */
    private RaidSession.End sampleObjective(RaidSession raid) {
        long nano = System.nanoTime();
        RaidObservation previous = raid.observation;
        // Very fast ticks must not replay or accelerate capture. Keep the generation until it is due.
        if (previous != null && !previous.ready(nano)) return null;
        raid.observation = null;
        if (previous != null) {
            Map<UUID, RaidObservation.Presence> samples = previous.complete(raid, nano);
            int attackers = 0, defenders = 0;
            boolean complete = samples != null;
            boolean leaderValidated = false;
            Set<UUID> contributors = new LinkedHashSet<>();
            if (complete) {
                for (Map.Entry<UUID, RaidObservation.Presence> entry : samples.entrySet()) {
                    RaidObservation.Presence presence = entry.getValue();
                    // A logout/reconnect changed the sampled connection. It is not a known absence.
                    if (Bukkit.getPlayer(entry.getKey()) != presence.connection) { complete = false; break; }
                    if (!presence.present) continue;
                    boolean attacker = raid.attackers.containsKey(entry.getKey());
                    RaidActor actor = attacker ? raid.attackers.get(entry.getKey()) : raid.defenders.get(entry.getKey());
                    if (actor == null) { complete = false; break; }
                    ClaimSnapshot current = fresh(raid, actor);
                    // Unknown membership or changed ownership must not create a false uncontested window.
                    if (current == null || current.relation() == ClaimRelation.UNKNOWN
                            || !RaidTargetPolicy.sameOwners(raid.target, current)) {
                        complete = false;
                        break;
                    }
                    if (attacker && engine.validAttacker(raid, current, actor.id)) {
                        attackers++;
                        contributors.add(actor.id);
                        if (actor.id.equals(raid.leader.id)) leaderValidated = true;
                    }
                    else if (!attacker && RaidTargetPolicy.defending(current)) {
                        defenders++;
                        contributors.add(actor.id);
                    }
                }
            }
            // Revalidate the leader and claim before any positive presence can affect an outcome.
            if (complete && (attackers > 0 || defenders > 0) && !leaderValidated
                    && !engine.validAttacker(raid, fresh(raid, raid.leader), raid.leader.id))
                return RaidSession.End.INVALID_TARGET;
            long observedAt = now();
            if (complete && observedAt < raid.ends) raid.contributors.addAll(contributors);
            RaidSession.End result = engine.advanceObjective(raid, attackers, defenders, complete, observedAt);
            if (result != null) return result;
        }

        RaidObservation observation = new RaidObservation(raid, System.nanoTime());
        raid.observation = observation;
        // The mode provides its immutable observation geometry, not its mutable state.
        ObjectiveZone zone = raid.objective.zone();
        for (UUID id : raid.scoringParticipants()) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                observation.record(id, null, false);
                continue;
            }
            scheduler.player(player, () -> {
                if (!player.isOnline() || !eligiblePlayer(player) || !player.hasPermission(USE)) {
                    observation.record(id, player, false);
                    return;
                }
                Location loc = player.getLocation();
                observation.record(id, player, zone.contains(loc.getWorld().getUID(), loc.getX(), loc.getY(), loc.getZ()));
            });
        }
        return null;
    }

    private static boolean eligiblePlayer(Player player) {
        GameMode mode = player.getGameMode();
        return !player.isDead() && (mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE);
    }

    private static String objectiveKey(RaidSession raid, String key) {
        return "Objective.Mode." + raid.objective.mode() + "." + key;
    }

    private String[] objectiveValues(RaidSession raid) {
        RaidObjective objective = raid.objective;
        ObjectivePoint point = objective.point();
        World world = Bukkit.getWorld(point.world);
        String status = text.apply("Raid.Messages.Objective.Status." + objective.status().name());
        return new String[]{
                "%claim%", raid.target.name(), "%mode%", objective.mode(),
                "%world%", world == null ? point.world.toString() : world.getName(),
                "%x%", coordinate(point.x), "%y%", coordinate(point.y), "%z%", coordinate(point.z),
                "%radius%", String.valueOf(objective.radius()), "%vertical%", String.valueOf(objective.verticalTolerance()),
                "%progress%", String.valueOf(objective.progressSeconds()), "%required%", String.valueOf(objective.requiredSeconds()),
                "%status%", status, "%seconds%", String.valueOf(raid.remaining(now()))
        };
    }

    private static String coordinate(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private void showBossBar(RaidSession raid, long now) {
        if (!raid.settings.bossBar) return;
        String key = raid.phase == RaidSession.Phase.PREPARING ? "BossBar.Preparing" : "BossBar.Active";
        String title = format(key, objectiveValues(raid));
        if (title.isEmpty()) { bossBars.remove(raid.id); return; }
        double progress = raid.phase == RaidSession.Phase.PREPARING
                ? (double) raid.remaining(now) / raid.settings.preparation
                : (double) raid.objective.progressSeconds() / raid.objective.requiredSeconds();
        bossBars.update(raid.id, raid.participants(), title, Math.max(0.0, Math.min(1.0, progress)));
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
        reply.send(objectiveKey(raid, "Point"), objectiveValues(raid));
        reply.send(objectiveKey(raid, "Instructions"), objectiveValues(raid));
        reply.send("Objective.Progress", objectiveValues(raid));
    }

    private void finish(RaidSession raid, RaidSession.End reason) throws IOException {
        if (engine == null || engine.byId(raid.id) != raid) return;
        long endedAt = now();
        engine.end(raid, endedAt);
        publishCombat();
        raid.observation = null;
        bossBars.remove(raid.id);
        // The essential ledger has committed and no live session can reward twice.
        boolean recorded = recordResult(raid, reason, endedAt);
        ended(raid, reason);
        if (recorded) rewardWinners(raid, winner(raid, reason));
    }

    private static RaidSession.Side winner(RaidSession raid, RaidSession.End reason) {
        return raid.phase == RaidSession.Phase.ACTIVE ? reason.winner : RaidSession.Side.NONE;
    }

    private void ended(RaidSession raid, RaidSession.End reason) {
        broadcast(raid, "End." + reason.name(), "%claim%", raid.target.name(), "%id%", raid.id.toString());
        RaidSession.Side winner = winner(raid, reason);
        if (winner != RaidSession.Side.NONE)
            broadcast(raid, "Winner." + winner.name(), "%claim%", raid.target.name(), "%id%", raid.id.toString());
    }

    private boolean recordResult(RaidSession raid, RaidSession.End reason, long endedAt) {
        if (history == null) return false;
        try {
            String claim = raid.target.name().trim().isEmpty() ? raid.target.key().id() : raid.target.name();
            return history.append(new RaidResult(raid.id, raid.leader.id, raid.knownParticipants.keySet(),
                    claim, raid.target.key().provider().settingName(), raid.objective.mode(),
                    raid.phase.name(), reason.name(), winner(raid, reason).name(),
                    raid.startedAt, Math.max(raid.startedAt, endedAt)));
        } catch (IOException | RuntimeException error) {
            historyFailure(error);
            return false;
        }
    }

    private void historyFailure(Throwable error) {
        history = null;
        plugin.getLogger().log(Level.WARNING,
                "Raid history unavailable; history and reward payouts disabled until reload. Standalone raids can continue.", error);
    }

    private void history(UUID viewer, String[] args, int offset, Reply reply) {
        if (history == null) { reply.send("History.Disabled"); return; }
        int page = 1;
        if (args.length > offset + 1) { reply.send("History.Usage"); return; }
        if (args.length == offset + 1) {
            try { page = Integer.parseInt(args[offset]); }
            catch (NumberFormatException error) { reply.send("History.Usage"); return; }
            if (page < 1) { reply.send("History.Usage"); return; }
        }
        List<RaidResult> matching = new ArrayList<>();
        for (RaidResult result : history.recent()) {
            if (viewer == null || result.participants.contains(viewer)) matching.add(result);
        }
        if (matching.isEmpty()) { reply.send("History.Empty"); return; }
        int total = (matching.size() + HISTORY_PAGE_SIZE - 1) / HISTORY_PAGE_SIZE;
        if (page > total) { reply.send("History.OutOfRange"); return; }
        reply.send("History.Header", "%page%", String.valueOf(page), "%pages%", String.valueOf(total));
        int start = (page - 1) * HISTORY_PAGE_SIZE;
        for (int i = start; i < Math.min(matching.size(), start + HISTORY_PAGE_SIZE); i++) {
            RaidResult result = matching.get(i);
            reply.send("History.Row", "%date%", HISTORY_DATE.format(Instant.ofEpochMilli(result.endedAt)),
                    "%claim%", result.claimName, "%winner%", result.winner, "%reason%", result.reason,
                    "%id%", result.raidId.toString(), "%mode%", result.mode, "%provider%", result.provider);
        }
    }

    /** Best-effort console commands, dispatched once after the durable outcome. Never retry a partial payout. */
    private void rewardWinners(RaidSession raid, RaidSession.Side winner) {
        if (winner == RaidSession.Side.NONE || !raid.settings.rewards.enabled() || closed) return;
        boolean attackersWon = winner == RaidSession.Side.ATTACKERS;
        for (RaidActor actor : (attackersWon ? raid.attackers : raid.defenders).values()) {
            if (closed || !plugin.isEnabled() || engine == null) return;
            if (!raid.rewardCandidate(actor.id) || Bukkit.getPlayer(actor.id) == null) continue;
            // Optional reward checks must not fail the core raid engine on adapter changes.
            try {
                ClaimSnapshot current = fresh(raid, actor);
                if (current == null || !RaidTargetPolicy.sameOwners(raid.target, current)) continue;
                if (attackersWon ? !engine.validAttacker(raid, current, actor.id) : !RaidTargetPolicy.defending(current))
                    continue;
            } catch (RuntimeException | LinkageError error) {
                plugin.getLogger().log(Level.WARNING,
                        "Could not revalidate reward eligibility for raid " + raid.id + ", player " + actor.id, error);
                continue;
            }
            for (String command : raid.settings.rewards.commands(attackersWon, actor.id, actor.name)) {
                if (closed || !plugin.isEnabled() || engine == null) return;
                try {
                    if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command))
                        plugin.getLogger().warning("Reward command was not handled for raid " + raid.id + ", player " + actor.id);
                } catch (RuntimeException | LinkageError error) {
                    plugin.getLogger().log(Level.WARNING,
                            "Reward command failed for raid " + raid.id + ", player " + actor.id + "; not retried.", error);
                }
            }
        }
    }

    private void fail(Throwable error) {
        plugin.getLogger().log(Level.SEVERE, "Standalone raids stopped; check raid-state.properties and reload. Claim protections remain unchanged.", error);
        RaidEngine previous = engine;
        engine = null;
        combatSnapshots = Collections.emptyList();
        pendingLosses.clear();
        bossBars.clear();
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
        String message = format(key, values);
        if (!message.isEmpty())
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&', text.apply("Raid.Prefix")) + message);
    }

    private String format(String key, String... values) {
        String message = text.apply("Raid.Messages." + key);
        for (int i = 0; i + 1 < values.length; i += 2) message = message.replace(values[i], values[i + 1]);
        return ChatColor.translateAlternateColorCodes('&', message);
    }

    @Override
    public synchronized List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        boolean use = sender instanceof Player && sender.hasPermission(USE), admin = sender.hasPermission(ADMIN);
        if (args.length == 1) {
            List<String> options = new ArrayList<>();
            if (use) Collections.addAll(options, "help", "start", "invite", "accept", "decline", "defend", "status", "history", "leave", "surrender");
            if (admin) Collections.addAll(options, "help", "admin", "reload");
            return matching(options, args[0]);
        }
        if (args.length == 2 && use && args[0].equalsIgnoreCase("invite")) return null; // Bukkit's player completion.
        if (args.length == 2 && admin && args[0].equalsIgnoreCase("admin"))
            return matching(Arrays.asList("list", "history", "cancel"), args[1]);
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
