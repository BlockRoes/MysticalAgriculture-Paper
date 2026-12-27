package com.blockroes.mysticalfarms;

import dev.allayfun.lafun1.api.AddonDescriptor;
import dev.allayfun.lafun1.api.AddonItem;
import dev.allayfun.lafun1.api.AddonRecipe;
import dev.allayfun.lafun1.api.AddonRegistration;
import dev.allayfun.lafun1.api.CraftCategory;
import dev.allayfun.lafun1.api.LAFun1Api;
import dev.allayfun.lafun1.api.LAFunAddon;
import dev.allayfun.lafun1.api.RecipeIngredient;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Регистрация Mystical Farm Add-on в ядре LAFun1.
 * В меню попадают только уже существующие предметы и рецепты плагина.
 */
public final class MysticalFarmAddon implements LAFunAddon {

    private static final String ADDON_ID = "mysticalfarms";
    private static final List<String> GEAR_TIERS = List.of(
            "inferium", "prudentium", "tercium", "imperium", "supremium", "awakened_supremium");
    private static final List<String> ESSENCE_TIERS = List.of(
            "inferium", "prudentium", "tercium", "imperium", "supremium", "insanium");

    private final MysticalFarmsPlugin plugin;
    private final CropRegistry crops;
    private final SeedItem seeds;
    private final EssenceItem essences;
    private final FarmlandRegistry farmlands;
    private final FarmlandItem farmlandItem;
    private final OreItem ores;
    private final UtilityItems utilities;
    private final TierItems tiers;
    private final IngredientItems ingredients;
    private final EssenceFurnaceItems furnaces;
    private final GearItems gear;
    private final AgradditionsItems agradditions;
    private final SeedRecipes seedRecipes;

    public MysticalFarmAddon(MysticalFarmsPlugin plugin, CropRegistry crops, SeedItem seeds, EssenceItem essences,
                             FarmlandRegistry farmlands, FarmlandItem farmlandItem, OreItem ores,
                             UtilityItems utilities, TierItems tiers, IngredientItems ingredients,
                             EssenceFurnaceItems furnaces, GearItems gear, AgradditionsItems agradditions,
                             SeedRecipes seedRecipes) {
        this.plugin = plugin;
        this.crops = crops;
        this.seeds = seeds;
        this.essences = essences;
        this.farmlands = farmlands;
        this.farmlandItem = farmlandItem;
        this.ores = ores;
        this.utilities = utilities;
        this.tiers = tiers;
        this.ingredients = ingredients;
        this.furnaces = furnaces;
        this.gear = gear;
        this.agradditions = agradditions;
        this.seedRecipes = seedRecipes;
    }

    public void registerWithCore() {
        LAFun1Api api = plugin.getServer().getServicesManager().load(LAFun1Api.class);
        if (api == null) {
            plugin.getLogger().severe("LAFun1 не найден. Аддон Mystical Farm не зарегистрирован.");
            return;
        }
        api.registerAddon(this);
    }

    @Override
    public JavaPlugin plugin() {
        return plugin;
    }

    @Override
    public AddonDescriptor descriptor() {
        return new AddonDescriptor(ADDON_ID, "Mystical Farm Add-on", plugin.getPluginMeta().getVersion());
    }

    @Override
    public boolean hasResourcePack() {
        return true;
    }

    @Override
    public Optional<String> classpathResourcePack() {
        return Optional.of("MysticalFarms-ResourcePack.zip");
    }

