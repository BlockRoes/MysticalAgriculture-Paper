package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;

/**
 * Крафт тировых эссенций и кристаллов инфузии по оригиналу Mystical Agriculture 1.21:
 * <ul>
 *   <li>Prudentium / Tercium / Imperium / Supremium: 4 × эссенция предыдущего тира крестом (слоты 1,3,5,7)
 *       + {@code infusion_crystal} или {@code master_infusion_crystal} в центре (слот 4);</li>
 *   <li>Кристалл инфузии ({@code infusion_crystal}, 1000 использований): 4 × Инфериевая по углам (0,2,6,8)
 *       + 4 × Осколок процветания крестом (1,3,5,7) + Алмаз в центре (4);</li>
 *   <li>Мастер-кристалл инфузии ({@code master_infusion_crystal}, бесконечный): 4 × Супремиевая по углам (0,2,6,8)
 *       + 4 × Осколок процветания крестом (1,3,5,7) + Супремиевый самоцвет в центре (4).</li>
 * </ul>
 * При крафте тировых эссенций обычный Кристалл инфузии возвращается в центр с −1 прочностью за крафт и ломается
 * при нуле (с {@link Sound#ENTITY_ITEM_BREAK}), а Мастер-кристалл возвращается без износа.
 */
public final class TierRecipes implements Listener {

    private static final int[] CROSS = {1, 3, 5, 7};
    private static final int[] CORNERS = {0, 2, 6, 8};
    private static final int CENTER = 4;

    private enum CenterAction { CONSUME, DAMAGE_CRYSTAL, KEEP_MASTER }

    /** Определённый по сетке рецепт: id результата, расходуются ли углы и как обрабатывается центр. */
    private record Match(String resultId, boolean consumeCorners, CenterAction centerAction) { }

    private final MysticalFarmsPlugin plugin;
    private final TierItems items;
    private final IngredientItems ingredients;
    private final List<NamespacedKey> keys = new ArrayList<>();

    public TierRecipes(MysticalFarmsPlugin plugin, TierItems items, IngredientItems ingredients) {
        this.plugin = plugin;
        this.items = items;
        this.ingredients = ingredients;
    }

    /** Регистрирует Bukkit-шаблоны. Возвращает число шаблонов. */
    public int register() {
        unregister();
        addCross("tier_cross_center", Material.SUGAR, Material.SUGAR);
        addFull("tier_infusion_crystal", Material.SUGAR, Material.DIAMOND);
        addFull("tier_master_infusion_crystal", Material.SUGAR, Material.SUGAR);
        return keys.size();
    }

    private void addCross(String name, Material cross, Material center) {
        NamespacedKey key = new NamespacedKey(plugin, name);
        ShapedRecipe recipe = new ShapedRecipe(key, new ItemStack(Material.SUGAR));
        recipe.shape(" S ", "SCS", " S ");
        recipe.setIngredient('S', cross);
        recipe.setIngredient('C', center);
        Bukkit.removeRecipe(key);
        Bukkit.addRecipe(recipe);
        keys.add(key);
    }

    private void addFull(String name, Material outer, Material center) {
        NamespacedKey key = new NamespacedKey(plugin, name);
        ShapedRecipe recipe = new ShapedRecipe(key, new ItemStack(Material.SUGAR));
        recipe.shape("SSS", "SCS", "SSS");
        recipe.setIngredient('S', outer);
        recipe.setIngredient('C', center);
        Bukkit.removeRecipe(key);
        Bukkit.addRecipe(recipe);
        keys.add(key);
    }

    public void unregister() {
        for (NamespacedKey key : keys) {
            Bukkit.removeRecipe(key);
        }
        keys.clear();
    }

    /** Число настоящих рецептов игры (7 штук: 5 тировых эссенций Prudentium..Insanium + 2 кристалла инфузии). */
    public static int recipeCount() {
        return 7;
    }

    private boolean isOurs(Recipe recipe) {
        return recipe instanceof Keyed keyed && keys.contains(keyed.getKey());
    }

    private static boolean empty(ItemStack s) {
        return s == null || s.getType().isAir() || s.getAmount() <= 0;
    }

    private static boolean isPlainMaterial(ItemStack s, Material mat) {
        return !empty(s) && s.getType() == mat && !s.hasItemMeta();
    }

