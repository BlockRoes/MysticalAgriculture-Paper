package com.blockroes.mysticalfarms;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.MoistureChangeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Посадка семян, сбор урожая, костная мука и слом ферм через Interaction-хитбокс,
 * установка/слом кастомных пашен, плюс защита грядок от ванильной логики.
 */
public final class FarmListener implements Listener {

    private final CropRegistry registry;
    private final FarmManager manager;
    private final SeedItem seedItem;
    private final FarmlandRegistry farmlandRegistry;
    private final FarmlandManager farmlands;
    private final FarmlandItem farmlandItem;
    private final EssenceItem essenceItem;
    private final TierItems tierItems;
    /** Защита от двойной обработки одного ПКМ (PlayerInteractEvent + PlayerInteractEntityEvent в один тик). */
    private final Map<UUID, Integer> lastUpgradeTick = new HashMap<>();

    public FarmListener(CropRegistry registry, FarmManager manager, SeedItem seedItem,
                        FarmlandRegistry farmlandRegistry, FarmlandManager farmlands, FarmlandItem farmlandItem,
                        EssenceItem essenceItem, TierItems tierItems) {
        this.registry = registry;
        this.manager = manager;
        this.seedItem = seedItem;
        this.farmlandRegistry = farmlandRegistry;
        this.farmlands = farmlands;
        this.farmlandItem = farmlandItem;
        this.essenceItem = essenceItem;
        this.tierItems = tierItems;
    }

    private static boolean isSoil(Material type) {
        return type == Material.FARMLAND;
    }

    /** Грядка, которую нельзя вытоптать/иссушить/взорвать: под фермой или кастомная пашня. */
    private boolean isGuarded(Block block) {
        return manager.isFarmland(block) || farmlands.get(block) != null;
    }