    @Override
    public void register(AddonRegistration registration) {
        Map<String, SeedRecipes.GuideRecipe> recipes = new LinkedHashMap<>();
        for (SeedRecipes.GuideRecipe recipe : seedRecipes.guideRecipes()) {
            recipes.put(recipe.id(), recipe);
        }

        for (FarmlandDefinition def : farmlands.all()) {
            add(registration, "farmland_" + def.id(), CraftCategory.BLOCKS, farmlandItem.create(def, 1), null);
        }
        for (OreType type : OreType.values()) {
            add(registration, type.id(), CraftCategory.BLOCKS, ores.create(type, 1), null);
        }
        for (String id : utilities.ids()) {
            UtilityItems.Def def = utilities.get(id);
            if (def == null) {
                continue;
            }
            CraftCategory category = "accelerator".equals(def.kind()) ? CraftCategory.BLOCKS : CraftCategory.TOOLS;
            add(registration, id, category, utilities.create(id), utilityRecipe(id));
        }
        for (TierItems.Def def : tiers.all()) {
            CraftCategory category = def.isCrystal() ? CraftCategory.TOOLS : CraftCategory.INGREDIENTS;
            add(registration, def.id(), category, tiers.create(def, 1), crystalOrTierRecipe(def));
        }
        for (CropDefinition crop : crops.all()) {
            add(registration, crop.seedKey(), CraftCategory.INGREDIENTS, seeds.create(crop, 1),
                    fromGuide(recipes.get(crop.seedKey()), crop.seedKey()));
            add(registration, crop.id(), CraftCategory.INGREDIENTS, essences.create(crop, 1),
                    fromGuide(recipes.get(crop.id()), crop.id()));
        }
        for (IngredientItems.Def def : ingredients.all()) {
            add(registration, def.id(), CraftCategory.INGREDIENTS, ingredients.create(def, 1),
                    fromGuide(recipes.get(def.id()), def.id()));
        }
        for (String id : gear.toolIds()) {
            GearItems.Def def = gear.get(id);
            if (def == null) {
                continue;
            }
            CraftCategory category = id.endsWith("_sword") || id.endsWith("_bow") || id.endsWith("_crossbow")
                    ? CraftCategory.WEAPONS : CraftCategory.TOOLS;
            add(registration, id, category, gear.create(id), gearRecipe(id));
        }
        for (String id : gear.armorIds()) {
            add(registration, id, CraftCategory.ARMOR, gear.create(id), gearRecipe(id));
        }
        for (String tier : furnaces.tiers()) {
            add(registration, tier + "_furnace", CraftCategory.BLOCKS, furnaces.create(tier, 1), furnaceRecipe(tier));
        }
        for (String id : agradditions.coalIds()) {
            add(registration, id, CraftCategory.INGREDIENTS, agradditions.createCoal(id, 1), coalRecipe(id));
        }
        for (String id : agradditions.appleIds()) {
            add(registration, id, CraftCategory.FOOD, agradditions.createApple(id, 1), appleRecipe(id));
        }
        for (SeedRecipes.GuideRecipe recipe : seedRecipes.guideRecipes()) {
            if (!"ESSENCE".equals(recipe.kind())) {
                continue;
            }
            ItemStack icon = resolveResult(recipe);
            if (icon == null) {
                continue;
            }
            add(registration, "essence_craft_" + recipe.id(), CraftCategory.MISC, icon, fromGuide(recipe, recipe.id()));
        }
        add(registration, "mystical_fertilizer", CraftCategory.INGREDIENTS,
                ingredient("mystical_fertilizer"), fertilizerRecipe());
        add(registration, "awakened_supremium_ingot", CraftCategory.INGREDIENTS,
                ingredient("awakened_supremium_ingot"), awakenedIngotRecipe());
        add(registration, "awakened_supremium_gemstone", CraftCategory.INGREDIENTS,
                ingredient("awakened_supremium_gemstone"), awakenedGemRecipe());
        add(registration, "awakened_supremium_essence", CraftCategory.INGREDIENTS,
                ingredient("awakened_supremium_essence"), awakenedEssenceRecipe());
    }

    private void add(AddonRegistration registration, String id, CraftCategory category, ItemStack icon, AddonRecipe recipe) {
        if (icon == null) {
            return;
        }
        registration.item(new AddonItem(id, category, icon, recipe));
    }

