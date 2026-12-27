package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Сундук-GUI команды /mf gui: меню категорий и постраничный каталог.
 * Клик по предмету каталога выдаёт 1 шт. Все клики и перетаскивания внутри GUI отменяются.
 *
 * <p>Раскладка меню (27 слотов):
 * верхний ряд категорий — 10 «Семена», 12 «Эссенции», 14 «Пашни», 16 «Ингредиенты»;
 * нижний ряд категорий — 19 «Печи», 21 «Инструменты», 23 «Броня», 25 «Уголь и еда».
 */
public final class MfGui implements Listener {

    private static final String PERMISSION = "mysticalfarms.admin";

    public static final int PAGE_SIZE = 45;
    public static final int SLOT_PREV = 45;
    public static final int SLOT_BACK = 49;
    public static final int SLOT_NEXT = 53;
    private static final int MENU_SIZE = 27;
    private static final int SLOT_SEEDS = 10;
    private static final int SLOT_ESSENCES = 12;
    private static final int SLOT_FARMLANDS = 14;
    private static final int SLOT_INGREDIENTS = 16;
    private static final int SLOT_FURNACES = 19;
    private static final int SLOT_TOOLS = 21;
    private static final int SLOT_ARMOR = 23;
    private static final int SLOT_COAL_FOOD = 25;
    private static final int SLOT_UTILITIES = 22;
    private static final int SLOT_BLOCKS = 20;

    public enum View { MENU, SEEDS, ESSENCES, FARMLANDS, INGREDIENTS, FURNACES, TOOLS, ARMOR, COAL_FOOD, UTILITIES, BLOCKS }

    public static final class Holder implements InventoryHolder {
        private final View view;
        private final int page;
        private final List<String> ids;
        private Inventory inventory;