    /** Определяет рецепт по сетке 3x3; null — не подходит. */
    private Match match(ItemStack[] m) {
        if (m == null || m.length != 9) {
            return null;
        }
        boolean allCornersEmpty = true;
        boolean allCornersFilled = true;
        for (int i : CORNERS) {
            if (empty(m[i])) {
                allCornersFilled = false;
            } else {
                allCornersEmpty = false;
            }
        }
        ItemStack c = m[CENTER];
        if (empty(c)) {
            return null;
        }

        // 1) Тировые эссенции: пустые углы + 4 эссенции предыдущего тира крестом + кристалл в центре
        if (allCornersEmpty) {
            String tier = null;
            for (int i : CROSS) {
                String t = empty(m[i]) ? null : items.tierOf(m[i]);
                if (t == null || (tier != null && !tier.equals(t))) {
                    return null;
                }
                tier = t;
            }
            CenterAction action;
            if (items.isMasterInfusionCrystal(c)) {
                action = CenterAction.KEEP_MASTER;
            } else if (items.isInfusionCrystal(c) && items.getUsesLeft(c) > 0) {
                action = CenterAction.DAMAGE_CRYSTAL;
            } else {
                return null;
            }
            return switch (tier) {
                case "inferium" -> new Match("prudentium", false, action);
                case "prudentium" -> new Match("tercium", false, action);
                case "tercium" -> new Match("imperium", false, action);
                case "imperium" -> new Match("supremium", false, action);
                case "supremium" -> new Match("insanium", false, action);
                default -> null;
            };
        }

        // 2) Кристаллы инфузии: 4 эссенции по углам + 4 prosperity_shard крестом + алмаз / supremium_gemstone в центре
        if (allCornersFilled) {
            for (int i : CROSS) {
                if (empty(m[i]) || !"prosperity_shard".equals(ingredients.ingredientId(m[i]))) {
                    return null;
                }
            }
            String cornerTier = null;
            for (int i : CORNERS) {
                String t = items.tierOf(m[i]);
                if (t == null || (cornerTier != null && !cornerTier.equals(t))) {
                    return null;
                }
                cornerTier = t;
            }
            if ("inferium".equals(cornerTier) && isPlainMaterial(c, Material.DIAMOND)) {
                return new Match(TierItems.INFUSION_CRYSTAL, true, CenterAction.CONSUME);
            }
            if ("supremium".equals(cornerTier) && "supremium_gemstone".equals(ingredients.ingredientId(c))) {
                return new Match(TierItems.MASTER_INFUSION_CRYSTAL, true, CenterAction.CONSUME);
            }
        }
        return null;
    }

    private ItemStack resultOf(Match match) {
        TierItems.Def def = items.get(match.resultId());
        return def == null ? null : items.create(def, 1);
    }

    /** Сколько раз можно скрафтить по текущей сетке (с учётом оставшейся прочности Кристалла инфузии). */
    private int maxCrafts(ItemStack[] m, Match match) {
        int n = Integer.MAX_VALUE;
        for (int i : CROSS) {
            n = Math.min(n, m[i].getAmount());
        }
        if (match.consumeCorners()) {
            for (int i : CORNERS) {
                n = Math.min(n, m[i].getAmount());
            }
        }
        if (match.centerAction() == CenterAction.CONSUME) {
            n = Math.min(n, m[CENTER].getAmount());
        } else if (match.centerAction() == CenterAction.DAMAGE_CRYSTAL) {
            n = Math.min(n, items.getUsesLeft(m[CENTER]));
        }
        return Math.max(0, n);
    }

