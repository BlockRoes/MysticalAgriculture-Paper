package com.blockroes.mysticalfarms;

import java.util.EnumSet;
import java.util.Random;
import java.util.Set;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Генерация руд и камня душ только в новых чанках.
 * Форма жилы приближена к ванильному OreFeature / SoulstoneFeature.
 */
public final class OreGenerator {

    private static final Set<Material> STONE_REPLACEABLES = EnumSet.of(
            Material.STONE, Material.GRANITE, Material.DIORITE, Material.ANDESITE, Material.TUFF);
    private static final Set<Material> DEEPSLATE_REPLACEABLES = EnumSet.of(
            Material.DEEPSLATE, Material.TUFF);
    /** В 1.21 глубинный сланец занимает слой ниже Y 0. */
    private static final int DEEPSLATE_MAX_Y = -1;

    private final OreManager ores;
    private boolean inferiumOverworld;
    private boolean inferiumNether;
    private int inferiumOverworldCount;
    private int inferiumOverworldSize;
    private int inferiumOverworldMinY;
    private int inferiumOverworldMaxY;
    private int inferiumNetherCount;
    private int inferiumNetherSize;
    private int inferiumNetherMinY;
    private int inferiumNetherMaxY;
    private boolean inferiumEnd;
    private int inferiumEndCount;
    private int inferiumEndSize;
    private int inferiumEndMinY;
    private int inferiumEndMaxY;
    private boolean prosperityOverworld;
    private boolean prosperityNether;
    private boolean prosperityEnd;
    private int prosperityCount;
    private int prosperitySize;
    private int prosperityOverworldMinY;
    private int prosperityOverworldMaxY;
    private int prosperityNetherMinY;
    private int prosperityNetherMaxY;
    private int prosperityEndMinY;
    private int prosperityEndMaxY;
    private boolean soulstone;
    private int soulstoneCount;
    private int soulstoneSize;
    private int soulstoneMinY;
    private int soulstoneMaxY;
    private double souliumChance;

    public OreGenerator(OreManager ores, FileConfiguration config) {
        this.ores = ores;
        load(config);
    }

    public void load(FileConfiguration config) {
        inferiumOverworld = config.getBoolean("inferium_ore.generate_overworld", true);
        inferiumNether = config.getBoolean("inferium_ore.generate_nether", true);
        inferiumOverworldCount = Math.max(0, config.getInt("inferium_ore.overworld_count", 16));
        inferiumOverworldSize = Math.max(1, config.getInt("inferium_ore.overworld_size", 8));
        inferiumOverworldMinY = config.getInt("inferium_ore.overworld_min_y", -32);
        inferiumOverworldMaxY = config.getInt("inferium_ore.overworld_max_y", 64);
        inferiumNetherCount = Math.max(0, config.getInt("inferium_ore.nether_count", 16));
        inferiumNetherSize = Math.max(1, config.getInt("inferium_ore.nether_size", 8));
        inferiumNetherMinY = config.getInt("inferium_ore.nether_min_y", 10);
        inferiumNetherMaxY = config.getInt("inferium_ore.nether_max_y", 100);
        inferiumEnd = config.getBoolean("inferium_ore.generate_end", true);
        inferiumEndCount = Math.max(0, config.getInt("inferium_ore.end_count", 16));
        inferiumEndSize = Math.max(1, config.getInt("inferium_ore.end_size", 8));
        inferiumEndMinY = config.getInt("inferium_ore.end_min_y", 10);
        inferiumEndMaxY = config.getInt("inferium_ore.end_max_y", 100);

        prosperityOverworld = config.getBoolean("prosperity_ore.generate_overworld", true);
        prosperityNether = config.getBoolean("prosperity_ore.generate_nether", true);
        prosperityEnd = config.getBoolean("prosperity_ore.generate_end", true);
        prosperityCount = Math.max(0, config.getInt("prosperity_ore.count", 12));
        prosperitySize = Math.max(1, config.getInt("prosperity_ore.size", 8));
        prosperityOverworldMinY = config.getInt("prosperity_ore.overworld_min_y", -60);
        prosperityOverworldMaxY = config.getInt("prosperity_ore.overworld_max_y", 24);
        prosperityNetherMinY = config.getInt("prosperity_ore.nether_min_y", 10);
        prosperityNetherMaxY = config.getInt("prosperity_ore.nether_max_y", 100);
        prosperityEndMinY = config.getInt("prosperity_ore.end_min_y", 10);
        prosperityEndMaxY = config.getInt("prosperity_ore.end_max_y", 100);

        soulstone = config.getBoolean("soulstone.generate", true);
        soulstoneCount = Math.max(0, config.getInt("soulstone.count", 4));
        soulstoneSize = Math.max(1, config.getInt("soulstone.size", 64));
        soulstoneMinY = config.getInt("soulstone.min_y", 0);
        soulstoneMaxY = config.getInt("soulstone.max_y", 128);
        souliumChance = Math.max(0.0, Math.min(1.0, config.getDouble("soulstone.soulium_chance", 0.05)));
    }

