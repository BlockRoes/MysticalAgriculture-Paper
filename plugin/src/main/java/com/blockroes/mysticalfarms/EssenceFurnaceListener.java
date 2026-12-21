package com.blockroes.mysticalfarms;

import java.util.Iterator;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Furnace;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.FurnaceStartSmeltEvent;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Обработка установки, ускорения плавки, расхода топлива и дропа тировых печей.
 * Тир печи сохраняется в PDC {@link Furnace} (Paper автоматически сериализует его в NBT чанка).
 */
public final class EssenceFurnaceListener implements Listener {

    private final EssenceFurnaceItems items;

    public EssenceFurnaceListener(EssenceFurnaceItems items) {
        this.items = items;
    }

    private EssenceFurnaceItems.Def furnaceDef(BlockState state) {
        if (!(state instanceof Furnace furnace)) {
            return null;
        }
        String tier = furnace.getPersistentDataContainer().get(items.furnaceTierKey(), PersistentDataType.STRING);
        return tier == null ? null : items.get(tier);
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
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onStartSmelt(FurnaceStartSmeltEvent event) {
        EssenceFurnaceItems.Def def = furnaceDef(event.getBlock().getState());
        if (def == null) {
            return;
        }
        int scaled = Math.max(1, (int) Math.round(event.getTotalCookTime() * def.cookTimeMultiplier()));
        event.setTotalCookTime(scaled);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(FurnaceBurnEvent event) {
        EssenceFurnaceItems.Def def = furnaceDef(event.getBlock().getState());
        if (def == null) {
            return;
        }
        int scaled = Math.max(1, (int) Math.round(event.getBurnTime() * def.burnTimeMultiplier()));
        event.setBurnTime(scaled);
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
