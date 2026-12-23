package me.SuperRonanCraft.BetterRaids.raid;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/**
 * Optional presentation only. Each native bar has exactly one viewer and is
 * created, changed and removed on that viewer's owning thread. Reflection
 * keeps the standalone raid runtime loadable on versions without boss bars.
 */
public final class RaidBossBars implements Listener {
    private final JavaPlugin plugin;
    private final RaidScheduler scheduler;
    private final boolean folia;
    private final Method isPrimaryThread;
    private final BossBarApi api;
    private final Map<UUID, View> views = new ConcurrentHashMap<>();
    private final AtomicBoolean failed = new AtomicBoolean();
    private final AtomicBoolean cleanupWarning = new AtomicBoolean();
    private volatile boolean closed;

    RaidBossBars(JavaPlugin plugin, RaidScheduler scheduler) {
        this.plugin = plugin;
        this.scheduler = scheduler;
        folia = isFolia();
        Method primary = null;
        try {
            primary = Bukkit.class.getMethod("isPrimaryThread");
        } catch (NoSuchMethodException | RuntimeException | LinkageError ignored) { }
        isPrimaryThread = primary;
        BossBarApi detected = null;
        try {
            detected = new BossBarApi();
            Bukkit.getPluginManager().registerEvents(this, plugin);
        } catch (ClassNotFoundException ignored) {
            // Bukkit versions before 1.9 do not provide this API.
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            fail(error);
            detected = null;
        }
        api = detected;
    }

    synchronized void update(UUID raidId, Set<UUID> participants, String title, double progress) {
        if (closed || api == null) return;
        if (failed.get() || title == null || title.isEmpty()) {
            if (failed.get()) clear();
            else remove(raidId);
            return;
        }
        try {
            updateViews(raidId, participants, new Frame(title,
                    Double.isFinite(progress) ? Math.max(0, Math.min(1, progress)) : 0));
        } catch (RuntimeException | LinkageError error) {
            fail(error);
            clear();
        }
    }