    public int generate(Chunk chunk) {
        World.Environment env = chunk.getWorld().getEnvironment();
        int placed = 0;
        if (env == World.Environment.NORMAL) {
            if (inferiumOverworld) {
                placed += generateVeins(chunk, inferiumOverworldCount, inferiumOverworldSize,
                        inferiumOverworldMinY, inferiumOverworldMaxY, VeinKind.INFERIUM, 0x1F3E9A77B5C4D21L);
            }
            if (prosperityOverworld) {
                placed += generateVeins(chunk, prosperityCount, prosperitySize,
                        prosperityOverworldMinY, prosperityOverworldMaxY, VeinKind.PROSPERITY, 0x51A0C0FFEEL);
            }
        } else if (env == World.Environment.NETHER) {
            if (inferiumNether) {
                placed += generateVeins(chunk, inferiumNetherCount, inferiumNetherSize,
                        inferiumNetherMinY, inferiumNetherMaxY, VeinKind.INFERIUM, 0x1F3E9A77B5C4D21L);
            }
            if (prosperityNether) {
                placed += generateVeins(chunk, prosperityCount, prosperitySize,
                        prosperityNetherMinY, prosperityNetherMaxY, VeinKind.PROSPERITY, 0x51A0C0FFEEL);
            }
            if (soulstone) {
                placed += generateVeins(chunk, soulstoneCount, soulstoneSize,
                        soulstoneMinY, soulstoneMaxY, VeinKind.SOULSTONE, 0x50A1570EEL);
            }
        } else if (env == World.Environment.THE_END) {
            if (inferiumEnd) {
                placed += generateVeins(chunk, inferiumEndCount, inferiumEndSize,
                        inferiumEndMinY, inferiumEndMaxY, VeinKind.INFERIUM, 0x3E4D1F1A77B5C4D2L);
            }
            if (prosperityEnd) {
                placed += generateVeins(chunk, prosperityCount, prosperitySize,
                        prosperityEndMinY, prosperityEndMaxY, VeinKind.PROSPERITY, 0x51A0C0FFEEL);
            }
        }
        return placed;
    }

    private int generateVeins(Chunk chunk, int count, int size, int minY, int maxY, VeinKind kind, long salt) {
        World world = chunk.getWorld();
        int worldMin = world.getMinHeight();
        int worldMax = world.getMaxHeight() - 1;
        int lo = Math.max(worldMin, Math.min(minY, maxY));
        int hi = Math.min(worldMax, Math.max(minY, maxY));
        if (hi < lo || count <= 0) {
            return 0;
        }
        Random random = new Random(chunkRandomSeed(chunk, salt));
        int placed = 0;
        for (int i = 0; i < count; i++) {
            int x = (chunk.getX() << 4) + random.nextInt(16);
            int z = (chunk.getZ() << 4) + random.nextInt(16);
            int y = lo + random.nextInt(hi - lo + 1);
            placed += placeVein(chunk, random, size, x, y, z, kind);
        }
        return placed;
    }

