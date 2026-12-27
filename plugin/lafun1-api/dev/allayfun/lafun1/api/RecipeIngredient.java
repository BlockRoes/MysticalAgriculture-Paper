package dev.allayfun.lafun1.api;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * Compile-only stand-in for a LAFun1 recipe ingredient. Not packaged into MysticalFarms.
 */
public final class RecipeIngredient {
    private RecipeIngredient() {
    }

    public static RecipeIngredient empty() {
        return new RecipeIngredient();
    }

    public static RecipeIngredient vanilla(Material material) {
        return new RecipeIngredient();
    }

    public static RecipeIngredient vanilla(Material material, int amount) {
        return new RecipeIngredient();
    }

    public static RecipeIngredient addon(String addonId, String id, ItemStack icon) {
        return new RecipeIngredient();
    }
}
