package com.blockroes.mysticalfarms;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * Хранит установленные кастомные пашни, управляет их ItemDisplay
 * и сохраняет всё в farmlands.yml (при изменении и при выключении плагина).
 * Устаревшие Interaction-хитбоксы снимаются при обновлении сущностей.
 */
public final class FarmlandManager {

    /** Как часто (в тиках) проверяем, что блок пашни на месте и влажность не упала. */
    private static final long CHECK_INTERVAL = 200L;

    private final MysticalFarmsPlugin plugin;
    private final FarmlandRegistry registry;
    private final CropRegistry cropRegistry;
    private final FarmlandItem item;
    private final NamespacedKey farmlandTag;
    private final Map<FarmKey, FarmlandBlock> farmlands = new HashMap<>();
    /**
     * Записи пашен типов, которых больше нет в config.yml (например удалённые barren / fertile):
     * блок остаётся обычной ванильной пашней, а их сущности (ItemDisplay + Interaction) убираются.
     */
    private final List<FarmlandBlock> retired = new ArrayList<>();
    private final File file;
    private BukkitTask checkTask;

    public FarmlandManager(MysticalFarmsPlugin plugin, FarmlandRegistry registry,
                           CropRegistry cropRegistry, FarmlandItem item) {
        this.plugin = plugin;
        this.registry = registry;
        this.cropRegistry = cropRegistry;
        this.item = item;
        this.farmlandTag = new NamespacedKey(plugin, "farmland_key");
        this.file = new File(plugin.getDataFolder(), "farmlands.yml");
    }

    public int size() {
        return farmlands.size();
    }

    /** PDC-ключ, которым помечены сущности пашни (значение — {@link FarmKey#id()} блока пашни). */
    public NamespacedKey farmlandTag() {
        return farmlandTag;
    }

    /** Кастомная пашня в этом блоке или null. */
    public FarmlandBlock get(Block block) {
        return farmlands.get(FarmKey.of(block));
    }

    /** Пашня, которой принадлежит сущность (ItemDisplay/Interaction с тегом farmland_key), иначе null. */
    public FarmlandBlock getByEntity(Entity entity) {
        if (entity == null) {
            return null;
        }
        String id = entity.getPersistentDataContainer().get(farmlandTag, PersistentDataType.STRING);
        FarmKey key = FarmKey.parse(id);
        return key == null ? null : farmlands.get(key);
    }

    public FarmlandDefinition definition(FarmlandBlock farmland) {
        return registry.getOrDefault(farmland.typeId());
    }

    /**
     * Параметры пашни под блоком: тип кастомной пашни; для обычной ванильной пашни — пашня по умолчанию;
     * null, если блок вообще не пашня.
     */
    public FarmlandDefinition effective(Block ground) {
        FarmlandBlock custom = get(ground);
        if (custom != null) {
            return definition(custom);
        }
        return ground.getType() == Material.FARMLAND ? registry.defaultFarmland() : null;
    }

    /** Ставит кастомную пашню: блок становится увлажнённой ванильной FARMLAND + создаются сущности. */
    public FarmlandBlock place(Block block, FarmlandDefinition def) {
        FarmKey key = FarmKey.of(block);
        FarmlandBlock old = farmlands.remove(key);
        if (old != null) {
            old.removeEntities(farmlandTag);
        }
        block.setType(Material.FARMLAND, false);
        hydrate(block);
        FarmlandBlock farmland = new FarmlandBlock(key, def.id(), null, null);
        farmlands.put(key, farmland);
        farmland.ensureEntities(def, cropRegistry.models(), farmlandTag, true);
        save();
        return farmland;
    }

    public boolean remove(Block block) {
        FarmlandBlock farmland = get(block);
        if (farmland == null) {
            return false;
        }
        remove(farmland);
        return true;
    }

    /** Удаляет запись пашни вместе с обеими сущностями (сам блок не трогает). */
    public void remove(FarmlandBlock farmland) {
        farmland.removeEntities(farmlandTag);
        if (farmlands.remove(farmland.key()) != null) {
            save();
        }
    }

    /** Находит/создаёт сущности пашни и приводит модель к её типу. */
    public void ensureEntities(FarmlandBlock farmland) {
        ensureEntities(farmland, false);
    }

    public void ensureEntities(FarmlandBlock farmland, boolean deepScan) {
        if (!farmland.isLoaded()) {
            return;
        }
        if (farmland.ensureEntities(definition(farmland), cropRegistry.models(), farmlandTag, deepScan)) {
            save();
        }
    }

    /** Обновляет все пашни в загруженных чанках (после включения плагина и /mf reload). */
    public void refreshAll() {
        purgeRetired();
        for (FarmlandBlock farmland : new ArrayList<>(farmlands.values())) {
            ensureEntities(farmland, true);
        }
    }