    private int placeVein(Chunk chunk, Random random, int size, int originX, int originY, int originZ, VeinKind kind) {
        float angle = random.nextFloat() * (float) Math.PI;
        double spread = size / 8.0;
        double x1 = originX + Math.sin(angle) * spread;
        double x2 = originX - Math.sin(angle) * spread;
        double z1 = originZ + Math.cos(angle) * spread;
        double z2 = originZ - Math.cos(angle) * spread;
        double y1 = originY + random.nextInt(3) - 1;
        double y2 = originY + random.nextInt(3) - 1;
        int placed = 0;
        for (int i = 0; i < size; i++) {
            float t = size == 1 ? 0f : (float) i / (float) (size - 1);
            double cx = x1 + (x2 - x1) * t;
            double cy = y1 + (y2 - y1) * t;
            double cz = z1 + (z2 - z1) * t;
            double radius = ((Math.sin(Math.PI * t) + 1.0) * random.nextDouble() * size / 16.0 + 1.0) / 2.0;
            int minX = (int) Math.floor(cx - radius);
            int maxX = (int) Math.floor(cx + radius);
            int minY = (int) Math.floor(cy - radius);
            int maxY = (int) Math.floor(cy + radius);
            int minZ = (int) Math.floor(cz - radius);
            int maxZ = (int) Math.floor(cz + radius);
            for (int x = minX; x <= maxX; x++) {
                double dx = (x + 0.5 - cx) / radius;
                if (dx * dx >= 1.0) {
                    continue;
                }
                for (int y = minY; y <= maxY; y++) {
                    double dy = (y + 0.5 - cy) / radius;
                    if (dx * dx + dy * dy >= 1.0) {
                        continue;
                    }
                    for (int z = minZ; z <= maxZ; z++) {
                        double dz = (z + 0.5 - cz) / radius;
                        if (dx * dx + dy * dy + dz * dz >= 1.0) {
                            continue;
                        }
                        if ((x >> 4) != chunk.getX() || (z >> 4) != chunk.getZ()) {
                            continue;
                        }
                        if (y < chunk.getWorld().getMinHeight() || y >= chunk.getWorld().getMaxHeight()) {
                            continue;
                        }
                        Block block = chunk.getBlock(x & 15, y, z & 15);
                        if (ores.get(block) != null) {
                            continue;
                        }
                        OreType type = replacementType(block.getType(), y, chunk.getWorld().getEnvironment(), kind, random);
                        if (type == null) {
                            continue;
                        }
                        ores.place(block, type, false);
                        placed++;
                    }
                }
            }
        }
        return placed;
    }

    private OreType replacementType(Material material, int y, World.Environment env, VeinKind kind, Random random) {
        return switch (kind) {
            case INFERIUM -> inferiumReplacement(material, y, env);
            case PROSPERITY -> prosperityReplacement(material, env);
            case SOULSTONE -> soulstoneReplacement(material, random);
        };
    }

    private static OreType inferiumReplacement(Material material, int y, World.Environment env) {
        if (env == World.Environment.NETHER) {
            return material == Material.NETHERRACK ? OreType.NETHER_INFERIUM : null;
        }
        if (env == World.Environment.THE_END) {
            return material == Material.END_STONE ? OreType.END_INFERIUM : null;
        }
        boolean replaceable = STONE_REPLACEABLES.contains(material) || DEEPSLATE_REPLACEABLES.contains(material);
        if (!replaceable) {
            return null;
        }
        return y <= DEEPSLATE_MAX_Y ? OreType.DEEPSLATE_INFERIUM : OreType.INFERIUM;
    }

    private static OreType prosperityReplacement(Material material, World.Environment env) {
        if (env == World.Environment.NETHER) {
            return material == Material.NETHERRACK ? OreType.NETHER_PROSPERITY : null;
        }
        if (env == World.Environment.THE_END) {
            return material == Material.END_STONE ? OreType.END_PROSPERITY : null;
        }
        if (DEEPSLATE_REPLACEABLES.contains(material) || STONE_REPLACEABLES.contains(material)) {
            return OreType.PROSPERITY;
        }
        return null;
    }

    private OreType soulstoneReplacement(Material material, Random random) {
        if (material != Material.NETHERRACK) {
            return null;
        }
        return random.nextDouble() < souliumChance ? OreType.SOULIUM : OreType.SOULSTONE;
    }

    private static long chunkRandomSeed(Chunk chunk, long salt) {
        long seed = chunk.getWorld().getSeed();
        seed ^= (long) chunk.getX() * 341873128712L;
        seed ^= (long) chunk.getZ() * 132897987541L;
        seed ^= salt;
        return seed;
    }

    private enum VeinKind {
        INFERIUM,
        PROSPERITY,
        SOULSTONE
    }
}
