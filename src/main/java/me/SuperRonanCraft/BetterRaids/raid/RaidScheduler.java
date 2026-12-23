package me.SuperRonanCraft.BetterRaids.raid;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import java.lang.reflect.Method;
import java.util.function.Consumer;

/** Standalone scheduler bridge; never uses the legacy scheduler on Folia. */
final class RaidScheduler {
    private final Plugin plugin;
    private final Object global;
    private final Method globalExecute, globalRepeat, entityScheduler, entityExecute, cancel;

    RaidScheduler(Plugin plugin) throws ReflectiveOperationException {
        this.plugin = plugin;
        Method getter;
        try {
            getter = Bukkit.class.getMethod("getGlobalRegionScheduler");
        } catch (NoSuchMethodException legacy) {
            try {
                Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
                throw new IllegalStateException("Folia global scheduler unavailable", legacy);
            } catch (ClassNotFoundException notFolia) {
                global = null;
                globalExecute = globalRepeat = entityScheduler = entityExecute = cancel = null;
                return;
            }
        }
        global = getter.invoke(null);
        globalExecute = getter.getReturnType().getMethod("execute", Plugin.class, Runnable.class);
        globalRepeat = getter.getReturnType().getMethod("runAtFixedRate", Plugin.class, Consumer.class, long.class, long.class);
        cancel = globalRepeat.getReturnType().getMethod("cancel");
        entityScheduler = Entity.class.getMethod("getScheduler");
        entityExecute = entityScheduler.getReturnType().getMethod("execute", Plugin.class, Runnable.class, Runnable.class, long.class);
    }

    void global(Runnable task) {
        if (global == null) Bukkit.getScheduler().runTask(plugin, task);
        else invoke(globalExecute, global, plugin, task);
    }

    void player(Player player, Runnable task) {
        if (global == null) global(task);
        else invoke(entityExecute, invoke(entityScheduler, player), plugin, task, null, 1L);
    }

    Runnable repeat(Runnable task) {
        if (global == null) {
            org.bukkit.scheduler.BukkitTask scheduled = Bukkit.getScheduler().runTaskTimer(plugin, task, 20L, 20L);
            return scheduled::cancel;
        }
        Object scheduled = invoke(globalRepeat, global, plugin, (Consumer<Object>) ignored -> task.run(), 20L, 20L);
        return () -> invoke(cancel, scheduled);
    }

    private static Object invoke(Method method, Object target, Object... args) {
        try { return method.invoke(target, args); }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Raid scheduler failed", error); }
    }
}
