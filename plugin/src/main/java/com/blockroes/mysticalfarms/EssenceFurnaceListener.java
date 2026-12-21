package com.blockroes.mysticalfarms;

import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Furnace;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.FurnaceStartSmeltEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Обработка установки, 3D-оверлея {@link ItemDisplay}, ускорения плавки, расхода топлива и дропа тировых печей.
 * Тир печи сохраняется в PDC {@link Furnace}, а поверх ванильного блока печи спавнится
 * не сталкивающийся {@link ItemDisplay} (масштаб 1.002, {@link ItemDisplay.ItemDisplayTransform#NONE}),
 * чтобы установленная печь в мире отображалась с кастомной текстурой своего тира.
 */
public final class EssenceFurnaceListener implements Listener {

    private static final float OVERLAY_SCALE = 1.002f;
    private static final BlockFace[] ADJACENT = {
        BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST
    };

    private final Plugin plugin;
    private final EssenceFurnaceItems items;
    private final NamespacedKey displayBlockKey;
    private final NamespacedKey displayUuidKey;

    public EssenceFurnaceListener(Plugin plugin, EssenceFurnaceItems items) {
        this.plugin = plugin;
        this.items = items;
        this.displayBlockKey = new NamespacedKey(plugin, "furnace_display_key");
        this.displayUuidKey = new NamespacedKey(plugin, "furnace_display_uuid");
    }

    private EssenceFurnaceItems.Def furnaceDef(BlockState state) {
        if (!(state instanceof Furnace furnace)) {
            return null;
        }
        String tier = furnace.getPersistentDataContainer().get(items.furnaceTierKey(), PersistentDataType.STRING);
        return tier == null ? null : items.get(tier);
    }

    private static String blockId(Block block) {
        return block.getWorld().getName() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private static float facingToYaw(BlockFace face) {
        return switch (face) {
            case SOUTH -> 0f;
            case WEST -> 90f;
            case NORTH -> 180f;
            case EAST -> -90f;
            default -> 0f;
        };
    }

    private static ItemStack visualItem(EssenceFurnaceItems.Def def) {
        ItemStack stack = new ItemStack(Material.FURNACE, 1);
        ItemMeta meta = stack.getItemMeta();
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(def.id()));
        meta.setCustomModelDataComponent(cmd);
        stack.setItemMeta(meta);
        return stack;
    }

    private static void applyAdjacentBrightness(ItemDisplay display, Block block) {
        int maxBlock = 0;
        int maxSky = 0;
        for (BlockFace face : ADJACENT) {
            Block rel = block.getRelative(face);
            maxBlock = Math.max(maxBlock, rel.getLightFromBlocks());
            maxSky = Math.max(maxSky, rel.getLightFromSky());
        }
        display.setBrightness(new Display.Brightness(maxBlock, maxSky));
    }

    /** Гарантирует наличие одного ItemDisplay-оверлея с правильной ориентацией и текстурой для печи. */
    public void ensureDisplay(Furnace furnace) {
        EssenceFurnaceItems.Def def = furnaceDef(furnace);
        if (def == null) {
            return;
        }
        Block block = furnace.getBlock();
        World world = block.getWorld();
        if (!world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                || !block.getChunk().isEntitiesLoaded()) {
            return;
        }

        String id = blockId(block);
        PersistentDataContainer tilePdc = furnace.getPersistentDataContainer();
        String savedUuid = tilePdc.get(displayUuidKey, PersistentDataType.STRING);
        ItemDisplay display = null;
        if (savedUuid != null) {
            try {
                Entity e = Bukkit.getEntity(UUID.fromString(savedUuid));
                if (e instanceof ItemDisplay d && d.isValid()) {
                    display = d;
                }
            } catch (IllegalArgumentException ignored) {
                // ignore malformed UUID
            }
        }

        Location center = block.getLocation().add(0.5, 0.5, 0.5);
        for (Entity e : world.getNearbyEntities(center, 0.75, 0.75, 0.75)) {
            if (!(e instanceof ItemDisplay d)) {
                continue;
            }
            if (!id.equals(d.getPersistentDataContainer().get(displayBlockKey, PersistentDataType.STRING))) {
                continue;
            }
            if (display == null) {
                display = d;
            } else if (!d.getUniqueId().equals(display.getUniqueId())) {
                d.remove();
            }
        }

        BlockFace facing = block.getBlockData() instanceof Directional dir ? dir.getFacing() : BlockFace.SOUTH;
        float yaw = facingToYaw(facing);
        ItemStack visual = visualItem(def);

        if (display == null) {
            Location spawnLoc = new Location(world, block.getX() + 0.5, block.getY() + 0.5, block.getZ() + 0.5, yaw, 0f);
            display = world.spawn(spawnLoc, ItemDisplay.class, d -> {
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new AxisAngle4f(),
                        new Vector3f(OVERLAY_SCALE, OVERLAY_SCALE, OVERLAY_SCALE),
                        new AxisAngle4f()));
                d.setPersistent(true);
                d.getPersistentDataContainer().set(displayBlockKey, PersistentDataType.STRING, id);
                d.setItemStack(visual);
            });
        } else {
            if (!visual.equals(display.getItemStack())) {
                display.setItemStack(visual);
            }
            if (Math.abs(display.getLocation().getYaw() - yaw) > 0.5f) {
                display.setRotation(yaw, 0f);
            }
        }
        applyAdjacentBrightness(display, block);

        String currentUuid = display.getUniqueId().toString();
        if (!currentUuid.equals(savedUuid)) {
            tilePdc.set(displayUuidKey, PersistentDataType.STRING, currentUuid);
            furnace.update(true, false);
        }
    }

    /** Удаляет ItemDisplay-оверлей печи (по UUID из TileState и по PDC-тегу координат). */
    public void removeDisplay(Block block, BlockState state) {
        if (state instanceof Furnace furnace) {
            String savedUuid = furnace.getPersistentDataContainer().get(displayUuidKey, PersistentDataType.STRING);
            if (savedUuid != null) {
                try {
                    Entity e = Bukkit.getEntity(UUID.fromString(savedUuid));
                    if (e instanceof ItemDisplay d && d.isValid()) {
                        d.remove();
                    }
                } catch (IllegalArgumentException ignored) {
                    // ignore
                }
            }
        }
        World world = block.getWorld();
        if (world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4) && block.getChunk().isEntitiesLoaded()) {
            String id = blockId(block);
            Location center = block.getLocation().add(0.5, 0.5, 0.5);
            for (Entity e : world.getNearbyEntities(center, 0.75, 0.75, 0.75)) {
                if (e instanceof ItemDisplay d
                        && id.equals(d.getPersistentDataContainer().get(displayBlockKey, PersistentDataType.STRING))) {
                    d.remove();
                }
            }
        }
    }

    /** Сканирует все загруженные чанки и восстанавливает ItemDisplay у уже установленных тировых печей. */
    public void syncLoadedChunks() {
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                syncChunk(chunk);
            }
        }
    }

    private void syncChunk(Chunk chunk) {
        if (!chunk.isLoaded() || !chunk.isEntitiesLoaded()) {
            return;
        }
        for (BlockState tile : chunk.getTileEntities()) {
            if (tile instanceof Furnace furnace && furnaceDef(furnace) != null) {
                ensureDisplay(furnace);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        Chunk chunk = event.getChunk();
        Bukkit.getScheduler().runTaskLater(plugin, () -> syncChunk(chunk), 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        String tier = items.tierId(event.getItemInHand());
        if (tier == null) {
            return;
        }
        EssenceFurnaceItems.Def def = items.get(tier);
        if (def == null) {
            return;
        }
        BlockState state = event.getBlockPlaced().getState();
        if (!(state instanceof Furnace furnace)) {
            return;
        }
        furnace.getPersistentDataContainer().set(items.furnaceTierKey(), PersistentDataType.STRING, def.tier());
        furnace.customName(Component.text(def.displayName(), TextColor.color(def.color())));
        furnace.update(true, false);
        ensureDisplay(furnace);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (block.getType() != Material.FURNACE) {
            return;
        }
        BlockState state = block.getState();
        if (furnaceDef(state) != null) {
            removeDisplay(block, state);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onStartSmelt(FurnaceStartSmeltEvent event) {
        BlockState state = event.getBlock().getState();
        EssenceFurnaceItems.Def def = furnaceDef(state);
        if (def == null) {
            return;
        }
        int scaled = Math.max(1, (int) Math.round(event.getTotalCookTime() * def.cookTimeMultiplier()));
        event.setTotalCookTime(scaled);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(FurnaceBurnEvent event) {
        BlockState state = event.getBlock().getState();
        EssenceFurnaceItems.Def def = furnaceDef(state);
        if (def == null) {
            return;
        }
        int scaled = Math.max(1, (int) Math.round(event.getBurnTime() * def.burnTimeMultiplier()));
        event.setBurnTime(scaled);
        if (state instanceof Furnace furnace) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (furnace.getBlock().getState() instanceof Furnace live && furnaceDef(live) != null) {
                    ensureDisplay(live);
                }
            });
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        EssenceFurnaceItems.Def def = furnaceDef(event.getBlockState());
        if (def == null) {
            return;
        }
        for (Item itemEntity : event.getItems()) {
            ItemStack drop = itemEntity.getItemStack();
            if (drop.getType() == Material.FURNACE && items.tierId(drop) == null) {
                itemEntity.setItemStack(items.create(def.tier(), drop.getAmount()));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        handleExplosion(event.blockList().iterator());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        handleExplosion(event.blockList().iterator());
    }

    private void handleExplosion(Iterator<Block> it) {
        while (it.hasNext()) {
            Block block = it.next();
            if (block.getType() != Material.FURNACE) {
                continue;
            }
            BlockState state = block.getState();
            EssenceFurnaceItems.Def def = furnaceDef(state);
            if (def == null) {
                continue;
            }
            it.remove();
            removeDisplay(block, state);
            Furnace furnace = (Furnace) state;
            FurnaceInventory inv = furnace.getInventory();
            for (ItemStack content : new ItemStack[] {inv.getSmelting(), inv.getFuel(), inv.getResult()}) {
                if (content != null && !content.getType().isAir() && content.getAmount() > 0) {
                    block.getWorld().dropItemNaturally(block.getLocation(), content.clone());
                }
            }
            inv.clear();
            block.setType(Material.AIR);
            block.getWorld().dropItemNaturally(block.getLocation(), items.create(def.tier(), 1));
        }
    }
}
