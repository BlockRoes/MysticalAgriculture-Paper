package com.blockroes.mysticalfarms;

import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Orientable;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Установленная или сгенерированная руда, камень душ или сулиум:
 * ванильный ключевой блок + ItemDisplay. Interaction не ставится, чтобы блок
 * добывался с обычной твёрдостью ключевого блока.
 */
public final class OreNode {

    private static final float SCALE = 1.002f;

    private final FarmKey key;
    private final String typeId;
    private UUID displayUuid;

    public OreNode(FarmKey key, String typeId, UUID displayUuid) {
        this.key = key;
        this.typeId = typeId;
        this.displayUuid = displayUuid;
    }

    public FarmKey key() {
        return key;
    }

    public String typeId() {
        return typeId;
    }

    public UUID displayUuid() {
        return displayUuid;
    }

    public World world() {
        return Bukkit.getWorld(key.world());
    }

    public boolean isLoaded() {
        World world = world();
        return world != null && world.isChunkLoaded(key.x() >> 4, key.z() >> 4);
    }

    public boolean entitiesLoaded() {
        World world = world();
        int cx = key.x() >> 4;
        int cz = key.z() >> 4;
        return world != null && world.isChunkLoaded(cx, cz) && world.getChunkAt(cx, cz).isEntitiesLoaded();
    }

    public Block block() {
        return isLoaded() ? world().getBlockAt(key.x(), key.y(), key.z()) : null;
    }

    public Location center() {
        World world = world();
        return world == null ? null : new Location(world, key.x() + 0.5, key.y() + 0.5, key.z() + 0.5);
    }

    public ItemDisplay display() {
        Entity e = displayUuid == null ? null : Bukkit.getEntity(displayUuid);
        return e instanceof ItemDisplay d && d.isValid() ? d : null;
    }

    /** Ставит ключевой блок типа. Для глубинного сланца дополнительно задаёт ось. */
    public static void applyKeyBlock(Block block, OreType type) {
        block.setType(type.keyBlock(), false);
        if (type.axis() != null && block.getBlockData() instanceof Orientable orientable) {
            orientable.setAxis(type.axis());
            block.setBlockData(orientable, false);
        }
    }

    public boolean ensureDisplay(OreType type, ModelSettings models, NamespacedKey tag, boolean deepScan) {
        if (!entitiesLoaded()) {
            return false;
        }
        World world = world();
        Location center = center();
        String id = key.id();
        ItemDisplay display = display();

        if (deepScan || display == null) {
            for (Entity e : world.getNearbyEntities(center, 0.75, 0.75, 0.75)) {
                if (!(e instanceof ItemDisplay d)) {
                    continue;
                }
                if (!id.equals(d.getPersistentDataContainer().get(tag, PersistentDataType.STRING))) {
                    continue;
                }
                if (display == null) {
                    display = d;
                } else if (!d.getUniqueId().equals(display.getUniqueId())) {
                    d.remove();
                }
            }
        }

        ItemStack visual = visualItem(type, models);
        if (display == null) {
            display = world.spawn(center, ItemDisplay.class, d -> {
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                d.setTransformation(new Transformation(new Vector3f(0f, 0f, 0f), new AxisAngle4f(),
                        new Vector3f(SCALE, SCALE, SCALE), new AxisAngle4f()));
                d.setPersistent(true);
                d.getPersistentDataContainer().set(tag, PersistentDataType.STRING, id);
                d.setItemStack(visual);
            });
        } else if (!visual.equals(display.getItemStack())) {
            display.setItemStack(visual);
        }
        applyBrightness(display);

        boolean changed = !display.getUniqueId().equals(displayUuid);
        displayUuid = display.getUniqueId();
        return changed;
    }

    private void applyBrightness(ItemDisplay display) {
        Block block = block();
        if (block == null) {
            return;
        }
        int blockLight = 0;
        int skyLight = 0;
        for (BlockFace face : new BlockFace[] {
            BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST
        }) {
            Block rel = block.getRelative(face);
            blockLight = Math.max(blockLight, rel.getLightFromBlocks());
            skyLight = Math.max(skyLight, rel.getLightFromSky());
        }
        display.setBrightness(new Display.Brightness(blockLight, skyLight));
    }

    public void removeDisplay(NamespacedKey tag) {
        ItemDisplay display = display();
        if (display != null) {
            display.remove();
        }
        if (entitiesLoaded()) {
            String id = key.id();
            for (Entity e : world().getNearbyEntities(center(), 0.75, 0.75, 0.75)) {
                if (e instanceof ItemDisplay
                        && id.equals(e.getPersistentDataContainer().get(tag, PersistentDataType.STRING))) {
                    e.remove();
                }
            }
        }
        displayUuid = null;
    }

    public static ItemStack visualItem(OreType type, ModelSettings models) {
        ItemStack stack = new ItemStack(models.displayMaterial());
        ItemMeta meta = stack.getItemMeta();
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(type.modelKey()));
        Float numeric = models.numeric(type.modelKey());
        cmd.setFloats(numeric == null ? List.of() : List.of(numeric));
        meta.setCustomModelDataComponent(cmd);
        stack.setItemMeta(meta);
        return stack;
    }
}
