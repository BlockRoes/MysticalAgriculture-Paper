package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Рецепты тировых печей (5), инструментов (25), луков/арбалетов (12) и брони (20) на верстаке 3×3:
 * <ul>
 *   <li>Печи: {@code " E " / "IFI" / " G "} — сверху эссенция тира, по бокам слитки тира,
 *       снизу самоцвет тира, в центре предыдущая печь (обычная для Инфериевой).</li>
 *   <li>Инструменты, луки, арбалеты и броня (Inferium..Supremium): {@code " G " / "ISI" / " G "} —
 *       сверху и снизу самоцвет тира, по бокам слитки тира, в центре предмет предыдущего тира
 *       (алмазный / ванильный лук / арбалет для Инфериевого).</li>
 *   <li>Пробуждённый Супремиевый лук / арбалет: {@code " E " / "ISI" / " E "} — сверху и снизу
 *       Инсаниумовая эссенция, по бокам Супремиевые слитки, в центре Супремиевый лук / арбалет.</li>
 * </ul>
 * Зачарования с центрального предмета переносятся на улучшенный.
 */
public final class GearRecipes implements Listener {

    private static final int[] CORNERS = {0, 2, 6, 8};
    private static final int TOP = 1;
    private static final int LEFT = 3;
    private static final int CENTER = 4;
    private static final int RIGHT = 5;
    private static final int BOTTOM = 7;

    private final MysticalFarmsPlugin plugin;
    private final TierItems tierItems;
    private final IngredientItems ingredients;
    private final EssenceFurnaceItems furnaces;
    private final GearItems gear;
    private final List<NamespacedKey> keys = new ArrayList<>();

    public GearRecipes(MysticalFarmsPlugin plugin, TierItems tierItems, IngredientItems ingredients,
                       EssenceFurnaceItems furnaces, GearItems gear) {
        this.plugin = plugin;
        this.tierItems = tierItems;
        this.ingredients = ingredients;
        this.furnaces = furnaces;
        this.gear = gear;
    }

    /** Регистрирует Bukkit-шаблоны. Возвращает число шаблонов. */
    public int register() {
        unregister();
        // Шаблон печей: SUGAR крестом + FURNACE в центре
        addCross("mf_furnace_upgrade", Material.FURNACE);
        // Шаблоны инструментов, луков, арбалетов и брони: SUGAR крестом + базовый предмет в центре
        Set<Material> centers = EnumSet.noneOf(Material.class);
        for (GearItems.Piece p : GearItems.Piece.values()) {
            centers.add(p.diamondBase);
        }
        for (Material center : centers) {
            addCross("mf_gear_" + center.name().toLowerCase(), center);
        }
        return keys.size();
    }

    private void addCross(String name, Material center) {
        NamespacedKey key = new NamespacedKey(plugin, name);
        ShapedRecipe recipe = new ShapedRecipe(key, new ItemStack(center));
        recipe.shape(" S ", "SCS", " S ");
        recipe.setIngredient('S', Material.SUGAR);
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

    /** Число реальных рецептов (5 печей + 25 инструментов + 6 луков + 6 арбалетов + 20 брони = 62). */
    public static int recipeCount() {
        return 62;
    }

    private boolean isOurs(Recipe recipe) {
        return recipe instanceof Keyed keyed && keys.contains(keyed.getKey());
    }

    private static boolean empty(ItemStack s) {
        return s == null || s.getType().isAir() || s.getAmount() <= 0;
    }

    private ItemStack match(ItemStack[] m) {
        if (m == null || m.length != 9) {
            return null;
        }
        for (int i : CORNERS) {
            if (!empty(m[i])) {
                return null;
            }
        }
        if (empty(m[TOP]) || empty(m[LEFT]) || empty(m[CENTER]) || empty(m[RIGHT]) || empty(m[BOTTOM])) {
            return null;
        }
        String leftId = ingredients.ingredientId(m[LEFT]);
        String rightId = ingredients.ingredientId(m[RIGHT]);
        if (leftId == null || !leftId.equals(rightId) || !leftId.endsWith("_ingot")) {
            return null;
        }
        ItemStack center = m[CENTER];

        // 0) Пробуждённый Супремиевый лук / арбалет:
        //    сверху и снизу Инсаниумовая эссенция, по бокам Супремиевые слитки, в центре Супремиевый лук/арбалет
        if ("supremium_ingot".equals(leftId)
                && "insanium".equals(tierItems.tierEssenceId(m[TOP]))
                && "insanium".equals(tierItems.tierEssenceId(m[BOTTOM]))) {
            String centerGear = gear.gearId(center);
            if ("supremium_bow".equals(centerGear) || "supremium_crossbow".equals(centerGear)) {
                String suffix = "supremium_bow".equals(centerGear) ? "bow" : "crossbow";
                ItemStack result = gear.create(GearItems.AWAKENED_SUPREMIUM + "_" + suffix);
                if (result != null && center.hasItemMeta()) {
                    transferEnchants(center, result);
                }
                return result;
            }
            return null;
        }

        String bottomId = ingredients.ingredientId(m[BOTTOM]);
        if (bottomId == null || !bottomId.endsWith("_gemstone")) {
            return null;
        }
        String tier = leftId.substring(0, leftId.length() - "_ingot".length());
        if (!bottomId.equals(tier + "_gemstone")) {
            return null;
        }
        int tierIdx = TierItems.TIERS.indexOf(tier);
        if (tierIdx < 0) {
            return null;
        }

        // 1) Печи: сверху эссенция того же тира, в центре предыдущая печь
        if (center.getType() == Material.FURNACE) {
            String topTier = tierItems.tierOf(m[TOP]);
            if (!tier.equals(topTier)) {
                return null;
            }
            if (tierIdx == 0) {
                return furnaces.isVanillaFurnace(center) ? furnaces.create(tier, 1) : null;
            }
            String prevTier = TierItems.TIERS.get(tierIdx - 1);
            return prevTier.equals(furnaces.tierId(center)) ? furnaces.create(tier, 1) : null;
        }

        // 2) Инструменты, луки, арбалеты и броня: сверху тоже самоцвет этого тира, в центре предмет предыдущего тира
        String topId = ingredients.ingredientId(m[TOP]);
        if (!bottomId.equals(topId)) {
            return null;
        }
        for (GearItems.Piece p : GearItems.Piece.values()) {
            if (center.getType() != p.diamondBase) {
                continue;
            }
            boolean matchesCenter;
            if (tierIdx == 0) {
                matchesCenter = gear.isPlainVanillaBase(center, p.diamondBase);
            } else {
                String expectedPrev = TierItems.TIERS.get(tierIdx - 1) + "_" + p.key;
                matchesCenter = expectedPrev.equals(gear.gearId(center));
            }
            if (!matchesCenter) {
                return null;
            }
            ItemStack result = gear.create(tier + "_" + p.key);
            if (result != null && center.hasItemMeta()) {
                transferEnchants(center, result);
            }
            return result;
        }
        return null;
    }

    private static void transferEnchants(ItemStack source, ItemStack target) {
        Map<Enchantment, Integer> enchants = source.getEnchantments();
        if (enchants.isEmpty()) {
            return;
        }
        ItemMeta meta = target.getItemMeta();
        for (Map.Entry<Enchantment, Integer> e : enchants.entrySet()) {
            meta.addEnchant(e.getKey(), e.getValue(), true);
        }
        target.setItemMeta(meta);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepare(PrepareItemCraftEvent event) {
        if (!isOurs(event.getRecipe())) {
            return;
        }
        CraftingInventory inv = event.getInventory();
        inv.setResult(match(inv.getMatrix()));
    }
}
