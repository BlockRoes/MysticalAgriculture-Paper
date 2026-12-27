package com.blockroes.mysticalfarms;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** Ускорители роста: COAL_BLOCK + ItemDisplay, тик роста примерно раз в 10 секунд. */
public final class AcceleratorManager {

    public static final Material KEY_BLOCK = Material.COAL_BLOCK;
    private static final Material LEGACY_BLOCK = Material.BLAST_FURNACE;

    private final MysticalFarmsPlugin plugin;
    private final UtilityItems items;
    private final FarmManager farms;
    private final NamespacedKey tierKey;
    private final NamespacedKey displayKey;
    private final Map<FarmKey, String> placed = new HashMap<>();
    private final Map<FarmKey, UUID> displays = new HashMap<>();
    private final File file;
    private final Random random = new Random();
    private BukkitTask task;
    private int migrated;

    public AcceleratorManager(MysticalFarmsPlugin plugin, UtilityItems items, FarmManager farms) {
        this.plugin = plugin;
        this.items = items;
        this.farms = farms;
        this.tierKey = new NamespacedKey(plugin, "accelerator_tier");
        this.displayKey = new NamespacedKey(plugin, "accelerator_display");
        this.file = new File(plugin.getDataFolder(), "accelerators.yml");
    }

    public String tierOf(Block block) {
        String tier = placed.get(FarmKey.of(block));
        Material type = block.getType();
        if (tier != null) {
            return type == KEY_BLOCK || type == LEGACY_BLOCK ? tier : null;
        }
        if (type == LEGACY_BLOCK && block.getState() instanceof TileState tile) {
            return tile.getPersistentDataContainer().get(tierKey, PersistentDataType.STRING);
        }
        return null;
    }

    private String migrateIfLegacy(Block block, String tier) {
        if (block.getType() != LEGACY_BLOCK) {
            return tier;
        }
        if (tier == null && block.getState() instanceof TileState tile) {
            tier = tile.getPersistentDataContainer().get(tierKey, PersistentDataType.STRING);
            if (tier == null) {
                return null;
            }
            placed.put(FarmKey.of(block), tier);
            save();
        }
        if (tier == null) {
            return null;
        }
        block.setType(KEY_BLOCK, false);
        migrated++;
        plugin.getLogger().info("Ускоритель роста (" + tier + ") перенесён с плавильной печи на "
                + KEY_BLOCK + ": " + FarmKey.of(block).id());
        return tier;
    }

    public void place(Block block, String tier) {
        block.setType(KEY_BLOCK, false);
        FarmKey key = FarmKey.of(block);
        placed.put(key, tier);
        ensureDisplay(block, tier);
        save();
    }

    public void remove(Block block) {
        FarmKey key = FarmKey.of(block);
        placed.remove(key);
        UUID uuid = displays.remove(key);
        if (uuid != null) {
            Entity entity = Bukkit.getEntity(uuid);
            if (entity != null) {
                entity.remove();
            }
        }
        if (block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) {
            String id = key.id();
            for (Entity entity : block.getWorld().getNearbyEntities(block.getLocation().add(0.5, 0.5, 0.5), 0.8, 0.8, 0.8)) {
                if (entity instanceof ItemDisplay
                        && id.equals(entity.getPersistentDataContainer().get(displayKey, PersistentDataType.STRING))) {
                    entity.remove();
                }
            }
        }
        save();
    }