    private AddonRecipe utilityRecipe(String id) {
        if ("watering_can".equals(id)) {
            return shaped(id, " BI", "IWI", " I ", Map.of(
                    'B', RecipeIngredient.vanilla(Material.BONE_MEAL),
                    'I', RecipeIngredient.vanilla(Material.IRON_INGOT),
                    'W', RecipeIngredient.vanilla(Material.BOWL)));
        }
        if ("diamond_sickle".equals(id)) {
            return shaped(id, " D ", "  D", "SD ", Map.of(
                    'D', RecipeIngredient.vanilla(Material.DIAMOND),
                    'S', RecipeIngredient.vanilla(Material.STICK)));
        }
        if ("diamond_scythe".equals(id)) {
            return shaped(id, "DDS", " S ", "S  ", Map.of(
                    'D', RecipeIngredient.vanilla(Material.DIAMOND),
                    'S', RecipeIngredient.vanilla(Material.STICK)));
        }
        if (id.endsWith("_watering_can")) {
            String tier = id.substring(0, id.length() - "_watering_can".length());
            if ("awakened_supremium".equals(tier)) {
                return awakenCan();
            }
            String center = "inferium".equals(tier) ? "watering_can" : prevUtilityTier(tier) + "_watering_can";
            return shaped(id, "FGF", "ISI", "FGF", Map.of(
                    'F', addonIng("mystical_fertilizer"),
                    'G', addonIng(tier + "_ingot"),
                    'I', addonIng(tier + "_ingot"),
                    'S', addonIng(center)));
        }
        if (id.endsWith("_growth_accelerator")) {
            String tier = id.substring(0, id.length() - "_growth_accelerator".length());
            return shaped(id, "ESE", "SDS", "ESE", Map.of(
                    'E', essenceIng(tier),
                    'S', RecipeIngredient.vanilla(Material.STONE),
                    'D', addonIng(tier + "_gemstone")));
        }
        if (id.endsWith("_paxel")) {
            String tier = id.substring(0, id.length() - "_paxel".length());
            if ("awakened_supremium".equals(tier)) {
                return awakenGear("supremium_paxel");
            }
            return shaped(id, "ABC", " S ", " S ", Map.of(
                    'A', addonIng(tier + "_axe"),
                    'B', addonIng(tier + "_pickaxe"),
                    'C', addonIng(tier + "_shovel"),
                    'S', RecipeIngredient.vanilla(Material.STICK)));
        }
        String kind = kindOfUtility(id);
        if (kind == null) {
            return null;
        }
        String tier = id.substring(0, id.length() - kind.length() - 1);
        if ("awakened_supremium".equals(tier)) {
            return awakenGear("supremium_" + kind);
        }
        String center;
        if ("inferium".equals(tier)) {
            center = switch (kind) {
                case "sickle" -> "diamond_sickle";
                case "scythe" -> "diamond_scythe";
                case "fishing_rod" -> null;
                case "shears" -> null;
                default -> null;
            };
            RecipeIngredient centerIng = center == null
                    ? RecipeIngredient.vanilla("fishing_rod".equals(kind) ? Material.FISHING_ROD : Material.SHEARS)
                    : addonIng(center);
            return shaped(id, " G ", "ISI", " G ", Map.of(
                    'G', addonIng(tier + "_gemstone"),
                    'I', addonIng(tier + "_ingot"),
                    'S', centerIng));
        }
        return shaped(id, " G ", "ISI", " G ", Map.of(
                'G', addonIng(tier + "_gemstone"),
                'I', addonIng(tier + "_ingot"),
                'S', addonIng(prevUtilityTier(tier) + "_" + kind)));
    }

    private AddonRecipe crystalOrTierRecipe(TierItems.Def def) {
        if (def.isCrystal()) {
            RecipeIngredient[] grid = emptyGrid();
            grid[0] = essenceIng("inferium");
            grid[2] = essenceIng("inferium");
            grid[6] = essenceIng("inferium");
            grid[8] = essenceIng("inferium");
            grid[1] = addonIng("prosperity_shard");
            grid[3] = addonIng("prosperity_shard");
            grid[5] = addonIng("prosperity_shard");
            grid[7] = addonIng("prosperity_shard");
            grid[4] = RecipeIngredient.vanilla(Material.DIAMOND);
            return AddonRecipe.shaped(def.id(), grid);
        }
        if (def.isMasterCrystal()) {
            RecipeIngredient[] grid = emptyGrid();
            grid[0] = essenceIng("supremium");
            grid[2] = essenceIng("supremium");
            grid[6] = essenceIng("supremium");
            grid[8] = essenceIng("supremium");
            grid[1] = addonIng("prosperity_shard");
            grid[3] = addonIng("prosperity_shard");
            grid[5] = addonIng("prosperity_shard");
            grid[7] = addonIng("prosperity_shard");
            grid[4] = addonIng("supremium_gemstone");
            return AddonRecipe.shaped(def.id(), grid);
        }
        String prev = previousEssenceTier(def.id());
        if (prev == null) {
            return null;
        }
        RecipeIngredient[] grid = emptyGrid();
        RecipeIngredient essence = essenceIng(prev);
        grid[1] = essence;
        grid[3] = essence;
        grid[5] = essence;
        grid[7] = essence;
        grid[4] = addonIng(TierItems.INFUSION_CRYSTAL);
        return AddonRecipe.shaped(def.id(), grid);
    }