        private Holder(View view, int page, List<String> ids) {
            this.view = view;
            this.page = page;
            this.ids = ids;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final MysticalFarmsPlugin plugin;
    private final CropRegistry registry;
    private final SeedItem seedItem;
    private final EssenceItem essenceItem;
    private final FarmlandRegistry farmlandRegistry;
    private final FarmlandItem farmlandItem;
    private final TierItems tierItems;
    private final IngredientItems ingredients;
    private final EssenceFurnaceItems furnaces;
    private final GearItems gear;
    private final AgradditionsItems agradditions;
    private final UtilityItems utilityItems;

    public MfGui(MysticalFarmsPlugin plugin, CropRegistry registry, SeedItem seedItem, EssenceItem essenceItem,
                 FarmlandRegistry farmlandRegistry, FarmlandItem farmlandItem, TierItems tierItems,
                 IngredientItems ingredients, EssenceFurnaceItems furnaces, GearItems gear,
                 AgradditionsItems agradditions, UtilityItems utilityItems) {
        this.plugin = plugin;
        this.registry = registry;
        this.seedItem = seedItem;
        this.essenceItem = essenceItem;
        this.farmlandRegistry = farmlandRegistry;
        this.farmlandItem = farmlandItem;
        this.tierItems = tierItems;
        this.ingredients = ingredients;
        this.furnaces = furnaces;
        this.gear = gear;
        this.agradditions = agradditions;
        this.utilityItems = utilityItems;
    }

    public void open(Player player) {
        openMenu(player);
    }

    private void openMenu(Player player) {
        Holder holder = new Holder(View.MENU, 0, List.of());
        Inventory inv = Bukkit.createInventory(holder, MENU_SIZE, Component.text("MysticalFarms", NamedTextColor.GOLD));
        holder.inventory = inv;
        ItemStack pane = filler();
        for (int i = 0; i < MENU_SIZE; i++) {
            inv.setItem(i, pane);
        }
        CropDefinition first = registry.all().stream().findFirst().orElse(null);
        int total = registry.all().size();
        inv.setItem(SLOT_SEEDS, icon(first == null ? new ItemStack(Material.WHEAT_SEEDS) : seedItem.create(first, 1),
                "Семена", NamedTextColor.GREEN, "Культур: " + total, "Нажмите, чтобы открыть каталог"));
        inv.setItem(SLOT_ESSENCES, icon(first == null ? new ItemStack(Material.SUGAR) : essenceItem.create(first, 1),
                "Эссенции", NamedTextColor.AQUA,
                "Культур: " + total + " + тировых предметов: " + tierItems.ids().size(), "Нажмите, чтобы открыть каталог"));
        FarmlandDefinition firstFarmland = farmlandRegistry.all().stream().findFirst().orElse(null);
        ItemStack farmlandIcon = firstFarmland == null
                ? new ItemStack(Material.FARMLAND) : farmlandItem.create(firstFarmland, 1);
        inv.setItem(SLOT_FARMLANDS, icon(farmlandIcon, "Пашни", NamedTextColor.GOLD,
                "Типов пашен: " + farmlandRegistry.all().size(), "Нажмите, чтобы открыть каталог"));
        IngredientItems.Def firstIngredient = ingredients.all().stream().findFirst().orElse(null);
        ItemStack ingredientIcon = firstIngredient == null
                ? new ItemStack(Material.AMETHYST_SHARD) : ingredients.create(firstIngredient, 1);
        inv.setItem(SLOT_INGREDIENTS, icon(ingredientIcon, "Ингредиенты", NamedTextColor.LIGHT_PURPLE,
                "Слитки, самоцветы, основы: " + ingredients.ids().size(), "Нажмите, чтобы открыть каталог"));

        ItemStack furnaceIcon = furnaces.create("supremium", 1);
        inv.setItem(SLOT_FURNACES, icon(furnaceIcon != null ? furnaceIcon : new ItemStack(Material.FURNACE),
                "Печи", NamedTextColor.RED,
                "Тиров печей: " + furnaces.tiers().size(), "Нажмите, чтобы открыть каталог"));
        ItemStack toolIcon = gear.create("supremium_sword");
        inv.setItem(SLOT_TOOLS, icon(toolIcon != null ? toolIcon : new ItemStack(Material.NETHERITE_SWORD),
                "Инструменты", NamedTextColor.YELLOW,
                "Инструментов: " + gear.toolIds().size(), "Нажмите, чтобы открыть каталог"));
        ItemStack armorIcon = gear.create("supremium_chestplate");
        inv.setItem(SLOT_ARMOR, icon(armorIcon != null ? armorIcon : new ItemStack(Material.NETHERITE_CHESTPLATE),
                "Броня", NamedTextColor.BLUE,
                "Комплектов: 5 (" + gear.armorIds().size() + " предметов)", "Нажмите, чтобы открыть каталог"));
        ItemStack coalFoodIcon = agradditions.createApple("insanium", 1);
        inv.setItem(SLOT_COAL_FOOD, icon(coalFoodIcon != null ? coalFoodIcon : new ItemStack(Material.APPLE),
                "Уголь и еда", NamedTextColor.DARK_PURPLE,
                "Угля: " + agradditions.coalIds().size() + " · Яблок: " + agradditions.appleIds().size(),
                "Нажмите, чтобы открыть каталог"));
        ItemStack utilityIcon = utilityItems.create("awakened_supremium_watering_can");
        inv.setItem(SLOT_UTILITIES, icon(utilityIcon != null ? utilityIcon : new ItemStack(Material.BOWL),
                "Лейки и инструменты", NamedTextColor.AQUA,
                "Леек, серпов, кос, пакселей, удочек и ножниц: " + utilityIds(false).size(),
                "Нажмите, чтобы открыть каталог"));
        ItemStack blockIcon = utilityItems.create("awakened_supremium_growth_accelerator");
        inv.setItem(SLOT_BLOCKS, icon(blockIcon != null ? blockIcon : new ItemStack(Material.COAL_BLOCK),
                "Блоки", NamedTextColor.GREEN,
                "Ускорителей роста: " + utilityIds(true).size(),
                "Нажмите, чтобы открыть каталог"));

        player.openInventory(inv);
    }

    private static String title(View view) {
        return switch (view) {
            case SEEDS -> "Семена";
            case ESSENCES -> "Эссенции";
            case FARMLANDS -> "Пашни";
            case INGREDIENTS -> "Ингредиенты";
            case FURNACES -> "Печи";
            case TOOLS -> "Инструменты";
            case ARMOR -> "Броня";
            case COAL_FOOD -> "Уголь и еда";
            case UTILITIES -> "Лейки и инструменты";
            case BLOCKS -> "Блоки";
            case MENU -> "MysticalFarms";
        };
    }

    private void openCatalog(Player player, View view, int requestedPage) {
        List<String> ids = new ArrayList<>();
        switch (view) {
            case INGREDIENTS -> ids.addAll(ingredients.ids());
            case FARMLANDS -> {
                for (FarmlandDefinition def : farmlandRegistry.all()) {
                    ids.add(def.id());
                }
            }
            case FURNACES -> ids.addAll(furnaces.tiers());
            case TOOLS -> ids.addAll(gear.toolIds());
            case ARMOR -> ids.addAll(gear.armorIds());
            case COAL_FOOD -> ids.addAll(agradditions.allIds());
            case UTILITIES -> ids.addAll(utilityIds(false));
            case BLOCKS -> ids.addAll(utilityIds(true));
            case ESSENCES -> {
                ids.addAll(tierItems.ids());
                for (CropDefinition def : registry.all()) {
                    ids.add(def.id());
                }
            }
            default -> {
                for (CropDefinition def : registry.all()) {
                    ids.add(def.id());
                }
            }
        }
        int pages = Math.max(1, (ids.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(pages - 1, requestedPage));
        boolean seeds = view == View.SEEDS;

        Holder holder = new Holder(view, page, ids);
        Component title = Component.text("MysticalFarms · " + title(view)
                + " (" + (page + 1) + "/" + pages + ")", NamedTextColor.GOLD);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.inventory = inv;

        for (int slot = 0; slot < PAGE_SIZE; slot++) {
            int index = page * PAGE_SIZE + slot;
            if (index >= ids.size()) {
                break;
            }
            String id = ids.get(index);
            if (view == View.COAL_FOOD) {
                ItemStack stack = id.endsWith("_coal") ? agradditions.createCoal(id, 1) : agradditions.createApple(id, 1);
                if (stack != null) {
                    appendHint(stack, id);
                    inv.setItem(slot, stack);
                }
                continue;
            }
            if (view == View.FURNACES) {
                ItemStack stack = furnaces.create(id, 1);
                if (stack != null) {
                    appendHint(stack, id + "_furnace");
                    inv.setItem(slot, stack);
                }
                continue;
            }
            if (view == View.TOOLS || view == View.ARMOR) {
                ItemStack stack = gear.create(id);
                if (stack != null) {
                    appendHint(stack, id);
                    inv.setItem(slot, stack);
                }
                continue;
            }
            if (view == View.INGREDIENTS) {
                IngredientItems.Def ing = ingredients.get(id);
                if (ing != null) {
                    ItemStack stack = ingredients.create(ing, 1);
                    appendHint(stack, ing.id());
                    inv.setItem(slot, stack);
                }
                continue;
            }
            if (view == View.FARMLANDS) {
                FarmlandDefinition def = farmlandRegistry.get(id);
                if (def != null) {
                    ItemStack stack = farmlandItem.create(def, 1);
                    appendHint(stack, def.id());
                    inv.setItem(slot, stack);
                }
                continue;
            }
            if (view == View.UTILITIES || view == View.BLOCKS) {
                ItemStack stack = utilityItems.create(id);
                if (stack != null) {
                    appendHint(stack, id);
                    inv.setItem(slot, stack);
                }
                continue;
            }
            TierItems.Def tierDef = view == View.ESSENCES ? tierItems.get(id) : null;
            if (tierDef != null) {
                ItemStack stack = tierItems.create(tierDef, 1);
                appendHint(stack, tierDef.id());
                inv.setItem(slot, stack);
                continue;
            }
            CropDefinition def = registry.byId(id);
            if (def == null) {
                continue;
            }
            ItemStack stack = seeds ? seedItem.create(def, 1) : essenceItem.create(def, 1);
            ItemMeta meta = stack.getItemMeta();
            meta.lore(List.of(
                    line("Ключ: " + (seeds ? def.seedKey() : def.id()), NamedTextColor.DARK_GRAY),
                    line("Клик — получить 1 шт.", NamedTextColor.YELLOW)));
            stack.setItemMeta(meta);
            inv.setItem(slot, stack);
        }

        ItemStack pane = filler();
        for (int slot = PAGE_SIZE; slot < 54; slot++) {
            inv.setItem(slot, pane);
        }
        if (page > 0) {
            inv.setItem(SLOT_PREV, icon(new ItemStack(Material.ARROW), "Предыдущая страница",
                    NamedTextColor.YELLOW, "Страница " + page + " из " + pages));
        }
        inv.setItem(SLOT_BACK, icon(new ItemStack(Material.OAK_DOOR), "Назад к категориям",
                NamedTextColor.RED, "Страница " + (page + 1) + " из " + pages));
        if (page + 1 < pages) {
            inv.setItem(SLOT_NEXT, icon(new ItemStack(Material.ARROW), "Следующая страница",
                    NamedTextColor.YELLOW, "Страница " + (page + 2) + " из " + pages));
        }
        player.openInventory(inv);
    }

    private List<String> utilityIds(boolean accelerators) {
        List<String> ids = new ArrayList<>();
        for (String id : utilityItems.ids()) {
            boolean accelerator = id.endsWith("_growth_accelerator");
            if (accelerator == accelerators) {
                ids.add(id);
            }
        }
        return ids;
    }

    private static void appendHint(ItemStack stack, String key) {
        ItemMeta meta = stack.getItemMeta();
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        lore.add(line("Ключ: " + key, NamedTextColor.DARK_GRAY));
        lore.add(line("Клик — получить 1 шт.", NamedTextColor.YELLOW));
        meta.lore(lore);
        stack.setItemMeta(meta);
    }

    private static ItemStack filler() {
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = pane.getItemMeta();
        meta.displayName(Component.text(" "));
        pane.setItemMeta(meta);
        return pane;
    }

    private static ItemStack icon(ItemStack base, String name, NamedTextColor color, String... lore) {
        ItemMeta meta = base.getItemMeta();
        meta.displayName(line(name, color));
        meta.itemName(line(name, color));
        List<Component> lines = new ArrayList<>();
        for (String s : lore) {
            lines.add(line(s, NamedTextColor.GRAY));
        }
        meta.lore(lines);
        base.setItemMeta(meta);
        return base;
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Holder holder)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player) || e.getRawSlot() < 0 || e.getRawSlot() >= top.getSize()) {
            return;
        }
        if (!player.hasPermission(PERMISSION)) {
            player.closeInventory();
            return;
        }
        ClickType click = e.getClick();
        if (click != ClickType.LEFT && click != ClickType.RIGHT
                && click != ClickType.SHIFT_LEFT && click != ClickType.SHIFT_RIGHT) {
            return;
        }
        int slot = e.getRawSlot();

