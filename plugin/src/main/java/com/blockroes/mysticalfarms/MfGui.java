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
 * Сундук-GUI команды /mf gui: меню категорий («Семена» / «Эссенции» / «Пашни») и постраничный каталог.
 * Клик по предмету каталога выдаёт 1 шт. Все клики и перетаскивания внутри GUI отменяются.
 *
 * <p>Раскладка меню (27 слотов): 11 — «Семена», 13 — «Эссенции», 15 — «Пашни», 22 — «Ингредиенты семян».
 *
 * <p>Раскладка каталога (54 слота): 0..44 — предметы (45 на страницу), нижний ряд 45..53 — навигация:
 * 45 — предыдущая страница, 49 — назад к категориям, 53 — следующая страница.
 */
public final class MfGui implements Listener {

    private static final String PERMISSION = "mysticalfarms.admin";

    public static final int PAGE_SIZE = 45;
    public static final int SLOT_PREV = 45;
    public static final int SLOT_BACK = 49;
    public static final int SLOT_NEXT = 53;
    private static final int MENU_SIZE = 27;
    private static final int SLOT_SEEDS = 11;
    private static final int SLOT_ESSENCES = 13;
    private static final int SLOT_FARMLANDS = 15;
    private static final int SLOT_INGREDIENTS = 22;

    /** Какой экран GUI открыт. */
    public enum View { MENU, SEEDS, ESSENCES, FARMLANDS, INGREDIENTS }

    /** Владелец инвентаря GUI: хранит экран, страницу и ключи (культур или пашен) каталога. */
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

    public MfGui(MysticalFarmsPlugin plugin, CropRegistry registry, SeedItem seedItem, EssenceItem essenceItem,
                 FarmlandRegistry farmlandRegistry, FarmlandItem farmlandItem, TierItems tierItems,
                 IngredientItems ingredients) {
        this.plugin = plugin;
        this.registry = registry;
        this.seedItem = seedItem;
        this.essenceItem = essenceItem;
        this.farmlandRegistry = farmlandRegistry;
        this.farmlandItem = farmlandItem;
        this.tierItems = tierItems;
        this.ingredients = ingredients;
    }

    /** Открывает игроку меню категорий. */
    public void open(Player player) {
        openMenu(player);
    }