    private AddonRecipe gearRecipe(String id) {
        String piece = pieceOf(id);
        if (piece == null) {
            return null;
        }
        String tier = id.substring(0, id.length() - piece.length() - 1);
        if ("awakened_supremium".equals(tier) && ("bow".equals(piece) || "crossbow".equals(piece))) {
            RecipeIngredient[] grid = emptyGrid();
            grid[1] = essenceIng("insanium");
            grid[7] = essenceIng("insanium");
            grid[3] = addonIng("supremium_ingot");
            grid[5] = addonIng("supremium_ingot");
            grid[4] = addonIng("supremium_" + piece);
            return AddonRecipe.shaped(id, grid);
        }
        RecipeIngredient center;
        if ("inferium".equals(tier)) {
            center = RecipeIngredient.vanilla(diamondBase(piece));
        } else {
            center = addonIng(prevGearTier(tier) + "_" + piece);
        }
        return shaped(id, " G ", "ISI", " G ", Map.of(
                'G', addonIng(tier + "_gemstone"),
                'I', addonIng(tier + "_ingot"),
                'S', center));
    }

    private AddonRecipe furnaceRecipe(String tier) {
        RecipeIngredient center = "inferium".equals(tier)
                ? RecipeIngredient.vanilla(Material.FURNACE)
                : addonIng(prevGearTier(tier) + "_furnace");
        RecipeIngredient[] grid = emptyGrid();
        grid[1] = essenceIng(tier);
        grid[3] = addonIng(tier + "_ingot");
        grid[5] = addonIng(tier + "_ingot");
        grid[4] = center;
        grid[7] = addonIng(tier + "_gemstone");
        return AddonRecipe.shaped(tier + "_furnace", grid);
    }

    private AddonRecipe coalRecipe(String id) {
        String tier = id.endsWith("_coal") ? id.substring(0, id.length() - "_coal".length()) : id;
        return AddonRecipe.shapeless(id, new RecipeIngredient[] {
                RecipeIngredient.vanilla(Material.COAL),
                essenceIng(tier),
                essenceIng(tier)
        });
    }

    private AddonRecipe appleRecipe(String id) {
        String tier = id.endsWith("_apple") ? id.substring(0, id.length() - "_apple".length()) : id;
        RecipeIngredient[] grid = emptyGrid();
        RecipeIngredient essence = essenceIng(tier);
        grid[1] = essence;
        grid[3] = essence;
        grid[5] = essence;
        grid[7] = essence;
        grid[4] = RecipeIngredient.vanilla(Material.GOLDEN_APPLE);
        return AddonRecipe.shaped(id, grid);
    }

    private AddonRecipe fertilizerRecipe() {
        return AddonRecipe.shapeless("mystical_fertilizer", new RecipeIngredient[] {
                RecipeIngredient.vanilla(Material.BONE_MEAL, 4),
                essenceIng("inferium"),
                essenceIng("inferium"),
                essenceIng("inferium"),
                essenceIng("inferium"),
                RecipeIngredient.vanilla(Material.DIAMOND)
        });
    }

    private AddonRecipe awakenedIngotRecipe() {
        return AddonRecipe.shapeless("awakened_supremium_ingot", new RecipeIngredient[] {
                addonIng("prosperity_ingot"),
                addonIng("awakened_supremium_essence"),
                addonIng("awakened_supremium_essence")
        });
    }

    private AddonRecipe awakenedGemRecipe() {
        return AddonRecipe.shapeless("awakened_supremium_gemstone", new RecipeIngredient[] {
                addonIng("prosperity_gemstone"),
                addonIng("awakened_supremium_essence"),
                addonIng("awakened_supremium_essence")
        });
    }

    private AddonRecipe awakenedEssenceRecipe() {
        return AddonRecipe.shapeless("awakened_supremium_essence", new RecipeIngredient[] {
                essenceIng("supremium"),
                RecipeIngredient.vanilla(Material.NETHER_STAR)
        });
    }

    private AddonRecipe awakenCan() {
        RecipeIngredient[] grid = emptyGrid();
        grid[0] = essenceIng("air");
        grid[2] = essenceIng("earth");
        grid[6] = essenceIng("water");
        grid[8] = essenceIng("fire");
        grid[1] = addonIng("awakened_supremium_ingot");
        grid[3] = addonIng("awakened_supremium_ingot");
        grid[5] = addonIng("awakened_supremium_ingot");
        grid[7] = addonIng("awakened_supremium_ingot");
        grid[4] = addonIng("supremium_watering_can");
        return AddonRecipe.shaped("awakened_supremium_watering_can", grid);
    }

