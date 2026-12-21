package com.blockroes.mysticalfarms;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/**
 * Бонусы полного комплекта Супремиевой брони (полёт в выживании, огнестойкость, иммунитет к падению)
 * и усиление выстрелов из тировых луков и арбалетов (бонусный урон стрелы и ускорение полёта).
 */
public final class GearListener implements Listener {

    private final MysticalFarmsPlugin plugin;
    private final GearItems gear;
    private final Set<UUID> flightGranted = new HashSet<>();
    private BukkitTask task;

    public GearListener(MysticalFarmsPlugin plugin, GearItems gear) {
        this.plugin = plugin;
        this.gear = gear;
    }

    public void start() {
        stop();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 10L, 10L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (UUID id : flightGranted) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                revokeFlight(p);
            }
        }
        flightGranted.clear();
    }

    public boolean hasFullSupremiumArmor(Player player) {
        ItemStack[] armor = player.getInventory().getArmorContents();
        if (armor == null || armor.length < 4) {
            return false;
        }
        for (ItemStack piece : armor) {
            if (!"supremium".equals(gear.gearTier(piece))) {
                return false;
            }
        }
        return true;
    }

    private void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            boolean full = hasFullSupremiumArmor(player);
            if (full) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 60, 0, true, false, false));
                GameMode gm = player.getGameMode();
                if ((gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE) && !player.getAllowFlight()) {
                    player.setAllowFlight(true);
                    flightGranted.add(player.getUniqueId());
                }
            } else if (flightGranted.remove(player.getUniqueId())) {
                revokeFlight(player);
            }
        }
    }

    private static void revokeFlight(Player player) {
        GameMode gm = player.getGameMode();
        if (gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE) {
            player.setFlying(false);
            player.setAllowFlight(false);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShootBow(EntityShootBowEvent event) {
        ItemStack bow = event.getBow();
        String id = gear.gearId(bow);
        if (id == null) {
            return;
        }
        GearItems.Def def = gear.get(id);
        if (def == null || !def.piece().ranged) {
            return;
        }
        GearItems.TierStats t = def.tier();
        Entity projectile = event.getProjectile();
        // Плавное ускорение полёта снаряда (1.025x для Инфериевого .. 1.275x для Пробуждённого Супремиевого)
        double velMul = 1.0 + (t.drawSpeedMulti() - 1.0) * 0.25;
        projectile.setVelocity(projectile.getVelocity().multiply(velMul));
        if (projectile instanceof AbstractArrow arrow) {
            arrow.setDamage(arrow.getDamage() + t.rangedBonusDamage());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFallDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) {
            return;
        }
        if (event.getEntity() instanceof Player player && hasFullSupremiumArmor(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (flightGranted.remove(player.getUniqueId())) {
            revokeFlight(player);
        }
    }
}