    // ---------- события ----------

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepare(PrepareItemCraftEvent e) {
        CraftingInventory inv = e.getInventory();
        ItemStack[] m = inv.getMatrix();
        if (isOurs(e.getRecipe())) {
            Match match = match(m);
            inv.setResult(match == null ? null : resultOf(match));
            return;
        }
        // эссенции/кристаллы MysticalFarms не годятся как обычный сахар в ванильных рецептах
        if (e.getRecipe() != null) {
            for (ItemStack s : m) {
                if (!empty(s) && items.isMfEssence(s)) {
                    inv.setResult(null);
                    return;
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCraft(CraftItemEvent e) {
        if (!isOurs(e.getRecipe())) {
            return;
        }
        CraftingInventory inv = e.getInventory();
        ItemStack[] m = inv.getMatrix();
        Match match = match(m);
        if (match == null) {
            // Официальные рецепты из эссенций в форме креста или 3×3 (снег, уголь и т.д.) обработает SeedRecipes (HIGHEST)
            return;
        }
        // выдачу делаем вручную: так кристалл корректно возвращается с −1 прочностью (или без износа) при любом клике
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }
        ItemStack one = resultOf(match);
        if (one == null) {
            return;
        }
        int available = maxCrafts(m, match);
        if (available <= 0) {
            inv.setResult(null);
            return;
        }

        ClickType click = e.getClick();
        int crafts = 0;
        if (click == ClickType.LEFT || click == ClickType.RIGHT) {
            ItemStack cursor = player.getItemOnCursor();
            if (empty(cursor)) {
                player.setItemOnCursor(one);
                crafts = 1;
            } else if (cursor.isSimilar(one) && cursor.getAmount() < cursor.getMaxStackSize()) {
                cursor.setAmount(cursor.getAmount() + 1);
                player.setItemOnCursor(cursor);
                crafts = 1;
            }
        } else if (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) {
            int fit = Math.min(available, freeSpace(player, one));
            if (fit > 0) {
                int remaining = fit;
                int maxStack = Math.max(1, one.getMaxStackSize());
                while (remaining > 0) {
                    int batch = Math.min(remaining, maxStack);
                    ItemStack give = one.clone();
                    give.setAmount(batch);
                    for (ItemStack left : player.getInventory().addItem(give).values()) {
                        player.getWorld().dropItemNaturally(player.getLocation(), left);
                    }
                    remaining -= batch;
                }
                crafts = fit;
            }
        } else if (click == ClickType.NUMBER_KEY) {
            int slot = e.getHotbarButton();
            if (slot >= 0 && slot < 9 && empty(player.getInventory().getItem(slot))) {
                player.getInventory().setItem(slot, one);
                crafts = 1;
            }
        } else if (click == ClickType.SWAP_OFFHAND) {
            if (empty(player.getInventory().getItemInOffHand())) {
                player.getInventory().setItemInOffHand(one);
                crafts = 1;
            }
        } else if (click == ClickType.DROP || click == ClickType.CONTROL_DROP) {
            if (empty(player.getItemOnCursor())) {
                player.getWorld().dropItemNaturally(player.getLocation(), one);
                crafts = 1;
            }
        }
        if (crafts <= 0) {
            return;
        }

        for (int i : CROSS) {
            m[i] = shrink(m[i], crafts);
        }
        if (match.consumeCorners()) {
            for (int i : CORNERS) {
                m[i] = shrink(m[i], crafts);
            }
        }
        boolean crystalBroke = false;
        if (match.centerAction() == CenterAction.CONSUME) {
            m[CENTER] = shrink(m[CENTER], crafts);
        } else if (match.centerAction() == CenterAction.DAMAGE_CRYSTAL) {
            int nextUses = items.getUsesLeft(m[CENTER]) - crafts;
            if (nextUses <= 0) {
                m[CENTER] = null;
                crystalBroke = true;
            } else {
                m[CENTER] = items.withUsesLeft(m[CENTER], nextUses);
            }
        }
        // CenterAction.KEEP_MASTER: Мастер-кристалл инфузии остаётся в сетке без изменений

        inv.setMatrix(m);
        Match next = match(inv.getMatrix());
        inv.setResult(next == null ? null : resultOf(next));
        if (crystalBroke) {
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 1.0f, 1.0f);
        } else {
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.2f);
        }
        Bukkit.getScheduler().runTask(plugin, player::updateInventory);
    }

    private static ItemStack shrink(ItemStack s, int by) {
        int left = s.getAmount() - by;
        if (left <= 0) {
            return null;
        }
        ItemStack copy = s.clone();
        copy.setAmount(left);
        return copy;
    }

    /** Сколько штук stack поместится в основной инвентарь игрока (хотбар + 27 слотов). */
    private static int freeSpace(Player player, ItemStack stack) {
        int space = 0;
        int max = Math.max(1, stack.getMaxStackSize());
        for (ItemStack s : player.getInventory().getStorageContents()) {
            if (empty(s)) {
                space += max;
            } else if (s.isSimilar(stack)) {
                space += Math.max(0, max - s.getAmount());
            }
        }
        return space;
    }
}