    private AddonRecipe awakenGear(String centerId) {
        RecipeIngredient[] grid = emptyGrid();
        grid[0] = essenceIng("air");
        grid[2] = essenceIng("earth");
        grid[6] = essenceIng("water");
        grid[8] = essenceIng("fire");
        grid[1] = addonIng("awakened_supremium_gemstone");
        grid[5] = addonIng("awakened_supremium_gemstone");
        grid[3] = addonIng("awakened_supremium_ingot");
        grid[7] = addonIng("awakened_supremium_ingot");
        grid[4] = addonIng(centerId);
        return AddonRecipe.shaped("awakened_" + centerId, grid);
    }

    private AddonRecipe fromGuide(SeedRecipes.GuideRecipe recipe, String id) {
        if (recipe == null) {
            return null;
        }
        if (recipe.shapeless() != null && !recipe.shapeless().isEmpty()) {
            List<RecipeIngredient> list = new ArrayList<>();
            for (String spec : recipe.shapeless()) {
                list.add(resolveSpec(spec));
            }
            return AddonRecipe.shapeless(id, list.toArray(RecipeIngredient[]::new));
        }
        if (recipe.rows() == null || recipe.rows().isEmpty()) {
            return null;
        }
        RecipeIngredient[] grid = emptyGrid();
        List<String> rows = recipe.rows();
        int height = rows.size();
        int width = 0;
        for (String row : rows) {
            width = Math.max(width, row.length());
        }
        int rowOff = Math.max(0, (3 - height) / 2);
        int colOff = Math.max(0, (3 - width) / 2);
        for (int r = 0; r < height && r < 3; r++) {
            String row = rows.get(r);
            for (int c = 0; c < row.length() && c < 3; c++) {
                char ch = row.charAt(c);
                if (ch == ' ') {
                    continue;
                }
                String spec = recipe.keys().get(ch);
                if (spec == null && recipe.keys().containsKey(Character.toUpperCase(ch))) {
                    spec = recipe.keys().get(Character.toUpperCase(ch));
                }
                grid[(rowOff + r) * 3 + (colOff + c)] = resolveSpec(spec);
            }
        }
        return AddonRecipe.shaped(id, grid);
    }

