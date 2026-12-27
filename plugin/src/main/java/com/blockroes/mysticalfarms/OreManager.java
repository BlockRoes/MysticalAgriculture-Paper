package com.blockroes.mysticalfarms;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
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
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * Хранит инфериевую руду, восстанавливает ItemDisplay и пишет данные руд.
 * На диск уходят только изменённые чанки, запись идёт вне главного потока.
 */
public final class OreManager {

    private static final long CHECK_INTERVAL = 200L;
    private static final long SAVE_DELAY = 40L;

    private final MysticalFarmsPlugin plugin;
    private final CropRegistry crops;
    private final OreItem item;
    private final NamespacedKey oreTag;
    private final Map<FarmKey, OreNode> ores = new HashMap<>();
    private final Map<String, List<OreNode>> oresByChunk = new HashMap<>();
    private final Set<String> generatedChunks = new HashSet<>();
    private final Set<String> dirtyChunks = new HashSet<>();
    private final File legacyFile;
    private final File dataDir;
    private final File indexFile;
    private BukkitTask checkTask;
    private BukkitTask saveTask;
    private boolean indexDirty;
    private boolean writing;
    private boolean loadedFromLegacy;

    public OreManager(MysticalFarmsPlugin plugin, CropRegistry crops, OreItem item) {
        this.plugin = plugin;
        this.crops = crops;
        this.item = item;
        this.oreTag = new NamespacedKey(plugin, "ore_key");
        this.legacyFile = new File(plugin.getDataFolder(), "ores.yml");
        this.dataDir = new File(plugin.getDataFolder(), "ores-data");
        this.indexFile = new File(dataDir, "index.yml");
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
        indexDirty = true;
        markDirty();
    }

    public List<OreNode> inChunk(Chunk chunk) {
        List<OreNode> found = oresByChunk.get(chunkKey(chunk));
        return found == null ? new ArrayList<>() : new ArrayList<>(found);
    }

    public OreNode place(Block block, OreType type) {
        OreNode node = place(block, type, true);
        markChunkDirty(chunkKey(node.key()));
        return node;
    }

    /** Ставит руду без немедленной записи на диск — для пачки блоков при генерации чанка. */
    public OreNode place(Block block, OreType type, boolean refreshDisplay) {
        FarmKey key = FarmKey.of(block);
        OreNode old = ores.remove(key);
        if (old != null) {
            old.removeDisplay(oreTag);
            unindex(old);
        }
        OreNode.applyKeyBlock(block, type);
        OreNode node = new OreNode(key, type.id(), null);
        ores.put(key, node);
        index(node);
        if (refreshDisplay) {
            node.ensureDisplay(type, crops.models(), oreTag, true);
        }
        return node;
    }

