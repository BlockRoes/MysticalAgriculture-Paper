package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;

/**
 * Рецепты Mystical Agradditions 1.21 на верстаке:
 * <ul>
 *   <li>Тировый уголь (6 рецептов, бесформенно): 1 × обычный {@link Material#COAL} + 2 × тировая эссенция
 *       ({@code inferium..insanium}).</li>
 *   <li>Тировые яблоки (6 рецептов, крест 3×3): 4 × тировая эссенция крестом (слоты 1,3,5,7)
 *       + 1 × {@link Material#GOLDEN_APPLE} в центре (слот 4).</li>
 * </ul>
 */
public final class AgradditionsRecipes implements Listener {

    private static final int[] CORNERS = {0, 2, 6, 8};
    private static final int[] CROSS = {1, 3, 5, 7};
    private static final int CENTER = 4;

    private final MysticalFarmsPlugin plugin;
    private final TierItems tierItems;
    private final AgradditionsItems agrItems;
    private NamespacedKey coalKey;
    private NamespacedKey appleKey;
    private final List<NamespacedKey> keys = new ArrayList<>();

    public AgradditionsRecipes(MysticalFarmsPlugin plugin, TierItems tierItems, AgradditionsItems agrItems) {
        this.plugin = plugin;
        this.tierItems = tierItems;
        this.agrItems = agrItems;
    }

    public int register() {
        unregister();

        coalKey = new NamespacedKey(plugin, "mf_agr_essence_coal");
        ShapelessRecipe coalRecipe = new ShapelessRecipe(coalKey, new ItemStack(Material.COAL));
        coalRecipe.addIngredient(1, Material.COAL);
        coalRecipe.addIngredient(2, Material.SUGAR);
        Bukkit.removeRecipe(coalKey);
        Bukkit.addRecipe(coalRecipe);
        keys.add(coalKey);

        appleKey = new NamespacedKey(plugin, "mf_agr_essence_apple");
        ShapedRecipe appleRecipe = new ShapedRecipe(appleKey, new ItemStack(Material.APPLE));
        appleRecipe.shape(" S ", "SGS", " S ");
        appleRecipe.setIngredient('S', Material.SUGAR);
        appleRecipe.setIngredient('G', Material.GOLDEN_APPLE);
        Bukkit.removeRecipe(appleKey);
        Bukkit.addRecipe(appleRecipe);
        keys.add(appleKey);

        return keys.size();
    }

    public void unregister() {
        for (NamespacedKey k : keys) {
            Bukkit.removeRecipe(k);
        }
        keys.clear();
    }

    /** 6 тировых углей + 6 тировых яблок = 12 рецептов. */
    public static int recipeCount() {
        return 12;
    }

    private static boolean empty(ItemStack s) {
        return s == null || s.getType().isAir() || s.getAmount() <= 0;
    }

    private static boolean isPlain(ItemStack s, Material mat) {
        return !empty(s) && s.getType() == mat && !s.hasItemMeta();
    }

    private ItemStack matchCoal(ItemStack[] m) {
        if (m == null) {
            return null;
        }
        int coals = 0;
        int essences = 0;
        String tier = null;
        for (ItemStack s : m) {
            if (empty(s)) {
                continue;
            }
            if (isPlain(s, Material.COAL)) {
                coals++;
                continue;
            }
            String t = tierItems.tierOf(s);
            if (t == null || agrItems.getCoal(t) == null) {
                return null;
            }
            if (tier != null && !tier.equals(t)) {
                return null;
            }
            tier = t;
            essences++;
        }
        if (coals == 1 && essences == 2 && tier != null) {
            return agrItems.createCoal(tier, 1);
        }
        return null;
    }

    private ItemStack matchApple(ItemStack[] m) {
        if (m == null || m.length != 9) {
            return null;
        }
        for (int i : CORNERS) {
            if (!empty(m[i])) {
                return null;
            }
        }
        if (!isPlain(m[CENTER], Material.GOLDEN_APPLE)) {
            return null;
        }
        String tier = null;
        for (int i : CROSS) {
            String t = empty(m[i]) ? null : tierItems.tierOf(m[i]);
            if (t == null || agrItems.getApple(t) == null) {
                return null;
            }
            if (tier != null && !tier.equals(t)) {
                return null;
            }
            tier = t;
        }
        return tier == null ? null : agrItems.createApple(tier, 1);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepare(PrepareItemCraftEvent event) {
        Recipe recipe = event.getRecipe();
        if (!(recipe instanceof Keyed keyed)) {
            return;
        }
        NamespacedKey k = keyed.getKey();
        CraftingInventory inv = event.getInventory();
        if (k.equals(coalKey)) {
            inv.setResult(matchCoal(inv.getMatrix()));
        } else if (k.equals(appleKey)) {
            inv.setResult(matchApple(inv.getMatrix()));
        }
    }
}