    private RecipeIngredient resolveSpec(String spec) {
        if (spec == null || spec.isBlank()) {
            return RecipeIngredient.empty();
        }
        String raw = spec.trim();
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.startsWith("tier:")) {
            int tier = Integer.parseInt(lower.substring(5));
            if (tier <= 1) {
                return essenceIng("inferium");
            }
            return essenceIng(TierItems.TIERS.get(tier - 1));
        }
        if (lower.startsWith("mf:")) {
            return addonIng(lower.substring(3));
        }
        if (raw.startsWith("#")) {
            return RecipeIngredient.vanilla(Material.OAK_LOG);
        }
        Material material = Material.matchMaterial(raw);
        if (material != null) {
            return RecipeIngredient.vanilla(material);
        }
        return addonIng(lower);
    }

    private ItemStack resolveResult(SeedRecipes.GuideRecipe recipe) {
        ItemStack mf = resolveIcon(recipe.id());
        if (mf != null) {
            return mf;
        }
        Material material = Material.matchMaterial(recipe.id().toUpperCase(Locale.ROOT));
        if (material == null) {
            material = Material.matchMaterial(recipe.id());
        }
        return material == null ? null : new ItemStack(material, Math.max(1, recipe.amount()));
    }

    private ItemStack resolveIcon(String id) {
        if (id == null) {
            return null;
        }
        CropDefinition crop = crops.byId(id);
        if (crop != null) {
            return essences.create(crop, 1);
        }
        crop = crops.bySeedKey(id);
        if (crop != null) {
            return seeds.create(crop, 1);
        }
        IngredientItems.Def ingredient = ingredients.get(id);
        if (ingredient != null) {
            return ingredients.create(ingredient, 1);
        }
        TierItems.Def tier = tiers.resolve(id);
        if (tier != null) {
            return tiers.create(tier, 1);
        }
        if (utilities.get(id) != null) {
            return utilities.create(id);
        }
        if (gear.get(id) != null) {
            return gear.create(id);
        }
        if (furnaces.get(id) != null) {
            return furnaces.create(id, 1);
        }
        ItemStack coal = agradditions.createCoal(id, 1);
        if (coal != null) {
            return coal;
        }
        ItemStack apple = agradditions.createApple(id, 1);
        if (apple != null) {
            return apple;
        }
        OreType ore = OreType.byId(id);
        if (ore != null) {
            return ores.create(ore, 1);
        }
        if (id.startsWith("farmland_")) {
            FarmlandDefinition farmland = farmlands.get(id.substring("farmland_".length()));
            if (farmland != null) {
                return farmlandItem.create(farmland, 1);
            }
        }
        return null;
    }

    private RecipeIngredient addonIng(String id) {
        ItemStack icon = resolveIcon(id);
        if (icon == null) {
            plugin.getLogger().warning("Нет иконки для ингредиента рецепта: " + id);
            return RecipeIngredient.vanilla(Material.BARRIER);
        }
        return RecipeIngredient.addon(ADDON_ID, id, icon);
    }

    private RecipeIngredient essenceIng(String tierOrCrop) {
        if ("air".equals(tierOrCrop) || "earth".equals(tierOrCrop) || "water".equals(tierOrCrop) || "fire".equals(tierOrCrop)) {
            return addonIng(tierOrCrop + "_essence");
        }
        if ("inferium".equals(tierOrCrop)) {
            return addonIng("inferium_essence");
        }
        if (ESSENCE_TIERS.contains(tierOrCrop) || "insanium".equals(tierOrCrop)) {
            TierItems.Def def = tiers.get(tierOrCrop);
            if (def != null) {
                return RecipeIngredient.addon(ADDON_ID, def.id(), tiers.create(def, 1));
            }
        }
        return addonIng(tierOrCrop.endsWith("_essence") ? tierOrCrop : tierOrCrop + "_essence");
    }

    private ItemStack ingredient(String id) {
        IngredientItems.Def def = ingredients.get(id);
        return def == null ? null : ingredients.create(def, 1);
    }

    private static RecipeIngredient[] emptyGrid() {
        RecipeIngredient[] grid = new RecipeIngredient[9];
        for (int i = 0; i < 9; i++) {
            grid[i] = RecipeIngredient.empty();
        }
        return grid;
    }

    private static AddonRecipe shaped(String id, String a, String b, String c, Map<Character, RecipeIngredient> keys) {
        RecipeIngredient[] grid = emptyGrid();
        String[] rows = {a, b, c};
        for (int r = 0; r < 3; r++) {
            String row = rows[r];
            for (int col = 0; col < row.length() && col < 3; col++) {
                char ch = row.charAt(col);
                if (ch != ' ') {
                    grid[r * 3 + col] = keys.getOrDefault(ch, RecipeIngredient.empty());
                }
            }
        }
        return AddonRecipe.shaped(id, grid);
    }

    private static String kindOfUtility(String id) {
        for (String kind : List.of("sickle", "scythe", "fishing_rod", "shears")) {
            if (id.endsWith("_" + kind)) {
                return kind;
            }
        }
        return null;
    }

    private static String pieceOf(String id) {
        for (String piece : List.of("sword", "pickaxe", "axe", "shovel", "hoe", "bow", "crossbow",
                "helmet", "chestplate", "leggings", "boots")) {
            if (id.endsWith("_" + piece)) {
                return piece;
            }
        }
        return null;
    }

    private static String prevUtilityTier(String tier) {
        int idx = UtilityItems.TIERS.indexOf(tier);
        return idx <= 0 ? "inferium" : UtilityItems.TIERS.get(idx - 1);
    }

    private static String prevGearTier(String tier) {
        int idx = GEAR_TIERS.indexOf(tier);
        return idx <= 0 ? "inferium" : GEAR_TIERS.get(idx - 1);
    }

    private static String previousEssenceTier(String tier) {
        int idx = ESSENCE_TIERS.indexOf(tier);
        return idx <= 0 ? null : ESSENCE_TIERS.get(idx - 1);
    }

    private static Material diamondBase(String piece) {
        return switch (piece) {
            case "sword" -> Material.DIAMOND_SWORD;
            case "pickaxe" -> Material.DIAMOND_PICKAXE;
            case "axe" -> Material.DIAMOND_AXE;
            case "shovel" -> Material.DIAMOND_SHOVEL;
            case "hoe" -> Material.DIAMOND_HOE;
            case "bow" -> Material.BOW;
            case "crossbow" -> Material.CROSSBOW;
            case "helmet" -> Material.DIAMOND_HELMET;
            case "chestplate" -> Material.DIAMOND_CHESTPLATE;
            case "leggings" -> Material.DIAMOND_LEGGINGS;
            case "boots" -> Material.DIAMOND_BOOTS;
            default -> Material.DIAMOND;
        };
    }
}
