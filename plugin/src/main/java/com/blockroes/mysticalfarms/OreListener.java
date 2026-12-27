package com.blockroes.mysticalfarms;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Установка, добыча, взрывы и генерация кастомных руд, камня душ и сулиума.
 * При добыче выпадает сам предмет этого блока, а не ванильный ключевой блок.
 */
public final class OreListener implements Listener {

    private final MysticalFarmsPlugin plugin;
    private final OreManager ores;
    private final OreItem oreItem;
    private final OreGenerator generator;
    private final Queue<Chunk> pending = new ArrayDeque<>();
    private final Queue<OreNode> pendingDisplays = new ArrayDeque<>();

    public OreListener(MysticalFarmsPlugin plugin, OreManager ores, OreItem oreItem, OreGenerator generator) {
        this.plugin = plugin;
        this.ores = ores;
        this.oreItem = oreItem;
        this.generator = generator;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) {
            return;
        }
        ItemStack item = e.getItem();
        String oreId = oreItem.oreId(item);
        if (oreId == null) {
            return;
        }
        OreType type = OreType.byId(oreId);
        Block clicked = e.getClickedBlock();
        if (type == null || clicked == null) {
            return;
        }
        boolean denied = e.useInteractedBlock() == Event.Result.DENY;
        e.setCancelled(true);
        Player player = e.getPlayer();
        if (denied || player.getGameMode() == GameMode.ADVENTURE) {
            return;
        }
        Block target = clicked.isReplaceable() && !clicked.isLiquid()
                ? clicked : clicked.getRelative(e.getBlockFace());
        boolean free = target.isEmpty() || (target.isReplaceable() && !target.isLiquid());
        if (!free || ores.get(target) != null) {
            return;
        }
        ores.place(target, type);
        if (player.getGameMode() != GameMode.CREATIVE) {
            item.setAmount(item.getAmount() - 1);
        }
        target.getWorld().playSound(target.getLocation(), Sound.BLOCK_DEEPSLATE_PLACE, 1f, 1f);
        player.swingHand(e.getHand());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        OreNode node = ores.get(e.getBlock());
        if (node == null) {
            return;
        }
        OreType type = ores.typeOf(node);
        e.setDropItems(false);
        e.setExpToDrop(0);
        Player player = e.getPlayer();
        ores.remove(node);
        if (type == null || player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        Location at = e.getBlock().getLocation().add(0.5, 0.5, 0.5);
        at.getWorld().dropItemNaturally(at, oreItem.create(type, 1));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        explode(e.blockList().iterator());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        explode(e.blockList().iterator());
    }

    private void explode(Iterator<Block> it) {
        while (it.hasNext()) {
            Block block = it.next();
            OreNode node = ores.get(block);
            if (node == null) {
                continue;
            }
            OreType type = ores.typeOf(node);
            it.remove();
            ores.remove(node);
            block.setType(Material.AIR, false);
            if (type != null) {
                block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), oreItem.create(type, 1));
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (touchesOre(e.getBlocks(), e.getDirection())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (touchesOre(e.getBlocks(), e.getDirection())) {
            e.setCancelled(true);
        }
    }

    /**
     * Спавн нового мира успевает создаться до onEnable. Заполняем только миры,
     * которых не было на диске при загрузке плагина. Уже существующие миры не трогаем.
     */
    public void generateFreshWorldChunks(Set<String> freshWorlds) {
        for (World world : plugin.getServer().getWorlds()) {
            if (!freshWorlds.contains(world.getName())) {
                continue;
            }
            for (Chunk chunk : world.getLoadedChunks()) {
                enqueue(chunk);
            }
            startQueue();
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        if (e.isNewChunk()) {
            enqueue(e.getChunk());
            startQueue();
        }
    }

    private void enqueue(Chunk chunk) {
        if (!ores.isGenerated(chunk) && !pending.contains(chunk)) {
            pending.add(chunk);
        }
    }

    private void startQueue() {
        if (!plugin.isEnabled()) {
            return;
        }
        plugin.getServer().getScheduler().runTask(plugin, this::drainQueue);
    }

    private void drainQueue() {
        Chunk chunk = pending.poll();
        if (chunk != null && chunk.isLoaded() && !ores.isGenerated(chunk)) {
            int placed = generator.generate(chunk);
            ores.markGenerated(chunk);
            if (placed > 0) {
                plugin.getLogger().info("Кастомные руды: " + placed + " блок(ов) в чанке "
                        + chunk.getWorld().getName() + " " + chunk.getX() + "," + chunk.getZ());
            }
            pendingDisplays.addAll(ores.inChunk(chunk));
        }
        int shown = 0;
        while (shown < 12 && !pendingDisplays.isEmpty()) {
            OreNode node = pendingDisplays.poll();
            if (node != null) {
                ores.ensureDisplay(node, false);
                shown++;
            }
        }
        if (!pending.isEmpty() || !pendingDisplays.isEmpty()) {
            plugin.getServer().getScheduler().runTaskLater(plugin, this::drainQueue, 1L);
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        ores.onEntitiesLoaded(e.getChunk(), e.getEntities());
    }

    private boolean touchesOre(List<Block> blocks, BlockFace dir) {
        for (Block block : blocks) {
            if (ores.get(block) != null || ores.get(block.getRelative(dir)) != null) {
                return true;
            }
        }
        return false;
    }

}