    // ---------- построение экранов ----------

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
        inv.setItem(SLOT_INGREDIENTS, icon(ingredientIcon, "Ингредиенты семян", NamedTextColor.LIGHT_PURPLE,
                "Предметов: " + ingredients.ids().size(), "Нажмите, чтобы открыть каталог"));
        player.openInventory(inv);
    }

    private static String title(View view) {
        return switch (view) {
            case SEEDS -> "Семена";
            case ESSENCES -> "Эссенции";
            case FARMLANDS -> "Пашни";
            case INGREDIENTS -> "Ингредиенты";
            default -> "MysticalFarms";
        };
    }

    private void openCatalog(Player player, View view, int requestedPage) {
        List<String> ids = new ArrayList<>();
        if (view == View.INGREDIENTS) {
            ids.addAll(ingredients.ids());
        } else if (view == View.FARMLANDS) {
            // динамически из реестра: новые типы из farmlands в config.yml появятся сами после /mf reload
            for (FarmlandDefinition def : farmlandRegistry.all()) {
                ids.add(def.id());
            }
        } else {
            if (view == View.ESSENCES) {
                // тировые эссенции и Камень инфузии — в начале каталога эссенций
                ids.addAll(tierItems.ids());
            }
            for (CropDefinition def : registry.all()) {
                ids.add(def.id());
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
            if (view == View.INGREDIENTS) {
                IngredientItems.Def ing = ingredients.get(ids.get(index));
                if (ing == null) {
                    continue;
                }
                ItemStack ingStack = ingredients.create(ing, 1);
                ItemMeta ingMeta = ingStack.getItemMeta();
                List<Component> ingLore = ingMeta.lore() == null ? new ArrayList<>() : new ArrayList<>(ingMeta.lore());
                ingLore.add(line("Ключ: " + ing.id(), NamedTextColor.DARK_GRAY));
                ingLore.add(line("Клик — получить 1 шт.", NamedTextColor.YELLOW));
                ingMeta.lore(ingLore);
                ingStack.setItemMeta(ingMeta);
                inv.setItem(slot, ingStack);
                continue;
            }
            if (view == View.FARMLANDS) {
                FarmlandDefinition def = farmlandRegistry.get(ids.get(index));
                if (def == null) {
                    continue;
                }
                // настоящий предмет пашни: кастомная модель, русское имя и лор с модификаторами
                ItemStack stack = farmlandItem.create(def, 1);
                ItemMeta meta = stack.getItemMeta();
                List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
                lore.add(line("Ключ: " + def.id(), NamedTextColor.DARK_GRAY));
                lore.add(line("Клик — получить 1 шт.", NamedTextColor.YELLOW));
                meta.lore(lore);
                stack.setItemMeta(meta);
                inv.setItem(slot, stack);
                continue;
            }
            TierItems.Def tierDef = view == View.ESSENCES ? tierItems.get(ids.get(index)) : null;
            if (tierDef != null) {
                ItemStack tierStack = tierItems.create(tierDef, 1);
                ItemMeta tierMeta = tierStack.getItemMeta();
                List<Component> tierLore = tierMeta.lore() == null ? new ArrayList<>() : new ArrayList<>(tierMeta.lore());
                tierLore.add(line("Ключ: " + tierDef.id(), NamedTextColor.DARK_GRAY));
                tierLore.add(line("Клик — получить 1 шт.", NamedTextColor.YELLOW));
                tierMeta.lore(tierLore);
                tierStack.setItemMeta(tierMeta);
                inv.setItem(slot, tierStack);
                continue;
            }
            CropDefinition def = registry.byId(ids.get(index));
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

    // ---------- события ----------

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Holder holder)) {
            return;
        }
        // внутри GUI ничего нельзя ни забрать, ни положить (в том числе шифтом из своего инвентаря)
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
            if (slot == SLOT_SEEDS) {
                later(() -> openCatalog(player, View.SEEDS, 0));
            } else if (slot == SLOT_ESSENCES) {
                later(() -> openCatalog(player, View.ESSENCES, 0));
            } else if (slot == SLOT_FARMLANDS) {
                later(() -> openCatalog(player, View.FARMLANDS, 0));
            } else if (slot == SLOT_INGREDIENTS) {
                later(() -> openCatalog(player, View.INGREDIENTS, 0));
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

    /** Открываем следующий экран на следующем тике — нельзя менять инвентарь прямо из обработчика клика. */
    private void later(Runnable action) {
        plugin.getServer().getScheduler().runTask(plugin, action);
    }

    private void give(Player player, Holder holder, int index) {
        if (index < 0 || index >= holder.ids.size()) {
            return;
        }
        String id = holder.ids.get(index);
        if (holder.view == View.INGREDIENTS) {
            IngredientItems.Def ing = ingredients.get(id);
            if (ing != null) {
                deliver(player, ingredients.create(ing, 1), ing.displayName());
            }
            return;
        }
        if (holder.view == View.FARMLANDS) {
            FarmlandDefinition def = farmlandRegistry.get(id);
            if (def == null) {
                return;
            }
            deliver(player, farmlandItem.create(def, 1), def.displayName());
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

    /** Кладёт предмет игроку (при полном инвентаре — под ноги) и пишет подтверждение в actionbar. */
    private static void deliver(Player player, ItemStack stack, String name) {
        for (ItemStack left : player.getInventory().addItem(stack).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), left);
        }
        player.sendActionBar(Component.text("Выдано: " + name, NamedTextColor.GREEN));
    }
}


