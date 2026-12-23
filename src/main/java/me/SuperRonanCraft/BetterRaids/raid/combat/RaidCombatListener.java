package me.SuperRonanCraft.BetterRaids.raid.combat;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.projectiles.ProjectileSource;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Additive combat restrictions only. Reads a published snapshot on the event's owning thread;
 * no cross-region attacker location checks, role/provider calls, or native protection overrides.
 */
public final class RaidCombatListener implements Listener {
    private final Supplier<List<CombatSnapshot>> snapshots;
    private final Consumer<CombatLoss> onLoss;

    public RaidCombatListener(Supplier<List<CombatSnapshot>> snapshots, Consumer<CombatLoss> onLoss) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.onLoss = Objects.requireNonNull(onLoss, "onLoss");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player)) return;
        List<CombatSnapshot> active = snapshots.get();
        if (active.isEmpty()) return;
        UUID attacker = attacker(event.getDamager());
        if (attacker == null) return;
        Player victim = (Player) event.getEntity();
        UUID victimId = victim.getUniqueId();
        if (attacker.equals(victimId)) return;
        Location at = victim.getLocation();
        World world = at.getWorld();
        if (world != null && CombatSnapshot.shouldCancelAny(active, attacker, victimId, world.getUID(),
                at.getX(), at.getY(), at.getZ(), System.currentTimeMillis()))
            event.setCancelled(true); // Never remove a cancellation or grant permissions.
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        report(event.getEntity(), CombatLoss.Kind.DEATH);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        // A player who disconnects from the death screen already submitted a death report.
        if (!player.isDead()) report(player, CombatLoss.Kind.DISCONNECT);
    }

    private void report(Player player, CombatLoss.Kind kind) {
        long now = System.currentTimeMillis();
        List<CombatSnapshot> active = snapshots.get();
        if (active.isEmpty()) return;
        UUID id = player.getUniqueId();
        Location at = player.getLocation();
        World world = at.getWorld();
        if (world == null) return;
        UUID worldId = world.getUID();
        for (CombatSnapshot snapshot : active) {
            CombatLoss loss = snapshot.loss(id, worldId, at.getX(), at.getY(), at.getZ(), now, kind);
            if (loss != null) onLoss.accept(loss);
        }
    }

    private static UUID attacker(Entity damager) {
        if (damager instanceof Player) return damager.getUniqueId();
        if (damager instanceof Projectile) {
            ProjectileSource source = ((Projectile) damager).getShooter();
            if (source instanceof Player) return ((Player) source).getUniqueId();
        }
        return null;
    }
}