    // ---------- установка пашни и посадка ----------

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Block clicked = e.getClickedBlock();
        if (clicked == null) {
            return;
        }
        if (e.getAction() == Action.PHYSICAL) {
            // вытаптывание грядки с фермой или кастомной пашни
            if (isGuarded(clicked)) {
                e.setCancelled(true);
            }
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() == null) {
            return;
        }
        ItemStack item = e.getItem();
        String upgradeTier = tierItems.tierOf(item);
        if (upgradeTier != null) {
            upgradeByEssence(e, item, upgradeTier, clicked);
            return;
        }
        String farmlandId = farmlandItem.farmlandId(item);
        if (farmlandId != null) {
            placeFarmland(e, item, farmlandId, clicked);
            return;
        }
        String seedCrop = seedItem.cropId(item);
        if (seedCrop == null) {
            inspectFarmland(e, clicked);
            return;
        }
        // Семя MysticalFarms: никогда не даём посадить обычную пшеницу
        boolean denied = e.useInteractedBlock() == Event.Result.DENY;
        e.setCancelled(true);
        Player player = e.getPlayer();
        if (denied || player.getGameMode() == GameMode.ADVENTURE || e.getBlockFace() != BlockFace.UP) {
            return;
        }
        plant(player, e.getHand(), item, registry.byId(seedCrop), clicked);
    }

    // ---------- улучшение пашни эссенцией тира ----------

    /**
     * ПКМ эссенцией тира (inferium…supremium) по ванильной или кастомной пашне: пашня становится пашней этого тира,
     * тратится одна эссенция. Урожай над пашней не трогаем.
     */
    private void upgradeByEssence(PlayerInteractEvent e, ItemStack item, String tier, Block clicked) {
        if (e.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (farmlands.get(clicked) == null && !isSoil(clicked.getType())) {
            return; // не пашня — эссенция ведёт себя как обычный предмет
        }
        boolean denied = e.useInteractedBlock() == Event.Result.DENY;
        e.setCancelled(true);
        Player player = e.getPlayer();
        if (denied || player.getGameMode() == GameMode.ADVENTURE || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        convertFarmland(player, item, tier, clicked);
    }

    /** Заменяет пашню в блоке ground на пашню тира tier и тратит одну эссенцию (кроме креатива). */
    private void convertFarmland(Player player, ItemStack item, String tier, Block ground) {
        FarmlandDefinition def = farmlandRegistry.get(tier);
        if (def == null) {
            return;
        }
        int now = Bukkit.getCurrentTick();
        Integer last = lastUpgradeTick.put(player.getUniqueId(), now);
        if (last != null && last == now) {
            return;
        }
        FarmlandBlock existing = farmlands.get(ground);
        if (existing == null && !isSoil(ground.getType())) {
            return;
        }
        if (existing != null && existing.typeId().equals(def.id())) {
            player.sendActionBar(Component.text("Это уже: " + def.displayName(), NamedTextColor.YELLOW));
            return;
        }
        farmlands.place(ground, def);
        if (player.getGameMode() != GameMode.CREATIVE) {
            item.setAmount(item.getAmount() - 1);
        }
        Location at = ground.getLocation().add(0.5, 1.0, 0.5);
        ground.getWorld().playSound(at, Sound.ITEM_HOE_TILL, 1f, 1f);
        ground.getWorld().playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
        ground.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, at, 12, 0.3, 0.1, 0.3);
        player.sendActionBar(Component.text("Пашня улучшена: " + def.displayName(), NamedTextColor.GREEN));
        player.swingMainHand();
    }

    /** ПКМ предметом пашни по блоку: ставит кастомную пашню (ванильная FARMLAND + ItemDisplay + Interaction). */
    private void placeFarmland(PlayerInteractEvent e, ItemStack item, String farmlandId, Block clicked) {
        boolean denied = e.useInteractedBlock() == Event.Result.DENY;
        e.setCancelled(true);
        Player player = e.getPlayer();
        FarmlandDefinition def = farmlandRegistry.get(farmlandId);
        if (def == null || denied || player.getGameMode() == GameMode.ADVENTURE) {
            return;
        }
        Block target = clicked.isReplaceable() && !clicked.isLiquid()
                ? clicked : clicked.getRelative(e.getBlockFace());
        boolean free = target.isEmpty() || (target.isReplaceable() && !target.isLiquid());
        if (!free || manager.get(target) != null || farmlands.get(target) != null
                || target.getRelative(BlockFace.UP).getType().isSolid()) {
            return;
        }
        farmlands.place(target, def);
        if (player.getGameMode() != GameMode.CREATIVE) {
            item.setAmount(item.getAmount() - 1);
        }
        target.getWorld().playSound(target.getLocation(), Sound.ITEM_HOE_TILL, 1f, 1f);
        player.swingHand(e.getHand());
    }

    /** Посадка семени на грядку ground: учитывает кастомную пашню (тир, список культур, бесплодие). */
    private void plant(Player player, EquipmentSlot hand, ItemStack item, CropDefinition def, Block ground) {
        if (def == null || !isSoil(ground.getType())) {
            return;
        }
        Block target = ground.getRelative(BlockFace.UP);
        boolean free = target.isEmpty() || (target.isReplaceable() && !target.isLiquid());
        if (!free || manager.get(target) != null) {
            return;
        }
        FarmlandDefinition soil = farmlands.effective(ground);
        if (soil != null) {
            String deny = soil.denyReason(def);
            if (deny != null) {
                player.sendActionBar(Component.text(deny, NamedTextColor.RED));
                return;
            }
        }
        manager.plant(target, def);
        if (player.getGameMode() != GameMode.CREATIVE) {
            item.setAmount(item.getAmount() - 1);
        }
        target.getWorld().playSound(target.getLocation(), Sound.ITEM_CROP_PLANT, 1f, 1f);
        player.swingHand(hand);
    }

    // ---------- ПКМ по хитбоксу: пашня (посадка / осмотр), костная мука / сбор ----------

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof Interaction hitbox)) {
            return;
        }
        FarmlandBlock soilBlock = farmlands.getByEntity(hitbox);
        if (soilBlock != null) {
            e.setCancelled(true);
            if (e.getHand() == EquipmentSlot.HAND) {
                useFarmland(e.getPlayer(), soilBlock);
            }
            return;
        }
        FarmBlock farm = manager.getByEntity(hitbox);
        if (farm == null) {
            return;
        }
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) {
            return;
        }
        CropDefinition def = manager.definition(farm);
        Location at = farm.center();
        if (def == null || at == null) {
            return;
        }
        Player player = e.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();

        String cropUpgrade = tierItems.tierOf(item);
        if (cropUpgrade != null) {
            Block cropBlock = farm.block();
            if (cropBlock != null && player.getGameMode() != GameMode.ADVENTURE
                    && player.getGameMode() != GameMode.SPECTATOR) {
                convertFarmland(player, item, cropUpgrade, cropBlock.getRelative(BlockFace.DOWN));
            }
            return;
        }

        if (item.getType() == Material.BONE_MEAL && !farm.isMature(def)) {
            if (manager.advance(farm, 1)) {
                if (player.getGameMode() != GameMode.CREATIVE) {
                    item.setAmount(item.getAmount() - 1);
                }
                at.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, at.clone().add(0, 0.5, 0), 10, 0.3, 0.3, 0.3);
                at.getWorld().playSound(at, Sound.ITEM_BONE_MEAL_USE, 1f, 1f);
                player.swingMainHand();
            }
            return;
        }
        if (farm.isMature(def)) {
            manager.harvest(farm);
            at.getWorld().playSound(at, Sound.BLOCK_CROP_BREAK, 1f, 1f);
            player.swingMainHand();
        }
    }

    /**
     * ПКМ по самому блоку кастомной пашни без семени/эссенции/предмета пашни:
     * показать модификаторы. Посадка и улучшение обрабатываются выше.
     * Блоки в руке не перехватываем — их можно ставить на грядку как обычно.
     */
    private void inspectFarmland(PlayerInteractEvent e, Block clicked) {
        if (e.getHand() != EquipmentSlot.HAND) {
            return;
        }
        FarmlandBlock soilBlock = farmlands.get(clicked);
        if (soilBlock == null) {
            return;
        }
        ItemStack item = e.getItem();
        if (item != null && item.getType().isBlock()) {
            return;
        }
        e.setCancelled(true);
        Player player = e.getPlayer();
        if (player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        useFarmland(player, soilBlock);
    }

    /** ПКМ по хитбоксу кастомной пашни: семя в руке — посадить, иначе показать модификаторы пашни. */
    private void useFarmland(Player player, FarmlandBlock soilBlock) {
        Block ground = soilBlock.block();
        if (ground == null) {
            return;
        }
        ItemStack item = player.getInventory().getItemInMainHand();
        String upgradeTier = tierItems.tierOf(item);
        if (upgradeTier != null) {
            if (player.getGameMode() != GameMode.ADVENTURE && player.getGameMode() != GameMode.SPECTATOR) {
                convertFarmland(player, item, upgradeTier, ground);
            }
            return;
        }
        String seedCrop = seedItem.cropId(item);
        if (seedCrop != null) {
            if (player.getGameMode() != GameMode.ADVENTURE) {
                plant(player, EquipmentSlot.HAND, item, registry.byId(seedCrop), ground);
            }
            return;
        }
        FarmlandDefinition def = farmlands.definition(soilBlock);
        player.sendActionBar(Component.text(def.summary(), NamedTextColor.GOLD));
    }

    /** Точный клик (interactAt) по хитбоксу фермы или пашни — просто гасим, логика в {@link #onInteractEntity}. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractAtEntity(PlayerInteractAtEntityEvent e) {
        if (e.getRightClicked() instanceof Interaction
                && (manager.getByEntity(e.getRightClicked()) != null
                || farmlands.getByEntity(e.getRightClicked()) != null)) {
            e.setCancelled(true);
        }
    }

    // ---------- ЛКМ по хитбоксу: сбор зрелой / слом незрелой / слом пашни ----------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Interaction hitbox)) {
            return;
        }
        FarmlandBlock soilBlock = farmlands.getByEntity(hitbox);
        if (soilBlock != null) {
            // Старый хитбокс ещё не снят: гасим удар, но не ломаем пашню мгновенно.
            // После ensureEntities хитбокса нет, и блок добывается с обычной твёрдостью.
            e.setCancelled(true);
            farmlands.ensureEntities(soilBlock, true);
            return;
        }
        FarmBlock farm = manager.getByEntity(hitbox);
        if (farm == null) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getDamager() instanceof Player player) || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        CropDefinition def = manager.definition(farm);
        Location at = farm.center();
        if (at == null) {
            return;
        }
        if (def != null && farm.isMature(def)) {
            // созрело: удар = сбор урожая, ферма сбрасывается на стадию 0
            manager.harvest(farm);
            at.getWorld().playSound(at, Sound.BLOCK_CROP_BREAK, 1f, 1f);
            return;
        }
        if (player.getGameMode() == GameMode.ADVENTURE) {
            return;
        }
        // не созрело: ферма удаляется, возвращается одно семя (и в выживании, и в креативе)
        Location drop = manager.dropPoint(farm);
        manager.remove(farm);
        if (def != null && drop != null) {
            manager.dropSeed(def, drop);
        }
        at.getWorld().playSound(at, Sound.BLOCK_CROP_BREAK, 1f, 1f);
    }

    /** Убирает ферму над грядкой ground: зрелая отдаёт эссенцию, незрелая — семя. */
    private void dropFarmAbove(Block ground) {
        FarmBlock aboveFarm = manager.get(ground.getRelative(BlockFace.UP));
        if (aboveFarm == null) {
            return;
        }
        CropDefinition def = manager.definition(aboveFarm);
        boolean mature = def != null && aboveFarm.isMature(def);
        Location drop = manager.dropPoint(aboveFarm);
        manager.remove(aboveFarm);
        if (def != null && drop != null) {
            if (mature) {
                manager.dropEssence(def, drop);
            } else {
                manager.dropSeed(def, drop);
            }
        }
    }

    // ---------- блоки ----------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block block = e.getBlock();

        // старый ванильный блок культуры в клетке фермы (миграция): не ломаем ферму, а чистим клетку
        FarmBlock farm = manager.get(block);
        if (farm != null) {
            e.setCancelled(true);
            manager.refresh(farm, true);
            return;
        }

        // сломана грядка под фермой — ферма гибнет вместе с сущностями
        dropFarmAbove(block);

        // сломан блок кастомной пашни — вместо земли выпадает предмет пашни
        FarmlandBlock soilBlock = farmlands.get(block);
        if (soilBlock != null) {
            FarmlandDefinition def = farmlands.definition(soilBlock);
            Location at = soilBlock.center();
            farmlands.remove(soilBlock);
            e.setDropItems(false);
            if (at != null && e.getPlayer().getGameMode() != GameMode.CREATIVE) {
                at.getWorld().dropItemNaturally(at.add(0, 0.5, 0), farmlandItem.create(def, 1));
            }
        }
    }

    /** Грядка под фермой / кастомная пашня не высыхает в землю. */
    @EventHandler(ignoreCancelled = true)
    public void onFade(BlockFadeEvent e) {
        if (isGuarded(e.getBlock())) {
            e.setCancelled(true);
        }
    }

    /** Кастомная пашня всегда увлажнена (влажность 7) — ванильное изменение влажности отменяем. */
    @EventHandler(ignoreCancelled = true)
    public void onMoisture(MoistureChangeEvent e) {
        if (farmlands.get(e.getBlock()) != null) {
            e.setCancelled(true);
        }
    }

    /** Нельзя поставить блок в клетку фермы (хитбокс Interaction этому не мешает). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (manager.get(e.getBlockPlaced()) != null) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        manager.onEntitiesLoaded(e.getChunk(), e.getEntities());
        farmlands.onEntitiesLoaded(e.getChunk(), e.getEntities());
    }

    // ---------- защита от ванильной логики ----------

    @EventHandler(ignoreCancelled = true)
    public void onWater(BlockFromToEvent e) {
        if (manager.get(e.getToBlock()) != null) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent e) {
        Block block = e.getBlock();
        if (manager.get(block) != null || isGuarded(block)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        protect(e.blockList());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        protect(e.blockList());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        BlockFace dir = e.getDirection();
        boolean blocked = touchesFarm(e.getBlocks())
                || manager.get(e.getBlock().getRelative(dir)) != null;
        for (Block b : e.getBlocks()) {
            if (manager.get(b.getRelative(dir)) != null) {
                blocked = true;
                break;
            }
        }
        if (blocked) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        BlockFace dir = e.getDirection();
        boolean blocked = touchesFarm(e.getBlocks());
        for (Block b : e.getBlocks()) {
            if (manager.get(b.getRelative(dir)) != null) {
                blocked = true;
                break;
            }
        }
        if (blocked) {
            e.setCancelled(true);
        }
    }

    private void protect(List<Block> blocks) {
        blocks.removeIf(b -> manager.get(b) != null || isGuarded(b));
    }

    private boolean touchesFarm(List<Block> blocks) {
        for (Block b : blocks) {
            if (manager.get(b) != null || isGuarded(b)) {
                return true;
            }
        }
        return false;
    }
}

