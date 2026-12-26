package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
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
 * Рецепты леек, серпов, кос, ускорителей, пакселей, удочек и ножниц.
 * Пробуждение без алтаря заменено верстаком: центральный предмет предыдущего тира,
 * пробуждённые слитки/самоцветы и по одной эссенции воздуха, земли, воды и огня.
 * Оригинал тратит по 40 каждой эссенции, но сетка верстака столько не вмещает.
 */
public final class UtilityRecipes implements Listener {

    private final MysticalFarmsPlugin plugin;
    private final UtilityItems items;
    private final IngredientItems ingredients;
    private final GearItems gear;
    private final EssenceItem essences;
    private final TierItems tierItems;
    private final List<NamespacedKey> keys = new ArrayList<>();

    public UtilityRecipes(MysticalFarmsPlugin plugin, UtilityItems items, IngredientItems ingredients,
                          GearItems gear, EssenceItem essences, TierItems tierItems) {
        this.plugin = plugin;
        this.items = items;
        this.ingredients = ingredients;
        this.gear = gear;
        this.essences = essences;
        this.tierItems = tierItems;
    }

    public int register() {
        unregister();
        dummyShaped("mf_util_can", Material.BOWL, " BI", "IWI", " I ");
        dummyShaped("mf_util_can_up", Material.BOWL, "FGF", "ISI", "FGF");
        dummyShaped("mf_util_sickle", Material.DIAMOND_HOE, " I ", "  I", "SI ");
        dummyShaped("mf_util_scythe", Material.DIAMOND_SWORD, "IIS", " S ", "S  ");
        dummyShaped("mf_util_cross", Material.SUGAR, " G ", "ISI", " G ");
        dummyShaped("mf_util_accel", Material.COAL_BLOCK, "ESE", "SDS", "ESE");
        dummyShaped("mf_util_paxel", Material.DIAMOND_AXE, "ABC", " S ", " S ");
        dummyShaped("mf_util_awaken", Material.BOWL, "AIA", "ICI", "AEA");
        dummyShapeless("mf_util_fertilizer", Material.SUGAR);
        dummyShapeless("mf_util_awakened_ingot", Material.SUGAR);
        dummyShapeless("mf_util_awakened_gem", Material.SUGAR);
        dummyShapeless("mf_util_awakened_essence", Material.SUGAR);
        return keys.size();
    }

    public void unregister() {
        for (NamespacedKey key : keys) {
            Bukkit.removeRecipe(key);
        }
        keys.clear();
    }

    private void dummyShaped(String name, Material result, String... shape) {
        NamespacedKey key = new NamespacedKey(plugin, name);
        ShapedRecipe recipe = new ShapedRecipe(key, new ItemStack(result));
        recipe.shape(shape);
        for (char c : String.join("", shape).toCharArray()) {
            if (c != ' ') {
                recipe.setIngredient(c, Material.SUGAR);
                recipe.setIngredient(c, Material.IRON_INGOT);
                recipe.setIngredient(c, Material.DIAMOND);
                recipe.setIngredient(c, Material.STICK);
                recipe.setIngredient(c, Material.BOWL);
                recipe.setIngredient(c, Material.BONE_MEAL);
                recipe.setIngredient(c, Material.STONE);
                recipe.setIngredient(c, Material.COBBLESTONE);
                recipe.setIngredient(c, Material.SHEARS);
                recipe.setIngredient(c, Material.FISHING_ROD);
                recipe.setIngredient(c, Material.DIAMOND_HOE);
                recipe.setIngredient(c, Material.DIAMOND_SWORD);
                recipe.setIngredient(c, Material.DIAMOND_AXE);
                recipe.setIngredient(c, Material.DIAMOND_PICKAXE);
                recipe.setIngredient(c, Material.DIAMOND_SHOVEL);
                recipe.setIngredient(c, Material.NETHERITE_AXE);
                recipe.setIngredient(c, Material.NETHERITE_HOE);
                recipe.setIngredient(c, Material.NETHERITE_SWORD);
                recipe.setIngredient(c, Material.BLAST_FURNACE);
                recipe.setIngredient(c, Material.COAL_BLOCK);
            }
        }
        Bukkit.addRecipe(recipe);
        keys.add(key);
    }