    public void ensureDisplay(Block block, String tier) {
        World world = block.getWorld();
        if (!world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4) || !block.getChunk().isEntitiesLoaded()) {
            return;
        }
        FarmKey key = FarmKey.of(block);
        ItemStack visual = items.create(tier + "_growth_accelerator");
        ItemDisplay display = null;
        UUID saved = displays.get(key);
        if (saved != null && Bukkit.getEntity(saved) instanceof ItemDisplay existing && existing.isValid()) {
            display = existing;
        }
        String id = key.id();
        for (Entity entity : world.getNearbyEntities(block.getLocation().add(0.5, 0.5, 0.5), 0.8, 0.8, 0.8)) {
            if (entity instanceof ItemDisplay found
                    && id.equals(found.getPersistentDataContainer().get(displayKey, PersistentDataType.STRING))) {
                if (display == null) {
                    display = found;
                } else if (!found.getUniqueId().equals(display.getUniqueId())) {
                    found.remove();
                }
            }
        }
        if (display == null) {
            display = world.spawn(block.getLocation().add(0.5, 0.5, 0.5), ItemDisplay.class, d -> {
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                        new Vector3f(1.002f, 1.002f, 1.002f), new AxisAngle4f()));
                d.setPersistent(true);
                d.getPersistentDataContainer().set(displayKey, PersistentDataType.STRING, id);
                d.setItemStack(visual);
            });
        } else if (visual != null) {
            display.setItemStack(visual);
        }
        Display.Brightness full = new Display.Brightness(15, 15);
        if (!full.equals(display.getBrightness())) {
            display.setBrightness(full);
        }
        displays.put(key, display.getUniqueId());
    }

    public void refreshChunk(Chunk chunk) {
        migrateLegacyTiles(chunk);
        for (FarmKey key : new ArrayList<>(placed.keySet())) {
            if (key.world().equals(chunk.getWorld().getName())
                    && (key.x() >> 4) == chunk.getX() && (key.z() >> 4) == chunk.getZ()) {
                Block block = chunk.getWorld().getBlockAt(key.x(), key.y(), key.z());
                String tier = migrateIfLegacy(block, placed.get(key));
                if (tier != null && block.getType() == KEY_BLOCK) {
                    ensureDisplay(block, tier);
                }
            }
        }
    }

    public void refreshAll() {
        migrated = 0;
        for (FarmKey key : new ArrayList<>(placed.keySet())) {
            World world = Bukkit.getWorld(key.world());
            if (world == null || !world.isChunkLoaded(key.x() >> 4, key.z() >> 4)) {
                continue;
            }
            Block block = world.getBlockAt(key.x(), key.y(), key.z());
            String tier = migrateIfLegacy(block, placed.get(key));
            if (tier != null && block.getType() == KEY_BLOCK) {
                ensureDisplay(block, tier);
            }
        }
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                migrateLegacyTiles(chunk);
            }
        }
        if (migrated > 0) {
            plugin.getLogger().info("Перенесено ускорителей роста со старой плавильной печи: " + migrated);
        }
    }

    private void migrateLegacyTiles(Chunk chunk) {
        for (BlockState state : chunk.getTileEntities()) {
            if (state.getType() != LEGACY_BLOCK || !(state instanceof TileState tile)) {
                continue;
            }
            if (tile.getPersistentDataContainer().get(tierKey, PersistentDataType.STRING) == null) {
                continue;
            }
            Block block = state.getBlock();
            String tier = migrateIfLegacy(block, placed.get(FarmKey.of(block)));
            if (tier != null && block.getType() == KEY_BLOCK) {
                ensureDisplay(block, tier);
            }
        }
    }

    public void start() {
        stop();
        scheduleNext();
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void scheduleNext() {
        long delay = Math.round(200 * (0.9 + random.nextDouble() * 0.2));
        task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            tick();
            scheduleNext();
        }, delay);
    }

    private void tick() {
        for (Map.Entry<FarmKey, String> entry : new ArrayList<>(placed.entrySet())) {
            FarmKey key = entry.getKey();
            World world = Bukkit.getWorld(key.world());
            if (world == null || !world.isChunkLoaded(key.x() >> 4, key.z() >> 4)) {
                continue;
            }
            Block block = world.getBlockAt(key.x(), key.y(), key.z());
            String tier = migrateIfLegacy(block, entry.getValue());
            if (tier == null || block.getType() != KEY_BLOCK) {
                remove(block);
                continue;
            }
            UtilityItems.Def def = items.get(entry.getValue() + "_growth_accelerator");
            if (def == null) {
                continue;
            }
            growAbove(block, def.range());
            ensureDisplay(block, entry.getValue());
        }
    }

    private void growAbove(Block accelerator, int range) {
        int max = range + 2;
        for (int dy = 2; dy <= max; dy++) {
            Block plant = accelerator.getRelative(0, dy, 0);
            FarmBlock farm = farms.get(plant);
            if (farm != null) {
                farms.advance(farm, 1);
                return;
            }
            if (plant.applyBoneMeal(BlockFace.UP)) {
                return;
            }
        }
    }

    public void load() {
        placed.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (Map<?, ?> raw : yaml.getMapList("accelerators")) {
            try {
                FarmKey key = new FarmKey(String.valueOf(raw.get("world")),
                        ((Number) raw.get("x")).intValue(),
                        ((Number) raw.get("y")).intValue(),
                        ((Number) raw.get("z")).intValue());
                placed.put(key, String.valueOf(raw.get("tier")));
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Пропущен ускоритель в accelerators.yml: " + raw);
            }
        }
    }

    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map.Entry<FarmKey, String> entry : placed.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("world", entry.getKey().world());
            row.put("x", entry.getKey().x());
            row.put("y", entry.getKey().y());
            row.put("z", entry.getKey().z());
            row.put("tier", entry.getValue());
            list.add(row);
        }
        yaml.set("accelerators", list);
        try {
            plugin.getDataFolder().mkdirs();
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Не удалось сохранить accelerators.yml: " + ex.getMessage());
        }
    }

    public ItemStack dropItem(String tier) {
        return items.create(tier + "_growth_accelerator");
    }

    public Location dropAt(Block block) {
        return block.getLocation().add(0.5, 0.5, 0.5);
    }
}