        if (holder.view == View.MENU) {
            switch (slot) {
                case SLOT_SEEDS -> later(() -> openCatalog(player, View.SEEDS, 0));
                case SLOT_ESSENCES -> later(() -> openCatalog(player, View.ESSENCES, 0));
                case SLOT_FARMLANDS -> later(() -> openCatalog(player, View.FARMLANDS, 0));
                case SLOT_INGREDIENTS -> later(() -> openCatalog(player, View.INGREDIENTS, 0));
                case SLOT_FURNACES -> later(() -> openCatalog(player, View.FURNACES, 0));
                case SLOT_TOOLS -> later(() -> openCatalog(player, View.TOOLS, 0));
                case SLOT_ARMOR -> later(() -> openCatalog(player, View.ARMOR, 0));
                case SLOT_COAL_FOOD -> later(() -> openCatalog(player, View.COAL_FOOD, 0));
                case SLOT_UTILITIES -> later(() -> openCatalog(player, View.UTILITIES, 0));
                case SLOT_BLOCKS -> later(() -> openCatalog(player, View.BLOCKS, 0));
                default -> { }
            }
            return;
        }

        int pages = Math.max(1, (holder.ids.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        if (slot == SLOT_BACK) {
            later(() -> openMenu(player));
        } else if (slot == SLOT_PREV && holder.page > 0) {
            later(() -> openCatalog(player, holder.view, holder.page - 1));
        } else if (slot == SLOT_NEXT && holder.page + 1 < pages) {
            later(() -> openCatalog(player, holder.view, holder.page + 1));
        } else if (slot < PAGE_SIZE) {
            give(player, holder, holder.page * PAGE_SIZE + slot);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) {
            e.setCancelled(true);
        }
    }

    private void later(Runnable action) {
        plugin.getServer().getScheduler().runTask(plugin, action);
    }

    private void give(Player player, Holder holder, int index) {
        if (index < 0 || index >= holder.ids.size()) {
            return;
        }
        String id = holder.ids.get(index);
        if (holder.view == View.COAL_FOOD) {
            if (id.endsWith("_coal")) {
                AgradditionsItems.CoalDef c = agradditions.getCoal(id);
                if (c != null) {
                    deliver(player, agradditions.createCoal(c.tier(), 1), c.displayName());
                }
            } else {
                AgradditionsItems.AppleDef a = agradditions.getApple(id);
                if (a != null) {
                    deliver(player, agradditions.createApple(a.tier(), 1), a.displayName());
                }
            }
            return;
        }
        if (holder.view == View.FURNACES) {
            EssenceFurnaceItems.Def def = furnaces.get(id);
            if (def != null) {
                deliver(player, furnaces.create(def.tier(), 1), def.displayName());
            }
            return;
        }
        if (holder.view == View.TOOLS || holder.view == View.ARMOR) {
            GearItems.Def def = gear.get(id);
            if (def != null) {
                deliver(player, gear.create(def.id()), def.displayName());
            }
            return;
        }
        if (holder.view == View.INGREDIENTS) {
            IngredientItems.Def ing = ingredients.get(id);
            if (ing != null) {
                deliver(player, ingredients.create(ing, 1), ing.displayName());
            }
            return;
        }
        if (holder.view == View.FARMLANDS) {
            FarmlandDefinition def = farmlandRegistry.get(id);
            if (def != null) {
                deliver(player, farmlandItem.create(def, 1), def.displayName());
            }
            return;
        }
        if (holder.view == View.UTILITIES || holder.view == View.BLOCKS) {
            UtilityItems.Def def = utilityItems.get(id);
            if (def != null) {
                deliver(player, utilityItems.create(def.id()), def.displayName());
            }
            return;
        }
        if (holder.view == View.ESSENCES) {
            TierItems.Def tierDef = tierItems.get(id);
            if (tierDef != null) {
                deliver(player, tierItems.create(tierDef, 1), tierDef.displayName());
                return;
            }
        }
        CropDefinition def = registry.byId(id);
        if (def == null) {
            return;
        }
        boolean seeds = holder.view == View.SEEDS;
        deliver(player, seeds ? seedItem.create(def, 1) : essenceItem.create(def, 1),
                seeds ? def.seedName() : def.displayName());
    }

    private static void deliver(Player player, ItemStack stack, String name) {
        for (ItemStack left : player.getInventory().addItem(stack).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), left);
        }
        player.sendActionBar(Component.text("Выдано: " + name, NamedTextColor.GREEN));
    }
}
