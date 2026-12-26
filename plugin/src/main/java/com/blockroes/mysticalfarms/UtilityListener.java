package com.blockroes.mysticalfarms;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.event.Event;
import org.bukkit.util.RayTraceResult;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Использование леек, серпов, кос, пакселей и установка ускорителей роста. */
public final class UtilityListener implements Listener {

    private final UtilityItems items;
    private final FarmManager farms;
    private final AcceleratorManager accelerators;
    private final Map<UUID, Integer> lastWaterTick = new HashMap<>();
    private final Set<UUID> sickleGuard = new HashSet<>();
    private final Random random = new Random();

    public UtilityListener(UtilityItems items, FarmManager farms, AcceleratorManager accelerators) {
        this.items = items;
        this.farms = farms;
        this.accelerators = accelerators;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        UtilityItems.Def held = items.defOf(event.getItem());
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null
                && held != null && "sickle".equals(held.kind())
                && tillableByHoe(event.getClickedBlock().getType())) {
            event.setUseInteractedBlock(Event.Result.DENY);
            return;
        }
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack hand = player.getInventory().getItemInMainHand();
        UtilityItems.Def def = items.defOf(hand);
        if (def == null) {
            return;
        }
        if ("can".equals(def.kind())) {
            handleCan(event, player, hand, def);
            return;
        }
        if ("scythe".equals(def.kind()) && event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            event.setCancelled(true);
            harvestArea(player, event.getClickedBlock(), def.range());
            return;
        }
        if ("paxel".equals(def.kind()) && event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            Block clicked = event.getClickedBlock();
            if (clicked.getType() == Material.DIRT || clicked.getType() == Material.GRASS_BLOCK
                    || clicked.getType() == Material.DIRT_PATH || clicked.getType() == Material.PODZOL
                    || clicked.getType() == Material.MYCELIUM || clicked.getType() == Material.ROOTED_DIRT) {
                event.setCancelled(true);
                clicked.setType(Material.DIRT_PATH, true);
                player.swingMainHand();
            }
        }
    }

    private void handleCan(PlayerInteractEvent event, Player player, ItemStack hand, UtilityItems.Def def) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.RIGHT_CLICK_AIR) {
            return;
        }
        if (player.isSneaking() && !def.tier().isEmpty()
                && (event.getAction() == Action.RIGHT_CLICK_AIR || event.getClickedBlock() == null)) {
            event.setCancelled(true);
            items.setAuto(hand, !items.auto(hand));
            player.sendActionBar(net.kyori.adventure.text.Component.text(
                    items.auto(hand) ? "Автополив включён" : "Автополив выключен"));
            return;
        }
        Block clicked = event.getClickedBlock();
        if (!items.filled(hand) && lookingAtWater(player, clicked, event.getBlockFace())) {
            event.setCancelled(true);
            items.setFilled(hand, true);
            player.getInventory().setItemInMainHand(hand);
            player.swingMainHand();
            player.playSound(player.getLocation(), Sound.ITEM_BUCKET_FILL, 0.8f, 1.0f);
            player.sendActionBar(net.kyori.adventure.text.Component.text("Лейка наполнена"));
            return;
        }
        if (!items.filled(hand)) {
            return;
        }
        if (clicked == null) {
            return;
        }
        event.setCancelled(true);
        water(player, clicked, def, hand);
    }

    public void tickAuto(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        UtilityItems.Def def = items.defOf(hand);
        if (def == null || !"can".equals(def.kind()) || def.tier().isEmpty() || !items.auto(hand) || !items.filled(hand)) {
            return;
        }
        Block target = player.getTargetBlockExact(6);
        if (target != null) {
            water(player, target, def, hand);
        }
    }

    private void water(Player player, Block center, UtilityItems.Def def, ItemStack hand) {
        int now = player.getServer().getCurrentTick();
        Integer last = lastWaterTick.get(player.getUniqueId());
        if (last != null && now - last < 5) {
            return;
        }
        lastWaterTick.put(player.getUniqueId(), now);
        int range = def.range();
        for (int dx = -range; dx <= range; dx++) {
            for (int dy = -range; dy <= range; dy++) {
                for (int dz = -range; dz <= range; dz++) {
                    Block block = center.getRelative(dx, dy, dz);
                    if (block.getType() == Material.FARMLAND && block.getBlockData() instanceof Farmland farmland) {
                        farmland.setMoisture(farmland.getMaximumMoisture());
                        block.setBlockData(farmland, false);
                    }
                    if (random.nextDouble() > def.chance()) {
                        continue;
                    }
                    FarmBlock farm = farms.get(block);
                    if (farm != null) {
                        farms.advance(farm, 1);
                    }
                }
            }
        }
        player.swingMainHand();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        String accelerator = accelerators.tierOf(block);
        if (accelerator != null) {
            accelerators.remove(block);
            event.setDropItems(false);
            if (event.getPlayer().getGameMode() != GameMode.CREATIVE) {
                ItemStack drop = accelerators.dropItem(accelerator);
                if (drop != null) {
                    block.getWorld().dropItemNaturally(accelerators.dropAt(block), drop);
                }
            }
            return;
        }
        Player player = event.getPlayer();
        if (sickleGuard.contains(player.getUniqueId())) {
            return;
        }
        UtilityItems.Def def = items.defOf(player.getInventory().getItemInMainHand());
        if (def == null || !"sickle".equals(def.kind()) || !sickleMineable(block)) {
            return;
        }
        sickleGuard.add(player.getUniqueId());
        try {
            int range = def.range();
            Material type = block.getType();
            FarmBlock originFarm = farms.get(block);
            String crop = originFarm == null ? null : originFarm.cropId();
            for (int dx = -range; dx <= range; dx++) {
                for (int dy = -range; dy <= range; dy++) {
                    for (int dz = -range; dz <= range; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        Block other = block.getRelative(dx, dy, dz);
                        FarmBlock farm = farms.get(other);
                        if (crop != null && farm != null && crop.equals(farm.cropId())) {
                            farms.remove(farm);
                            continue;
                        }
                        if (other.getType() == type && sickleMineable(other)) {
                            other.breakNaturally(player.getInventory().getItemInMainHand());
                        }
                    }
                }
            }
        } finally {
            sickleGuard.remove(player.getUniqueId());
        }
    }

    private void harvestArea(Player player, Block center, int range) {
        for (int dx = -range; dx <= range; dx++) {
            for (int dz = -range; dz <= range; dz++) {
                Block block = center.getRelative(dx, 0, dz);
                FarmBlock farm = farms.get(block);
                if (farm != null) {
                    CropDefinition crop = farms.definition(farm);
                    if (crop != null && farm.isMature(crop)) {
                        farms.harvest(farm);
                    }
                    continue;
                }
                if (!(block.getBlockData() instanceof Ageable age) || age.getAge() < age.getMaximumAge()) {
                    continue;
                }
                Material type = block.getType();
                block.breakNaturally();
                Material seed = seedFor(type);
                if (seed != null) {
                    block.setType(type, false);
                    if (block.getBlockData() instanceof Ageable replanted) {
                        replanted.setAge(0);
                        block.setBlockData(replanted, false);
                    }
                }
            }
        }
        player.swingMainHand();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        UtilityItems.Def def = items.defOf(event.getItemInHand());
        if (def == null || !"accelerator".equals(def.kind())) {
            return;
        }
        accelerators.place(event.getBlockPlaced(), def.tier());
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        accelerators.refreshChunk(event.getChunk());
    }

    private static boolean sickleMineable(Block block) {
        Material type = block.getType();
        return Tag.LEAVES.isTagged(type) || Tag.CROPS.isTagged(type) || Tag.FLOWERS.isTagged(type)
                || Tag.SAPLINGS.isTagged(type) || type == Material.SHORT_GRASS || type == Material.TALL_GRASS
                || type == Material.FERN || type == Material.LARGE_FERN || type == Material.VINE
                || type == Material.SUGAR_CANE || type == Material.NETHER_WART || type == Material.SWEET_BERRY_BUSH
                || type == Material.CAVE_VINES || type == Material.CAVE_VINES_PLANT;
    }

    private static boolean lookingAtWater(Player player, Block clicked, BlockFace face) {
        if (isWaterSource(clicked)) {
            return true;
        }
        RayTraceResult hit = player.rayTraceBlocks(5.0, FluidCollisionMode.SOURCE_ONLY);
        if (hit != null && isWaterSource(hit.getHitBlock())) {
            return true;
        }
        return clicked != null && face != null && isWaterSource(clicked.getRelative(face));
    }

    private static boolean isWaterSource(Block block) {
        if (block == null) {
            return false;
        }
        Material type = block.getType();
        if (type == Material.WATER) {
            BlockData data = block.getBlockData();
            return data instanceof Levelled level && level.getLevel() == 0;
        }
        if (type == Material.WATER_CAULDRON) {
            return true;
        }
        return block.getBlockData() instanceof Waterlogged waterlogged && waterlogged.isWaterlogged();
    }

    private static boolean tillableByHoe(Material type) {
        return type == Material.GRASS_BLOCK || type == Material.DIRT || type == Material.DIRT_PATH
                || type == Material.COARSE_DIRT || type == Material.ROOTED_DIRT;
    }

    private static Material seedFor(Material crop) {
        return switch (crop) {
            case WHEAT -> Material.WHEAT;
            case CARROTS -> Material.CARROTS;
            case POTATOES -> Material.POTATOES;
            case BEETROOTS -> Material.BEETROOTS;
            case NETHER_WART -> Material.NETHER_WART;
            default -> null;
        };
    }
}
