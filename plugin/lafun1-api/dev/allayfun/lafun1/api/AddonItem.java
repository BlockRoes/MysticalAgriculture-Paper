package dev.allayfun.lafun1.api;

import org.bukkit.inventory.ItemStack;

/**
 * Compile-only stand-in for a LAFun1 catalog item. Not packaged into MysticalFarms.
 */
public final class AddonItem {
    private final String id;
    private final CraftCategory category;
    private final ItemStack icon;
    private final AddonRecipe recipe;

    public AddonItem(String id, CraftCategory category, ItemStack icon, AddonRecipe recipe) {
        this.id = id;
        this.category = category;
        this.icon = icon;
        this.recipe = recipe;
    }

    public String id() {
        return id;
    }

    public CraftCategory category() {
        return category;
    }

    public ItemStack icon() {
        return icon;
    }

    public AddonRecipe recipe() {
        return recipe;
    }
}