    public void remove(OreNode node) {
        node.removeDisplay(oreTag);
        if (ores.remove(node.key()) != null) {
            unindex(node);
            markChunkDirty(chunkKey(node.key()));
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
            markChunkDirty(chunkKey(node.key()));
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
            List<OreNode> inChunk = oresByChunk.get(world + ":" + cx + ":" + cz);
            if (inChunk != null) {
                for (OreNode node : new ArrayList<>(inChunk)) {
                    ensureDisplay(node, true);
                }
            }
        });
    }

    public void startTasks() {
        stopTasks();
        checkTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::checkAll,
                CHECK_INTERVAL, CHECK_INTERVAL);
        if (loadedFromLegacy || indexDirty || !dirtyChunks.isEmpty()) {
            markDirty();
        }
    }

    public void stopTasks() {
        if (checkTask != null) {
            checkTask.cancel();
            checkTask = null;
        }
        if (saveTask != null) {
            saveTask.cancel();
            saveTask = null;
        }
    }

    private void checkAll() {
        for (World world : plugin.getServer().getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                List<OreNode> inChunk = oresByChunk.get(chunkKey(chunk));
                if (inChunk == null) {
                    continue;
                }
                for (OreNode node : new ArrayList<>(inChunk)) {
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
        }
    }

    public void load() {
        ores.clear();
        oresByChunk.clear();
        generatedChunks.clear();
        dirtyChunks.clear();
        indexDirty = false;
        loadedFromLegacy = false;
        if (indexFile.isFile()) {
            loadIncremental();
        } else if (legacyFile.isFile()) {
            loadLegacy();
            loadedFromLegacy = true;
            dirtyChunks.addAll(oresByChunk.keySet());
            indexDirty = true;
        }
        plugin.getLogger().info("Загружено кастомных руд и блоков: " + ores.size()
                + ", чанков с генерацией: " + generatedChunks.size());
    }

    private void loadLegacy() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(legacyFile);
        generatedChunks.addAll(yaml.getStringList("generated_chunks"));
        for (Map<?, ?> raw : yaml.getMapList("ores")) {
            readOre(raw);
        }
    }

    private void loadIncremental() {
        YamlConfiguration index = YamlConfiguration.loadConfiguration(indexFile);
        generatedChunks.addAll(index.getStringList("generated_chunks"));
        File[] worlds = dataDir.listFiles(File::isDirectory);
        if (worlds == null) {
            return;
        }
        for (File worldDir : worlds) {
            File[] files = worldDir.listFiles((dir, name) -> name.endsWith(".yml"));
            if (files == null) {
                continue;
            }
            for (File file : files) {
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
                for (Map<?, ?> raw : yaml.getMapList("ores")) {
                    readOre(raw);
                }
            }
        }
    }

    private void readOre(Map<?, ?> raw) {
        try {
            String world = String.valueOf(raw.get("world"));
            int x = ((Number) raw.get("x")).intValue();
            int y = ((Number) raw.get("y")).intValue();
            int z = ((Number) raw.get("z")).intValue();
            String type = String.valueOf(raw.get("type"));
            if (OreType.byId(type) == null) {
                plugin.getLogger().warning("Пропущена руда неизвестного типа: " + raw);
                return;
            }
            FarmKey key = new FarmKey(world, x, y, z);
            OreNode node = new OreNode(key, type, uuid(raw.get("display_uuid")));
            ores.put(key, node);
            index(node);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Пропущена повреждённая запись руды: " + raw);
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

    public void markDirty() {
        if (saveTask != null) {
            return;
        }
        saveTask = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            saveTask = null;
            flushAsync();
        }, SAVE_DELAY);
    }

    private void markChunkDirty(String chunkKey) {
        dirtyChunks.add(chunkKey);
        markDirty();
    }

    public void save() {
        if (saveTask != null) {
            saveTask.cancel();
            saveTask = null;
        }
        Snapshot snapshot = snapshotDirty(true);
        if (!writeSnapshot(snapshot)) {
            dirtyChunks.addAll(snapshot.chunkOres.keySet());
            indexDirty = true;
        }
    }

    private void flushAsync() {
        if (writing) {
            markDirty();
            return;
        }
        if (!indexDirty && dirtyChunks.isEmpty()) {
            return;
        }
        Snapshot snapshot = snapshotDirty(false);
        writing = true;
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean ok = writeSnapshot(snapshot);
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                writing = false;
                if (!ok) {
                    dirtyChunks.addAll(snapshot.chunkOres.keySet());
                    if (snapshot.generatedChunks != null) {
                        indexDirty = true;
                    }
                    if (snapshot.writeLegacyBackup) {
                        loadedFromLegacy = true;
                    }
                }
                if (indexDirty || !dirtyChunks.isEmpty()) {
                    markDirty();
                }
            });
        });
    }

    private Snapshot snapshotDirty(boolean all) {
        Set<String> chunks = new HashSet<>();
        if (all) {
            chunks.addAll(oresByChunk.keySet());
            chunks.addAll(dirtyChunks);
        } else {
            chunks.addAll(dirtyChunks);
        }
        dirtyChunks.removeAll(chunks);
        boolean writeIndex = all || indexDirty || loadedFromLegacy;
        indexDirty = false;
        Map<String, List<Map<String, Object>>> chunkOres = new LinkedHashMap<>();
        for (String chunkKey : chunks) {
            List<Map<String, Object>> list = new ArrayList<>();
            List<OreNode> nodes = oresByChunk.get(chunkKey);
            if (nodes != null) {
                for (OreNode node : nodes) {
                    list.add(toMap(node));
                }
            }
            chunkOres.put(chunkKey, list);
        }
        List<String> generated = writeIndex ? new ArrayList<>(generatedChunks) : null;
        boolean migrateLegacy = loadedFromLegacy;
        if (migrateLegacy) {
            loadedFromLegacy = false;
        }
        return new Snapshot(chunkOres, generated, migrateLegacy);
    }

    private boolean writeSnapshot(Snapshot snapshot) {
        try {
            plugin.getDataFolder().mkdirs();
            dataDir.mkdirs();
            for (Map.Entry<String, List<Map<String, Object>>> entry : snapshot.chunkOres.entrySet()) {
                writeChunkFile(entry.getKey(), entry.getValue());
            }
            if (snapshot.generatedChunks != null) {
                YamlConfiguration index = new YamlConfiguration();
                index.set("format", 2);
                index.set("generated_chunks", snapshot.generatedChunks);
                writeYaml(indexFile, index);
            }
            if (snapshot.writeLegacyBackup && legacyFile.isFile()) {
                File bak = new File(plugin.getDataFolder(), "ores.yml.bak");
                Files.copy(legacyFile.toPath(), bak.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException ex) {
            plugin.getLogger().severe("Не удалось сохранить данные руд: " + ex.getMessage());
            return false;
        }
    }

    private void writeChunkFile(String chunkKey, List<Map<String, Object>> oresInChunk) throws IOException {
        File file = chunkFile(chunkKey);
        if (oresInChunk.isEmpty()) {
            Files.deleteIfExists(file.toPath());
            return;
        }
        File parent = file.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("ores", oresInChunk);
        writeYaml(file, yaml);
    }

    private static void writeYaml(File target, YamlConfiguration yaml) throws IOException {
        File tmp = new File(target.getPath() + ".tmp");
        yaml.save(tmp);
        try {
            Files.move(tmp.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private File chunkFile(String chunkKey) {
        String[] parts = splitChunkKey(chunkKey);
        return new File(new File(dataDir, worldFolder(parts[0])), parts[1] + "_" + parts[2] + ".yml");
    }

    private static String[] splitChunkKey(String chunkKey) {
        int last = chunkKey.lastIndexOf(':');
        int prev = chunkKey.lastIndexOf(':', last - 1);
        String world = chunkKey.substring(0, prev);
        String cx = chunkKey.substring(prev + 1, last);
        String cz = chunkKey.substring(last + 1);
        return new String[] {world, cx, cz};
    }

    private static String worldFolder(String world) {
        return world.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private static Map<String, Object> toMap(OreNode node) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("world", node.key().world());
        m.put("x", node.key().x());
        m.put("y", node.key().y());
        m.put("z", node.key().z());
        m.put("type", node.typeId());
        if (node.displayUuid() != null) {
            m.put("display_uuid", node.displayUuid().toString());
        }
        return m;
    }

    private void index(OreNode node) {
        oresByChunk.computeIfAbsent(chunkKey(node.key()), key -> new ArrayList<>()).add(node);
    }

    private void unindex(OreNode node) {
        String key = chunkKey(node.key());
        List<OreNode> list = oresByChunk.get(key);
        if (list != null) {
            list.remove(node);
            if (list.isEmpty()) {
                oresByChunk.remove(key);
            }
        }
    }

    private static String chunkKey(FarmKey key) {
        return key.world() + ":" + (key.x() >> 4) + ":" + (key.z() >> 4);
    }

    private static String chunkKey(Chunk chunk) {
        return chunk.getWorld().getName() + ":" + chunk.getX() + ":" + chunk.getZ();
    }

    private record Snapshot(
            Map<String, List<Map<String, Object>>> chunkOres,
            List<String> generatedChunks,
            boolean writeLegacyBackup
    ) {
    }
}
