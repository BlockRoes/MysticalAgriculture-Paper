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
import java.util.UUID;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * Хранит инфериевую руду, восстанавливает ItemDisplay и пишет ores.yml.
 */
public final class OreManager {

    private static final long CHECK_INTERVAL = 200L;

    private final MysticalFarmsPlugin plugin;
    private final CropRegistry crops;
    private final OreItem item;
    private final NamespacedKey oreTag;
    private final Map<FarmKey, OreNode> ores = new HashMap<>();
    private final Set<String> generatedChunks = new HashSet<>();
    private final File file;
    private BukkitTask checkTask;

    public OreManager(MysticalFarmsPlugin plugin, CropRegistry crops, OreItem item) {
        this.plugin = plugin;
        this.crops = crops;
        this.item = item;
        this.oreTag = new NamespacedKey(plugin, "ore_key");
        this.file = new File(plugin.getDataFolder(), "ores.yml");
    }

    public int size() {
        return ores.size();
    }

    public NamespacedKey oreTag() {
        return oreTag;
    }

    public OreNode get(Block block) {
        return ores.get(FarmKey.of(block));
    }

    public OreNode getByEntity(Entity entity) {
        if (entity == null) {
            return null;
        }
        String id = entity.getPersistentDataContainer().get(oreTag, PersistentDataType.STRING);
        FarmKey key = FarmKey.parse(id);
        return key == null ? null : ores.get(key);
    }

    public OreType typeOf(OreNode node) {
        return node == null ? null : OreType.byId(node.typeId());
    }

    public boolean isGenerated(Chunk chunk) {
        return generatedChunks.contains(chunkKey(chunk));
    }

    public void markGenerated(Chunk chunk) {
        generatedChunks.add(chunkKey(chunk));
    }

    public List<OreNode> inChunk(Chunk chunk) {
        List<OreNode> list = new ArrayList<>();
        String world = chunk.getWorld().getName();
        int cx = chunk.getX();
        int cz = chunk.getZ();
        for (OreNode node : ores.values()) {
            FarmKey k = node.key();
            if (k.world().equals(world) && (k.x() >> 4) == cx && (k.z() >> 4) == cz) {
                list.add(node);
            }
        }
        return list;
    }

    public OreNode place(Block block, OreType type) {
        OreNode node = place(block, type, true);
        save();
        return node;
    }

    /** Ставит руду без немедленной записи на диск — для пачки блоков при генерации чанка. */
    public OreNode place(Block block, OreType type, boolean refreshDisplay) {
        FarmKey key = FarmKey.of(block);
        OreNode old = ores.remove(key);
        if (old != null) {
            old.removeDisplay(oreTag);
        }
        OreNode.applyKeyBlock(block, type);
        OreNode node = new OreNode(key, type.id(), null);
        ores.put(key, node);
        if (refreshDisplay) {
            node.ensureDisplay(type, crops.models(), oreTag, true);
        }
        return node;
    }

    public void remove(OreNode node) {
        node.removeDisplay(oreTag);
        if (ores.remove(node.key()) != null) {
            save();
        }
    }

    public void ensureDisplay(OreNode node, boolean deepScan) {
        if (!node.isLoaded()) {
            return;
        }
        OreType type = typeOf(node);
        if (type == null) {
            return;
        }
        Block block = node.block();
        if (block != null && block.getType() == type.keyBlock()) {
            OreNode.applyKeyBlock(block, type);
        }
        if (node.ensureDisplay(type, crops.models(), oreTag, deepScan)) {
            save();
        }
    }

    public void refreshAll() {
        for (OreNode node : new ArrayList<>(ores.values())) {
            ensureDisplay(node, true);
        }
    }

    public void onEntitiesLoaded(Chunk chunk, List<Entity> entities) {
        List<Entity> tagged = new ArrayList<>();
        for (Entity e : entities) {
            if (e instanceof ItemDisplay
                    && e.getPersistentDataContainer().has(oreTag, PersistentDataType.STRING)) {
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
            for (OreNode node : new ArrayList<>(ores.values())) {
                FarmKey k = node.key();
                if (k.world().equals(world) && (k.x() >> 4) == cx && (k.z() >> 4) == cz) {
                    ensureDisplay(node, true);
                }
            }
        });
    }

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

    private void checkAll() {
        for (OreNode node : new ArrayList<>(ores.values())) {
            if (!node.isLoaded()) {
                continue;
            }
            Block block = node.block();
            if (block == null) {
                continue;
            }
            OreType expected = typeOf(node);
            if (expected == null || block.getType() != expected.keyBlock()) {
                Location at = node.center();
                OreType type = typeOf(node);
                remove(node);
                if (at != null && type != null) {
                    at.getWorld().dropItemNaturally(at, item.create(type, 1));
                }
                continue;
            }
            ensureDisplay(node, false);
        }
    }

    public void load() {
        ores.clear();
        generatedChunks.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        generatedChunks.addAll(yaml.getStringList("generated_chunks"));
        for (Map<?, ?> raw : yaml.getMapList("ores")) {
            try {
                String world = String.valueOf(raw.get("world"));
                int x = ((Number) raw.get("x")).intValue();
                int y = ((Number) raw.get("y")).intValue();
                int z = ((Number) raw.get("z")).intValue();
                String type = String.valueOf(raw.get("type"));
                if (OreType.byId(type) == null) {
                    plugin.getLogger().warning("Пропущена руда неизвестного типа в ores.yml: " + raw);
                    continue;
                }
                FarmKey key = new FarmKey(world, x, y, z);
                ores.put(key, new OreNode(key, type, uuid(raw.get("display_uuid"))));
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Пропущена повреждённая запись в ores.yml: " + raw);
            }
        }
        plugin.getLogger().info("Загружено кастомных руд и блоков: " + ores.size()
                + ", чанков с генерацией: " + generatedChunks.size());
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
        yaml.set("generated_chunks", new ArrayList<>(generatedChunks));
        List<Map<String, Object>> list = new ArrayList<>();
        for (OreNode node : ores.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("world", node.key().world());
            m.put("x", node.key().x());
            m.put("y", node.key().y());
            m.put("z", node.key().z());
            m.put("type", node.typeId());
            if (node.displayUuid() != null) {
                m.put("display_uuid", node.displayUuid().toString());
            }
            list.add(m);
        }
        yaml.set("ores", list);
        try {
            plugin.getDataFolder().mkdirs();
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Не удалось сохранить ores.yml: " + ex.getMessage());
        }
    }

    private static String chunkKey(Chunk chunk) {
        return chunk.getWorld().getName() + ":" + chunk.getX() + ":" + chunk.getZ();
    }
}
