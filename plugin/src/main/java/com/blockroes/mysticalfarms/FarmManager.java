package com.blockroes.mysticalfarms;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * Хранит посаженные фермы, растит их задачей случайного роста, управляет их сущностями
 * (ItemDisplay + Interaction) и сохраняет всё в farms.yml.
 */
public final class FarmManager {

    private final MysticalFarmsPlugin plugin;
    private final CropRegistry registry;
    private final SeedItem seedItem;
    private final EssenceItem essenceItem;
    private final FarmlandManager farmlands;
    private final NamespacedKey farmTag;
    private final Map<FarmKey, FarmBlock> farms = new HashMap<>();
    private final Random random = new Random();
    private final File file;

    private boolean dirty;
    private BukkitTask growthTask;
    private BukkitTask autosaveTask;

    public FarmManager(MysticalFarmsPlugin plugin, CropRegistry registry,
                       SeedItem seedItem, EssenceItem essenceItem, FarmlandManager farmlands) {
        this.farmlands = farmlands;
        this.plugin = plugin;
        this.registry = registry;
        this.seedItem = seedItem;
        this.essenceItem = essenceItem;
        this.farmTag = new NamespacedKey(plugin, "farm_key");
        this.file = new File(plugin.getDataFolder(), "farms.yml");
    }

    public int size() {
        return farms.size();
    }

    /** PDC-ключ, которым помечены сущности фермы (значение — {@link FarmKey#id()}). */
    public NamespacedKey farmTag() {
        return farmTag;
    }

    public FarmBlock get(Block block) {
        return farms.get(FarmKey.of(block));
    }

    /** Ферма, которой принадлежит сущность (ItemDisplay/Interaction с тегом farm_key), иначе null. */
    public FarmBlock getByEntity(Entity entity) {
        if (entity == null) {
            return null;
        }
        String id = entity.getPersistentDataContainer().get(farmTag, PersistentDataType.STRING);
        FarmKey key = FarmKey.parse(id);
        return key == null ? null : farms.get(key);
    }

    public CropDefinition definition(FarmBlock farm) {
        return registry.byId(farm.cropId());
    }

    public ModelSettings models() {
        return registry.models();
    }

    /** Точка выпадения предметов фермы. */
    public Location dropPoint(FarmBlock farm) {
        Location c = farm.center();
        return c == null ? null : c.add(0, 0.3, 0);
    }

    /** Создаёт ферму в указанном блоке (стадия 0): блок остаётся воздухом, спавнятся ItemDisplay + Interaction. */
    public FarmBlock plant(Block block, CropDefinition def) {
        if (!block.isEmpty()) {
            block.setType(Material.AIR, false);
        }
        FarmBlock farm = new FarmBlock(FarmKey.of(block), def.id(), 0, null, null);
        farms.put(farm.key(), farm);
        refresh(farm, false);
        dirty = true;
        return farm;
    }

    /** Удаляет ферму вместе с обеими сущностями. */
    public void remove(FarmBlock farm) {
        farm.removeEntities(farmTag);
        if (farms.remove(farm.key()) != null) {
            dirty = true;
        }
    }

    /** Мигрирует старый блок культуры в воздух, находит/создаёт сущности и обновляет модель. */
    public void refresh(FarmBlock farm, boolean deepScan) {
        CropDefinition def = definition(farm);
        if (def == null || !farm.isLoaded()) {
            return;
        }
        farm.clearLegacyBlock();
        if (farm.ensureEntities(def, models(), farmTag, deepScan)) {
            dirty = true;
        }
    }

    /** Обновляет все фермы в загруженных чанках (после включения плагина и /mf reload). */
    public void refreshAll() {
        for (FarmBlock farm : new ArrayList<>(farms.values())) {
            refresh(farm, true);
        }
    }

    /** Повышает стадию фермы и обновляет её 3D-модель. */
    public boolean advance(FarmBlock farm, int by) {
        CropDefinition def = definition(farm);
        if (def == null || !farm.grow(def, by)) {
            return false;
        }
        refresh(farm, false);
        dirty = true;
        return true;
    }