    /** Убирает сущности пашен удалённых типов в загруженных чанках; остальные уберёт чистка «осиротевших» сущностей. */
    private void purgeRetired() {
        if (retired.isEmpty()) {
            return;
        }
        for (FarmlandBlock farmland : new ArrayList<>(retired)) {
            if (farmland.isLoaded() && farmland.entitiesLoaded()) {
                farmland.removeEntities(farmlandTag);
                retired.remove(farmland);
            }
        }
        // retired-записи в farmlands.yml больше не пишутся: файл перезаписывается без них
        save();
    }

    private static void hydrate(Block block) {
        BlockData data = block.getBlockData();
        if (data instanceof Farmland soil && soil.getMoisture() != soil.getMaximumMoisture()) {
            soil.setMoisture(soil.getMaximumMoisture());
            block.setBlockData(soil, false);
        }
    }

    /** Предмет пашни выбрасывается, если блок пропал сторонним способом (взрыв, поршень и т.п.). */
    private void checkAll() {
        for (FarmlandBlock farmland : new ArrayList<>(farmlands.values())) {
            if (!farmland.isLoaded()) {
                continue;
            }
            Block block = farmland.block();
            if (block == null) {
                continue;
            }
            if (block.getType() != Material.FARMLAND) {
                Location at = farmland.center();
                FarmlandDefinition def = definition(farmland);
                remove(farmland);
                if (at != null) {
                    at.getWorld().dropItemNaturally(at.add(0, 0.5, 0), item.create(def, 1));
                }
                continue;
            }
            hydrate(block);
            ensureEntities(farmland, false);
        }
    }

    /**
     * Сущности чанка подгрузились: на следующий тик удаляем «осиротевшие» сущности пашен
     * и пересвязываем пашни этого чанка (без дубликатов).
     */
    public void onEntitiesLoaded(Chunk chunk, List<Entity> entities) {
        List<Entity> tagged = new ArrayList<>();
        for (Entity e : entities) {
            if ((e instanceof ItemDisplay || e instanceof Interaction)
                    && e.getPersistentDataContainer().has(farmlandTag, PersistentDataType.STRING)) {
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
            Set<FarmlandBlock> inChunk = new HashSet<>();
            for (FarmlandBlock farmland : farmlands.values()) {
                FarmKey k = farmland.key();
                if (k.world().equals(world) && (k.x() >> 4) == cx && (k.z() >> 4) == cz) {
                    inChunk.add(farmland);
                }
            }
            for (FarmlandBlock farmland : inChunk) {
                ensureEntities(farmland, true);
            }
        });
    }

    // ---------- задачи ----------

    public void startTasks() {
        stopTasks();
        checkTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::checkAll,
                CHECK_INTERVAL, CHECK_INTERVAL);
    }

    public void stopTasks() {
        if (checkTask != null) {
            checkTask.cancel();
            checkTask = null;
        }
    }

    // ---------- сохранение ----------

    public void load() {
        farmlands.clear();
        retired.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        Set<String> removedTypes = new TreeSet<>();
        for (Map<?, ?> raw : yaml.getMapList("farmlands")) {
            try {
                String world = String.valueOf(raw.get("world"));
                int x = ((Number) raw.get("x")).intValue();
                int y = ((Number) raw.get("y")).intValue();
                int z = ((Number) raw.get("z")).intValue();
                String type = String.valueOf(raw.get("type"));
                FarmKey key = new FarmKey(world, x, y, z);
                FarmlandBlock block = new FarmlandBlock(key, type,
                        uuid(raw.get("display_uuid")), uuid(raw.get("interaction_uuid")));
                if (registry.get(type) == null) {
                    retired.add(block);
                    removedTypes.add(type);
                    continue;
                }
                farmlands.put(key, block);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Пропущена повреждённая запись в farmlands.yml: " + raw);
            }
        }
        plugin.getLogger().info("Загружено кастомных пашен: " + farmlands.size());
        if (!retired.isEmpty()) {
            plugin.getLogger().info("Пашен удалённых типов " + removedTypes + ": " + retired.size()
                    + " шт. — теперь это обычная ванильная пашня (модель убрана).");
        }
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
        for (FarmlandBlock farmland : farmlands.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("world", farmland.key().world());
            m.put("x", farmland.key().x());
            m.put("y", farmland.key().y());
            m.put("z", farmland.key().z());
            m.put("type", farmland.typeId());
            if (farmland.displayUuid() != null) {
                m.put("display_uuid", farmland.displayUuid().toString());
            }
            if (farmland.interactionUuid() != null) {
                m.put("interaction_uuid", farmland.interactionUuid().toString());
            }
            list.add(m);
        }
        yaml.set("farmlands", list);
        try {
            plugin.getDataFolder().mkdirs();
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Не удалось сохранить farmlands.yml: " + ex.getMessage());
        }
    }
}