    private void dummyShapeless(String name, Material result) {
        NamespacedKey key = new NamespacedKey(plugin, name);
        ShapelessRecipe recipe = new ShapelessRecipe(key, new ItemStack(result));
        recipe.addIngredient(Material.SUGAR);
        recipe.addIngredient(Material.BONE_MEAL);
        recipe.addIngredient(Material.DIAMOND);
        Bukkit.addRecipe(recipe);
        keys.add(key);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepare(PrepareItemCraftEvent event) {
        ItemStack matched = match(event.getInventory().getMatrix());
        if (matched != null) {
            event.getInventory().setResult(matched);
        }
    }

    private ItemStack match(ItemStack[] matrix) {
        ItemStack fertilizer = fertilizer(matrix);
        if (fertilizer != null) {
            return fertilizer;
        }
        ItemStack awakened = awakenedIngredient(matrix);
        if (awakened != null) {
            return awakened;
        }
        if (matrix.length < 9) {
            return null;
        }
        ItemStack can = wateringCan(matrix);
        if (can != null) {
            return can;
        }
        ItemStack sickle = diamondTool(matrix, true);
        if (sickle != null) {
            return sickle;
        }
        ItemStack scythe = diamondTool(matrix, false);
        if (scythe != null) {
            return scythe;
        }
        ItemStack upgraded = upgradeCross(matrix);
        if (upgraded != null) {
            return upgraded;
        }
        ItemStack accelerator = accelerator(matrix);
        if (accelerator != null) {
            return accelerator;
        }
        ItemStack paxel = paxel(matrix);
        if (paxel != null) {
            return paxel;
        }
        return awaken(matrix);
    }

    private ItemStack fertilizer(ItemStack[] matrix) {
        int bone = 0;
        int inferium = 0;
        int diamond = 0;
        int other = 0;
        for (ItemStack stack : matrix) {
            if (empty(stack)) {
                continue;
            }
            if (stack.getType() == Material.BONE_MEAL) {
                bone += stack.getAmount();
            } else if ("inferium_essence".equals(essences.essenceId(stack)) || "inferium".equals(essenceId(stack))) {
                inferium += stack.getAmount();
            } else if (stack.getType() == Material.DIAMOND && ingredients.ingredientId(stack) == null) {
                diamond += stack.getAmount();
            } else {
                other++;
            }
        }
        if (other == 0 && bone == 4 && inferium == 4 && diamond == 1) {
            return ingredient("mystical_fertilizer", 4);
        }
        return null;
    }

    private ItemStack awakenedIngredient(ItemStack[] matrix) {
        List<ItemStack> filled = filled(matrix);
        if (filled.size() == 3
                && countIng(filled, "prosperity_ingot") == 1
                && countIng(filled, "awakened_supremium_essence") == 2) {
            return ingredient("awakened_supremium_ingot", 1);
        }
        if (filled.size() == 3
                && countIng(filled, "prosperity_gemstone") == 1
                && countIng(filled, "awakened_supremium_essence") == 2) {
            return ingredient("awakened_supremium_gemstone", 1);
        }
        if (filled.size() == 2
                && countEssence(filled, "supremium_essence") == 1
                && filled.stream().anyMatch(s -> s.getType() == Material.NETHER_STAR)) {
            return ingredient("awakened_supremium_essence", 1);
        }
        return null;
    }

    private ItemStack wateringCan(ItemStack[] m) {
        if (plain(m[1], Material.BONE_MEAL) && plain(m[2], Material.IRON_INGOT)
                && plain(m[3], Material.IRON_INGOT) && plain(m[4], Material.BOWL) && items.idOf(m[4]) == null
                && plain(m[5], Material.IRON_INGOT) && plain(m[7], Material.IRON_INGOT)
                && empty(m[0]) && empty(m[6]) && empty(m[8])) {
            return items.create("watering_can");
        }
        String fert = ingredients.ingredientId(m[0]);
        if (!"mystical_fertilizer".equals(fert)
                || !"mystical_fertilizer".equals(ingredients.ingredientId(m[2]))
                || !"mystical_fertilizer".equals(ingredients.ingredientId(m[6]))
                || !"mystical_fertilizer".equals(ingredients.ingredientId(m[8]))) {
            return null;
        }
        String ingot = ingredients.ingredientId(m[1]);
        if (ingot == null || !ingot.endsWith("_ingot")
                || !ingot.equals(ingredients.ingredientId(m[3]))
                || !ingot.equals(ingredients.ingredientId(m[5]))
                || !ingot.equals(ingredients.ingredientId(m[7]))) {
            return null;
        }
        String tier = ingot.substring(0, ingot.length() - "_ingot".length());
        if (!UtilityItems.TIERS.contains(tier) || "awakened_supremium".equals(tier)) {
            return null;
        }
        String center = items.idOf(m[4]);
        if ("inferium".equals(tier)) {
            if (center == null || !center.endsWith("watering_can")) {
                return null;
            }
        } else {
            String prev = UtilityItems.TIERS.get(UtilityItems.TIERS.indexOf(tier) - 1);
            if (!(prev + "_watering_can").equals(center)) {
                return null;
            }
        }
        return items.create(tier + "_watering_can");
    }

    private ItemStack diamondTool(ItemStack[] m, boolean sickle) {
        if (sickle) {
            if (plain(m[1], Material.DIAMOND) && plain(m[5], Material.DIAMOND) && plain(m[6], Material.STICK)
                    && plain(m[7], Material.DIAMOND) && empty(m[0]) && empty(m[2]) && empty(m[3]) && empty(m[4]) && empty(m[8])) {
                return items.create("diamond_sickle");
            }
        } else if (plain(m[0], Material.DIAMOND) && plain(m[1], Material.DIAMOND) && plain(m[2], Material.STICK)
                && plain(m[4], Material.STICK) && plain(m[6], Material.STICK)
                && empty(m[3]) && empty(m[5]) && empty(m[7]) && empty(m[8])) {
            return items.create("diamond_scythe");
        }
        return null;
    }

    private ItemStack upgradeCross(ItemStack[] m) {
        String top = ingredients.ingredientId(m[1]);
        String bottom = ingredients.ingredientId(m[7]);
        String left = ingredients.ingredientId(m[3]);
        String right = ingredients.ingredientId(m[5]);
        if (top == null || !top.equals(bottom) || !top.endsWith("_gemstone")
                || left == null || !left.equals(right) || !left.endsWith("_ingot")) {
            return null;
        }
        String tier = top.substring(0, top.length() - "_gemstone".length());
        if (!left.equals(tier + "_ingot") || !UtilityItems.TIERS.contains(tier) || "awakened_supremium".equals(tier)) {
            return null;
        }
        int idx = UtilityItems.TIERS.indexOf(tier);
        String prev = idx == 0 ? null : UtilityItems.TIERS.get(idx - 1);
        String centerUtil = items.idOf(m[4]);
        if (tier.equals("inferium")) {
            if ("diamond_sickle".equals(centerUtil)) {
                return items.create("inferium_sickle");
            }
            if ("diamond_scythe".equals(centerUtil)) {
                return items.create("inferium_scythe");
            }
            if (plain(m[4], Material.FISHING_ROD) && centerUtil == null) {
                return items.create("inferium_fishing_rod");
            }
            if (plain(m[4], Material.SHEARS) && centerUtil == null) {
                return items.create("inferium_shears");
            }
        } else if (centerUtil != null) {
            if (centerUtil.equals(prev + "_sickle")) {
                return items.create(tier + "_sickle");
            }
            if (centerUtil.equals(prev + "_scythe")) {
                return items.create(tier + "_scythe");
            }
            if (centerUtil.equals(prev + "_fishing_rod")) {
                return items.create(tier + "_fishing_rod");
            }
            if (centerUtil.equals(prev + "_shears")) {
                return items.create(tier + "_shears");
            }
        }
        return null;
    }

    private ItemStack accelerator(ItemStack[] m) {
        String essence = essenceId(m[0]);
        if (essence == null || !essence.equals(essenceId(m[2])) || !essence.equals(essenceId(m[6])) || !essence.equals(essenceId(m[8]))) {
            return null;
        }
        if (!stone(m[1]) || !stone(m[3]) || !stone(m[5]) || !stone(m[7])) {
            return null;
        }
        String gem = ingredients.ingredientId(m[4]);
        String tier = essence.endsWith("_essence") ? essence.substring(0, essence.length() - "_essence".length()) : null;
        if (tier == null || gem == null || !gem.equals(tier + "_gemstone") || !UtilityItems.TIERS.contains(tier)) {
            return null;
        }
        ItemStack result = items.create(tier + "_growth_accelerator");
        if (result != null) {
            result.setAmount(3);
        }
        return result;
    }

    private ItemStack paxel(ItemStack[] m) {
        if (!plain(m[6], Material.STICK) || !plain(m[7], Material.STICK) && !(plain(m[4], Material.STICK) && plain(m[7], Material.STICK))) {
            // pattern ABC / S / S means slots 0,1,2 tools and 4,7 sticks. My dummy shape is "ABC"," S "," S " which is slots 0-2, 4, 7.
        }
        if (!(plain(m[4], Material.STICK) && plain(m[7], Material.STICK) && empty(m[3]) && empty(m[5]) && empty(m[6]) && empty(m[8]))) {
            return null;
        }
        String axe = gear.gearId(m[0]);
        String pick = gear.gearId(m[1]);
        String shovel = gear.gearId(m[2]);
        if (axe == null || pick == null || shovel == null) {
            return null;
        }
        for (String tier : UtilityItems.TIERS) {
            if ("awakened_supremium".equals(tier)) {
                continue;
            }
            if (axe.equals(tier + "_axe") && pick.equals(tier + "_pickaxe") && shovel.equals(tier + "_shovel")) {
                return items.create(tier + "_paxel");
            }
        }
        return null;
    }

    private ItemStack awaken(ItemStack[] m) {
        if (!"air_essence".equals(essenceId(m[0])) || !"earth_essence".equals(essenceId(m[2]))
                || !"water_essence".equals(essenceId(m[6])) || !"fire_essence".equals(essenceId(m[8]))) {
            return null;
        }
        String center = items.idOf(m[4]);
        if ("supremium_watering_can".equals(center)
                && "awakened_supremium_ingot".equals(ingredients.ingredientId(m[1]))
                && "awakened_supremium_ingot".equals(ingredients.ingredientId(m[3]))
                && "awakened_supremium_ingot".equals(ingredients.ingredientId(m[5]))
                && "awakened_supremium_ingot".equals(ingredients.ingredientId(m[7]))) {
            return items.create("awakened_supremium_watering_can");
        }
        if (!gems(m)) {
            return null;
        }
        if ("supremium_sickle".equals(center)) {
            return items.create("awakened_supremium_sickle");
        }
        if ("supremium_scythe".equals(center)) {
            return items.create("awakened_supremium_scythe");
        }
        if ("supremium_paxel".equals(center)) {
            return items.create("awakened_supremium_paxel");
        }
        if ("supremium_fishing_rod".equals(center)) {
            return items.create("awakened_supremium_fishing_rod");
        }
        if ("supremium_shears".equals(center)) {
            return items.create("awakened_supremium_shears");
        }
        return null;
    }

    /** Для серпа, косы, пакселя, удочки и ножниц оригинал требует 2 самоцвета и 2 слитка. */
    private boolean gems(ItemStack[] m) {
        return "awakened_supremium_gemstone".equals(ingredients.ingredientId(m[1]))
                && "awakened_supremium_ingot".equals(ingredients.ingredientId(m[3]))
                && "awakened_supremium_gemstone".equals(ingredients.ingredientId(m[5]))
                && "awakened_supremium_ingot".equals(ingredients.ingredientId(m[7]));
    }

    private ItemStack ingredient(String id, int amount) {
        IngredientItems.Def def = ingredients.get(id);
        return def == null ? null : ingredients.create(def, amount);
    }

    private String essenceId(ItemStack stack) {
        String crop = essences.essenceId(stack);
        if (crop != null) {
            return crop;
        }
        String tier = tierItems.tierEssenceId(stack);
        if (tier != null) {
            return tier + "_essence";
        }
        return ingredients.ingredientId(stack);
    }

    private int countIng(List<ItemStack> stacks, String id) {
        int n = 0;
        for (ItemStack stack : stacks) {
            if (id.equals(ingredients.ingredientId(stack))) {
                n++;
            }
        }
        return n;
    }

    private int countEssence(List<ItemStack> stacks, String id) {
        int n = 0;
        for (ItemStack stack : stacks) {
            if (id.equals(essenceId(stack))) {
                n++;
            }
        }
        return n;
    }

    private static List<ItemStack> filled(ItemStack[] matrix) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack stack : matrix) {
            if (!empty(stack)) {
                out.add(stack);
            }
        }
        return out;
    }

    private static boolean empty(ItemStack stack) {
        return stack == null || stack.getType().isAir();
    }

    private static boolean plain(ItemStack stack, Material material) {
        return stack != null && stack.getType() == material && (!stack.hasItemMeta()
                || stack.getItemMeta().getPersistentDataContainer().getKeys().isEmpty());
    }

    private static boolean stone(ItemStack stack) {
        return plain(stack, Material.STONE) || plain(stack, Material.COBBLESTONE);
    }
}