    private void updateViews(UUID raidId, Set<UUID> participants, Frame frame) {
        // Cleanup players who left the raid, logged out or reconnected.
        for (Map.Entry<UUID, View> entry : views.entrySet()) {
            View view = entry.getValue();
            if (view.raid.equals(raidId) &&
                    (!participants.contains(entry.getKey()) || Bukkit.getPlayer(entry.getKey()) != view.player)) {
                if (views.remove(entry.getKey(), view)) view.retire();
            }
        }
        for (UUID id : participants) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) continue;
            View view = views.get(id);
            if (view == null || !view.raid.equals(raidId) || view.player != player) {
                View next = new View(raidId, id, player);
                View previous = views.put(id, next);
                if (previous != null) previous.retire();
                view = next;
            }
            view.update(frame);
        }
    }

    synchronized void remove(UUID raidId) {
        for (Map.Entry<UUID, View> entry : views.entrySet()) {
            View view = entry.getValue();
            if (view.raid.equals(raidId) && views.remove(entry.getKey(), view)) view.retire();
        }
    }

    synchronized void clear() {
        for (View view : new ArrayList<>(views.values())) {
            if (views.remove(view.id, view)) view.retire();
        }
    }

    synchronized void close() {
        if (closed) return;
        closed = true;
        clear();
        if (api != null) {
            try { HandlerList.unregisterAll(this); }
            catch (RuntimeException | LinkageError error) { fail(error); }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        View view = views.get(player.getUniqueId());
        if (view != null && view.player == player && views.remove(player.getUniqueId(), view))
            view.retireOnOwner();
    }

    private boolean direct() {
        // Folia's primary-thread predicate is not an ownership test. Its
        // player work must always pass through the entity scheduler.
        if (folia || isPrimaryThread == null) return false;
        try { return Boolean.TRUE.equals(isPrimaryThread.invoke(null)); }
        catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) { return false; }
    }

    private static boolean isFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer", false, RaidBossBars.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException ignored) { return false; }
        catch (LinkageError | RuntimeException unknown) { return true; }
    }

    private void fail(Throwable error) {
        if (failed.compareAndSet(false, true))
            plugin.getLogger().log(Level.WARNING, "Optional raid boss bars are unavailable; use /raid status.", error);
    }

    private final class View {
        final UUID raid, id;
        final Player player;
        private Frame desired, displayed;
        private Object bar;
        private boolean retired, queued;

        View(UUID raid, UUID id, Player player) {
            this.raid = raid;
            this.id = id;
            this.player = player;
        }

        void update(Frame frame) {
            synchronized (this) {
                if (retired) return;
                desired = frame;
                if (queued) return;
                queued = true;
            }
            dispatch();
        }

        void retire() {
            synchronized (this) {
                retired = true;
                desired = null;
                // On ordinary Bukkit/Paper the shutdown thread can remove
                // bars even when the disabled plugin can no longer schedule.
                if (direct()) {
                    apply();
                    return;
                }
                if (queued) return;
                queued = true;
            }
            dispatch();
        }

        synchronized void retireOnOwner() {
            retired = true;
            desired = null;
            apply();
        }

        private void dispatch() {
            try {
                if (direct()) apply();
                else scheduler.player(player, this::apply);
            } catch (RuntimeException | LinkageError error) {
                synchronized (this) { queued = false; }
                // During Folia shutdown the scheduler may already reject
                // tasks. Never attempt cross-region bar mutation as fallback.
                if (closed || !plugin.isEnabled()) {
                    if (cleanupWarning.compareAndSet(false, true))
                        plugin.getLogger().log(Level.FINE, "Raid boss bar cleanup unavailable during shutdown.", error);
                } else fail(error);
            }
        }

        /** Called only on the viewer's owning thread. Updates are coalesced. */
        private synchronized void apply() {
            queued = false;
            try {
                if (retired || closed || failed.get() || !player.isOnline()) {
                    hide();
                    return;
                }
                Frame frame = desired;
                if (frame == null) return;
                if (bar == null) {
                    bar = api.create(frame.title);
                    api.progress.invoke(bar, frame.progress);
                    api.add.invoke(bar, player);
                } else if (displayed != null) {
                    if (!displayed.title.equals(frame.title)) api.title.invoke(bar, frame.title);
                    if (Double.compare(displayed.progress, frame.progress) != 0) api.progress.invoke(bar, frame.progress);
                }
                displayed = frame;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                fail(error);
                try { hide(); }
                catch (ReflectiveOperationException | RuntimeException | LinkageError cleanup) { fail(cleanup); }
            }
        }

        private void hide() throws ReflectiveOperationException {
            if (bar != null) {
                api.removeAll.invoke(bar);
                bar = null;
                displayed = null;
            }
        }
    }

    private static final class Frame {
        final String title;
        final double progress;
        Frame(String title, double progress) {
            this.title = title;
            this.progress = progress;
        }
    }

    private static final class BossBarApi {
        private final Method create, title, progress, add, removeAll;
        private final Object color, style, flags;

        BossBarApi() throws ReflectiveOperationException {
            ClassLoader loader = Bukkit.class.getClassLoader();
            Class<?> bar = Class.forName("org.bukkit.boss.BossBar", false, loader);
            Class<?> colors = Class.forName("org.bukkit.boss.BarColor", false, loader);
            Class<?> styles = Class.forName("org.bukkit.boss.BarStyle", false, loader);
            Class<?> flag = Class.forName("org.bukkit.boss.BarFlag", false, loader);
            flags = Array.newInstance(flag, 0);
            color = colors.getField("YELLOW").get(null);
            style = styles.getField("SOLID").get(null);
            create = Bukkit.class.getMethod("createBossBar", String.class, colors, styles, flags.getClass());
            title = bar.getMethod("setTitle", String.class);
            progress = bar.getMethod("setProgress", double.class);
            add = bar.getMethod("addPlayer", Player.class);
            removeAll = bar.getMethod("removeAll");
        }

        Object create(String title) throws ReflectiveOperationException {
            return create.invoke(null, title, color, style, flags);
        }
    }
}