    /** Сбор урожая: выбрасывает эссенцию и сбрасывает ферму на стадию 0. */
    public void harvest(FarmBlock farm) {
        CropDefinition def = definition(farm);
        Location at = dropPoint(farm);
        if (def == null || at == null) {
            return;
        }
        // модификаторы пашни под фермой: урожай и шанс дополнительного семени
        FarmlandDefinition ground = groundDefinition(farm);
        double yieldMul = ground == null ? 1.0 : ground.yieldMultiplier();
        dropEssence(def, at, roundYield(def.dropAmount(), yieldMul));
        if (ground != null && ground.secondarySeedChance() > 0.0
                && random.nextDouble() < ground.secondarySeedChance()) {
            dropSeed(def, at);
        }
        farm.reset();
        refresh(farm, false);
        dirty = true;
    }

    public void dropEssence(CropDefinition def, Location at) {
        dropEssence(def, at, def.dropAmount());
    }

    /** Выбрасывает указанное число эссенций (стопками до 64). */
    public void dropEssence(CropDefinition def, Location at, int amount) {
        int left = amount;
        while (left > 0) {
            int part = Math.min(64, left);
            ItemStack stack = essenceItem.create(def, part);
            at.getWorld().dropItemNaturally(at, stack);
            left -= part;
        }
    }

    /** Пашня под фермой (кастомная или ванильная → пашня по умолчанию); null, если мир не загружен или пашни нет. */
    public FarmlandDefinition groundDefinition(FarmBlock farm) {
        Block block = farm.block();
        return block == null ? null : farmlands.effective(block.getRelative(BlockFace.DOWN));
    }

    /** base × множитель с вероятностным округлением дробной части, но не меньше 1. */
    private int roundYield(int base, double multiplier) {
        double value = base * multiplier;
        int whole = (int) Math.floor(value);
        if (random.nextDouble() < value - whole) {
            whole++;
        }
        return Math.max(1, whole);
    }

    public void dropSeed(CropDefinition def, Location at) {
        at.getWorld().dropItemNaturally(at, seedItem.create(def, 1));
    }

