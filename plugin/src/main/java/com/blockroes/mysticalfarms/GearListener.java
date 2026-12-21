package com.blockroes.mysticalfarms;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/**
 * Бонус полного комплекта Супремиевой брони (как в Mystical Agriculture):
 * полёт в выживании, постоянная огнестойкость и отсутствие урона от падения.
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
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (UUID uuid : Set.copyOf(flightGranted)) {
            Player p = Bukkit.getPlayer(uuid);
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
