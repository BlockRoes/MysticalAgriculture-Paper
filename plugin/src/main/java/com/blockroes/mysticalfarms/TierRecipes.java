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
 * Крафт тировых эссенций и Камня инфузии (крест 4 эссенции по слотам 1,3,5,7 сетки 3x3, центр — слот 4):
 * <ul>
 *   <li>Prudentium: 4 × Inferium, центр пуст (или Камень инфузии);</li>
 *   <li>Камень инфузии: 4 × Prudentium + алмаз в центре;</li>
 *   <li>Tercium: 4 × Prudentium + Камень инфузии; Imperium: 4 × Tercium + камень; Supremium: 4 × Imperium + камень.</li>
 * </ul>
 * В Bukkit регистрируются три «шаблона» (крест из сахара с пустым / сахарным / алмазным центром), а настоящий
 * результат и проверку PDC делает слушатель: обычный сахар ничего не скрафтит. Камень инфузии при крафте
 * не расходуется (ни по обычному клику, ни по shift-клику) — результат выдаётся вручную.
 */
public final class TierRecipes implements Listener {

    private static final int[] CROSS = {1, 3, 5, 7};
    private static final int[] CORNERS = {0, 2, 6, 8};
    private static final int CENTER = 4;

    /** Определённый по сетке рецепт: id результата и расходуется ли центральный предмет (алмаз). */
    private record Match(String resultId, boolean consumeCenter) { }

    private final MysticalFarmsPlugin plugin;
    private final TierItems items;
    private final List<NamespacedKey> keys = new ArrayList<>();

    public TierRecipes(MysticalFarmsPlugin plugin, TierItems items) {
        this.plugin = plugin;
        this.items = items;
    }

    /** Регистрирует Bukkit-шаблоны. Возвращает число шаблонов. */
    public int register() {
        unregister();
        add("tier_cross_empty", Material.SUGAR, null);
        add("tier_cross_center", Material.SUGAR, Material.SUGAR);
        add("tier_cross_diamond", Material.SUGAR, Material.DIAMOND);
        return keys.size();
    }

    private void add(String name, Material cross, Material center) {
        NamespacedKey key = new NamespacedKey(plugin, name);
        ShapedRecipe recipe = new ShapedRecipe(key, new ItemStack(Material.SUGAR));
        recipe.shape(" S ", center == null ? "S S" : "SCS", " S ");
        recipe.setIngredient('S', cross);
        if (center != null) {
            recipe.setIngredient('C', center);
        }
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

    /** Число настоящих рецептов игры (5 штук). */
    public static int recipeCount() {
        return 5;
    }

    private boolean isOurs(Recipe recipe) {
        return recipe instanceof Keyed keyed && keys.contains(keyed.getKey());
    }

    private static boolean empty(ItemStack s) {
        return s == null || s.getType().isAir() || s.getAmount() <= 0;
    }

    /** Определяет рецепт по сетке 3x3; null — не подходит. */
    private Match match(ItemStack[] m) {
        if (m == null || m.length != 9) {
            return null;
        }
        for (int i : CORNERS) {
            if (!empty(m[i])) {
                return null;
            }
        }
        String tier = null;
        for (int i : CROSS) {
            String t = empty(m[i]) ? null : items.tierOf(m[i]);
            if (t == null || (tier != null && !tier.equals(t))) {
                return null;
            }
            tier = t;
        }
        ItemStack c = m[CENTER];
        boolean none = empty(c);
        boolean stone = !none && items.isStone(c);
        boolean diamond = !none && !stone && c.getType() == Material.DIAMOND && !c.hasItemMeta();
        switch (tier) {
            case "inferium":
                return none || stone ? new Match("prudentium", false) : null;
            case "prudentium":
                if (diamond) {
                    return new Match(TierItems.INFUSION_STONE, true);
                }
                return stone ? new Match("tercium", false) : null;
            case "tercium":
                return stone ? new Match("imperium", false) : null;
            case "imperium":
                return stone ? new Match("supremium", false) : null;
            default:
                return null;
        }
    }

    private ItemStack resultOf(Match match) {
        TierItems.Def def = items.get(match.resultId());
        return def == null ? null : items.create(def, 1);
    }

    /** Сколько раз можно скрафтить по текущей сетке (минимум среди ингредиентов, которые расходуются). */
    private int maxCrafts(ItemStack[] m, Match match) {
        int n = Integer.MAX_VALUE;
        for (int i : CROSS) {
            n = Math.min(n, m[i].getAmount());
        }
        if (match.consumeCenter()) {
            n = Math.min(n, m[CENTER].getAmount());
        }
        return n;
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
        // эссенции/камень MysticalFarms не годятся как обычный сахар в ванильных рецептах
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
            // Официальные рецепты из эссенций в форме креста (снег, пурпур, гранит и т.д.) обработает SeedRecipes (HIGHEST)
            return;
        }
        // выдачу делаем вручную: так камень инфузии точно остаётся в сетке при любом клике
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }
        ItemStack one = resultOf(match);
        if (one == null) {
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
            int want = maxCrafts(m, match);
            int fit = Math.min(want, freeSpace(player, one));
            if (fit > 0) {
                ItemStack give = one.clone();
                give.setAmount(fit);
                for (ItemStack left : player.getInventory().addItem(give).values()) {
                    // сюда не должны попасть: место посчитано заранее; на всякий случай не теряем предмет
                    player.getWorld().dropItemNaturally(player.getLocation(), left);
                }
                crafts = fit;
            }
        } else if (click == ClickType.NUMBER_KEY) {
            int slot = e.getHotbarButton();
            if (slot >= 0 && slot < 9 && empty(player.getInventory().getItem(slot))) {
                player.getInventory().setItem(slot, one);
                crafts = 1;
            }
        }
        if (crafts <= 0) {
            return;
        }
        for (int i : CROSS) {
            m[i] = shrink(m[i], crafts);
        }
        if (match.consumeCenter()) {
            m[CENTER] = shrink(m[CENTER], crafts);
        }
        // Камень инфузии (center) в других рецептах не трогаем — остаётся в сетке
        inv.setMatrix(m);
        Match next = match(inv.getMatrix());
        inv.setResult(next == null ? null : resultOf(next));
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.2f);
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
        int max = stack.getMaxStackSize();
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
