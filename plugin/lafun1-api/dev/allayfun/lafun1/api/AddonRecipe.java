package dev.allayfun.lafun1.api;

/**
 * Compile-only stand-in for a LAFun1 recipe view. Not packaged into MysticalFarms.
 */
public final class AddonRecipe {
    private final String id;
    private final RecipeIngredient[] ingredients;
    private final boolean shaped;

    private AddonRecipe(String id, RecipeIngredient[] ingredients, boolean shaped) {
        this.id = id;
        this.ingredients = ingredients;
        this.shaped = shaped;
    }

    public static AddonRecipe shaped(String id, RecipeIngredient[] grid) {
        return new AddonRecipe(id, grid, true);
    }

    public static AddonRecipe shapeless(String id, RecipeIngredient[] ingredients) {
        return new AddonRecipe(id, ingredients, false);
    }

    public String id() {
        return id;
    }

    public RecipeIngredient[] ingredients() {
        return ingredients;
    }

    public boolean shaped() {
        return shaped;
    }
}