    /**
     * Сущности чанка подгрузились: на следующий тик удаляем «осиротевшие» сущности ферм
     * и пересвязываем фермы этого чанка (без дубликатов).
     */
    public void onEntitiesLoaded(Chunk chunk, List<Entity> entities) {
        List<Entity> tagged = new ArrayList<>();
        for (Entity e : entities) {
            if ((e instanceof ItemDisplay || e instanceof Interaction)
                    && e.getPersistentDataContainer().has(farmTag, PersistentDataType.STRING)) {
                tagged.add(e);
            }
        }
        String world = chunk.getWorld().getName();
        int cx = chunk.getX();
        int cz = chunk.getZ();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            for (Entity e : tagged) {
                if (e.isValid() && getByEntity(e) == null) {
                    e.remove();
                }
            }
            Set<FarmBlock> inChunk = new HashSet<>();
            for (FarmBlock farm : farms.values()) {
                FarmKey k = farm.key();
                if (k.world().equals(world) && (k.x() >> 4) == cx && (k.z() >> 4) == cz) {
                    inChunk.add(farm);
                }
            }
            for (FarmBlock farm : inChunk) {
                refresh(farm, true);
            }
        });
    }

    // ---------- задачи ----------

    public void startTasks() {
        stopTasks();
        long interval = Math.max(1, plugin.getConfig().getLong("settings.growth_tick_interval", 100L));
        growthTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::randomTick, interval, interval);

        long minutes = plugin.getConfig().getLong("settings.autosave_minutes", 5L);
        if (minutes > 0) {
            long ticks = minutes * 60L * 20L;
            autosaveTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
                if (dirty) {
                    save();
                }
            }, ticks, ticks);
        }
    }

    public void stopTasks() {
        if (growthTask != null) {
            growthTask.cancel();
            growthTask = null;
        }
        if (autosaveTask != null) {
            autosaveTask.cancel();
            autosaveTask = null;
        }
    }

    public void restartTasks() {
        startTasks();
    }

    /**
     * Случайный тик: для каждой фермы в загруженном чанке проверяем, что под ней грядка,
     * держим сущности на месте и с шансом growth_chance повышаем стадию.
     */
    private void randomTick() {
        for (FarmBlock farm : new ArrayList<>(farms.values())) {
            CropDefinition def = definition(farm);
            if (def == null || !farm.isLoaded()) {
                continue;
            }
            Block block = farm.block();
            if (block == null) {
                continue;
            }
            Location at = dropPoint(farm);
            if (block.getRelative(BlockFace.DOWN).getType() != Material.FARMLAND) {
                // грядку убрали сторонним способом — ферма гибнет, семя возвращается
                remove(farm);
                if (at != null) {
                    dropSeed(def, at);
                }
                continue;
            }
            if (!farm.clearLegacyBlock() && block.getType().isSolid()) {
                // клетку фермы заняли твёрдым блоком — ферма гибнет, семя возвращается
                remove(farm);
                if (at != null) {
                    dropSeed(def, at);
                }
                continue;
            }
            refresh(farm, false);
            // пашня под фермой: множитель скорости роста; на бесплодной и неподходящей пашне рост стоит
            double chance = def.growthChance();
            boolean fits = true;
            FarmlandDefinition ground = farmlands.effective(block.getRelative(BlockFace.DOWN));
            if (ground != null) {
                fits = ground.canGrow(def);
                chance = Math.min(1.0, chance * ground.growthSpeedMultiplier());
            }
            if (fits && !farm.isMature(def) && random.nextDouble() < chance) {
                advance(farm, 1);
            }
        }
    }

    // ---------- сохранение ----------

    public void load() {
        farms.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (Map<?, ?> raw : yaml.getMapList("farms")) {
            try {
                String world = String.valueOf(raw.get("world"));
                int x = ((Number) raw.get("x")).intValue();
                int y = ((Number) raw.get("y")).intValue();
                int z = ((Number) raw.get("z")).intValue();
                String crop = String.valueOf(raw.get("crop"));
                int stage = ((Number) raw.get("stage")).intValue();
                FarmKey key = new FarmKey(world, x, y, z);
                farms.put(key, new FarmBlock(key, crop, stage,
                        uuid(raw.get("display_uuid")), uuid(raw.get("interaction_uuid"))));
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Пропущена повреждённая запись в farms.yml: " + raw);
            }
        }
        plugin.getLogger().info("Загружено ферм: " + farms.size());
    }

    private static UUID uuid(Object raw) {
        if (raw == null) {
            return null;
        }
        try {
            return UUID.fromString(String.valueOf(raw));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        List<Map<String, Object>> list = new ArrayList<>();
        for (FarmBlock farm : farms.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("world", farm.key().world());
            m.put("x", farm.key().x());
            m.put("y", farm.key().y());
            m.put("z", farm.key().z());
            m.put("crop", farm.cropId());
            m.put("stage", farm.stage());
            if (farm.displayUuid() != null) {
                m.put("display_uuid", farm.displayUuid().toString());
            }
            if (farm.interactionUuid() != null) {
                m.put("interaction_uuid", farm.interactionUuid().toString());
            }
            list.add(m);
        }
        yaml.set("farms", list);
        try {
            plugin.getDataFolder().mkdirs();
            yaml.save(file);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Не удалось сохранить farms.yml: " + ex.getMessage());
        }
    }

    /** true, если это грядка, над которой посажена ферма (защита от вытаптывания, высыхания и т.п.). */
    public boolean isFarmland(Block block) {
        return block.getType() == Material.FARMLAND && get(block.getRelative(BlockFace.UP)) != null;
    }
}
