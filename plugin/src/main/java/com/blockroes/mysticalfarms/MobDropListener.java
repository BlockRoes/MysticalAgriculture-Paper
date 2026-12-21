package com.blockroes.mysticalfarms;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;

/**
 * Настраиваемое выпадение Инфериевой эссенции при убийстве мобов.
 * Параметры задаются в {@code config.yml} (раздел {@code mob_inferium_drops})
 * и переключаются командой {@code /mf mobdrops on|off|toggle|status}.
 */
public final class MobDropListener implements Listener {

    private static final String SECTION = "mob_inferium_drops";

    private final MysticalFarmsPlugin plugin;
    private final CropRegistry cropRegistry;
    private final EssenceItem essenceItem;

    private boolean enabled = true;
    private boolean requirePlayerKill = true;
    private double hostileChance = 0.20;
    private double passiveChance = 0.0;
    private int bossGuaranteedAmount = 10;
    private int minAmount = 1;
    private int maxAmount = 1;

    public MobDropListener(MysticalFarmsPlugin plugin, CropRegistry cropRegistry, EssenceItem essenceItem) {
        this.plugin = plugin;
        this.cropRegistry = cropRegistry;
        this.essenceItem = essenceItem;
    }

    /** Загружает параметры выпадения из config.yml. */
    public void load(FileConfiguration config) {
        ConfigurationSection s = config.getConfigurationSection(SECTION);
        if (s == null) {
            enabled = true;
            requirePlayerKill = true;
            hostileChance = 0.20;
            passiveChance = 0.0;
            bossGuaranteedAmount = 10;
            minAmount = 1;
            maxAmount = 1;
            return;
        }
        enabled = s.getBoolean("enabled", true);
        requirePlayerKill = s.getBoolean("require_player_kill", true);
        hostileChance = clampChance(s.getDouble("hostile_chance", 0.20));
        passiveChance = clampChance(s.getDouble("passive_chance", 0.0));
        bossGuaranteedAmount = Math.max(0, s.getInt("boss_guaranteed_amount", 10));
        minAmount = Math.max(1, s.getInt("min_amount", 1));
        maxAmount = Math.max(minAmount, s.getInt("max_amount", minAmount));
    }

    private static double clampChance(double value) {
        if (Double.isNaN(value) || value < 0.0) {
            return 0.0;
        }
        return Math.min(1.0, value);
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** Включает или отключает выпадение и сохраняет изменение в config.yml. */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        plugin.getConfig().set(SECTION + ".enabled", enabled);
        plugin.saveConfig();
    }

    public boolean isRequirePlayerKill() {
        return requirePlayerKill;
    }

    public double hostileChance() {
        return hostileChance;
    }

    public double passiveChance() {
        return passiveChance;
    }

    public int bossGuaranteedAmount() {
        return bossGuaranteedAmount;
    }

    public int minAmount() {
        return minAmount;
    }

    public int maxAmount() {
        return maxAmount;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent e) {
        if (!enabled) {
            return;
        }
        LivingEntity entity = e.getEntity();
        if (!(entity instanceof Mob)) {
            return;
        }
        if (requirePlayerKill && entity.getKiller() == null) {
            return;
        }
        CropDefinition inferium = cropRegistry.byId(TierItems.INFERIUM_ESSENCE);
        if (inferium == null) {
            return;
        }

        if (entity instanceof Boss) {
            if (bossGuaranteedAmount > 0) {
                addDrops(e, inferium, bossGuaranteedAmount);
            }
            return;
        }

        double chance = (entity instanceof Enemy) ? hostileChance : passiveChance;
        if (chance <= 0.0) {
            return;
        }
        if (chance < 1.0 && ThreadLocalRandom.current().nextDouble() >= chance) {
            return;
        }

        int amount = (minAmount == maxAmount)
                ? minAmount
                : ThreadLocalRandom.current().nextInt(minAmount, maxAmount + 1);
        addDrops(e, inferium, amount);
    }

    private void addDrops(EntityDeathEvent e, CropDefinition inferium, int totalAmount) {
        int remaining = totalAmount;
        while (remaining > 0) {
            int stackSize = Math.min(64, remaining);
            e.getDrops().add(essenceItem.create(inferium, stackSize));
            remaining -= stackSize;
        }
    }
}
