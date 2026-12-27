package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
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
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;

/**
 * Рецепты семян всех культур (как в Mystical Agriculture) и рецепты ингредиентов к ним.
 *
 * <p>Семя крафтится на верстаке сеткой 3×3 (раскладка Mystical Agriculture «seeds_vanilla»):
 * <pre>
 *   M E M      M — материал культуры (раздел seed_recipes.crops.&lt;культура&gt;.material)
 *   E S E      E — эссенция тира культуры (1 inferium, 2 prudentium, 3 tercium, 4 imperium, 5 supremium)
 *   M E M      S — основа семян: процветания (resource) или сулиума (mob)
 * </pre>
 *
 * <p>Ингредиенты описаны в разделе ingredient_recipes (shape+keys или shapeless) и soul_jars (сосуды душ).
 * В Bukkit регистрируются только «шаблоны» по материалам (без дублей), настоящий результат определяет
 * слушатель по PDC: обычный сахар/семена пшеницы никогда не подойдут вместо эссенции, основы или агломератио,
 * а предметы MysticalFarms не годятся как ванильные ингредиенты. Выдача — вручную (обычный клик, shift-клик,
 * цифра хотбара), с возвратом вёдер/бутылок (water/lava bucket, honey bottle).
 */
public final class SeedRecipes implements Listener {

    /** Ингредиент рецепта: проверка предмета + материал для Bukkit-шаблона. */
    private record Ing(String spec, Predicate<ItemStack> test, RecipeChoice choice, String sig) { }

    private enum Kind { SEED, INGREDIENT, ESSENCE }

    /** Рецепт: shaped (rows + keys) или shapeless (list). */
    private record Def(String id, Kind kind, List<String> rows, Map<Character, Ing> keys, List<Ing> shapeless,
                       Supplier<ItemStack> result, int amount, String resultName, String describe) {
        boolean seed() {
            return kind == Kind.SEED;
        }
    }

    /** Совпадение: рецепт и слоты сетки, которые расходуются. */
    private record Match(Def def, List<Integer> slots) { }

    private final MysticalFarmsPlugin plugin;
    private final Logger log;
    private final CropRegistry crops;
    private final SeedItem seedItem;
    private final EssenceItem essenceItem;
    private final TierItems tierItems;
    private final IngredientItems ingredients;
    private final NamespacedKey anyMfMarker;

    private final List<Def> recipes = new ArrayList<>();
    private final List<NamespacedKey> keys = new ArrayList<>();
    private int seedCount;
    private int ingredientCount;
    private int essenceCount;

    public SeedRecipes(MysticalFarmsPlugin plugin, CropRegistry crops, SeedItem seedItem, EssenceItem essenceItem,
                       TierItems tierItems, IngredientItems ingredients) {
        this.plugin = plugin;
        this.log = plugin.getLogger();
        this.crops = crops;
        this.seedItem = seedItem;
        this.essenceItem = essenceItem;
        this.tierItems = tierItems;
        this.ingredients = ingredients;
        this.anyMfMarker = new NamespacedKey(plugin, "item_type");
    }

    public int seedCount() {
        return seedCount;
    }

    public int ingredientCount() {
        return ingredientCount;
    }

    public int essenceCount() {
        return essenceCount;
    }

    public int templateCount() {
        return keys.size();
    }

    // =====================================================================================
    // загрузка
    // =====================================================================================

    /** Читает рецепты из config.yml и регистрирует Bukkit-шаблоны. */
    public void load(FileConfiguration config) {
        unregister();
        recipes.clear();
        seedCount = 0;
        ingredientCount = 0;
        essenceCount = 0;
        loadIngredientRecipes(config.getConfigurationSection("ingredient_recipes"));
        loadSoulJarRecipes(config.getConfigurationSection("soul_jars"));
        loadSeedRecipes(config.getConfigurationSection("seed_recipes"));
        loadEssenceRecipes(config.getConfigurationSection("essence_recipes"));
        registerTemplates();
        for (IngredientItems.Def d : ingredients.all()) {
            boolean craftable = recipes.stream().anyMatch(r -> r.kind() == Kind.INGREDIENT && r.id().equals(d.id()));
            if (!craftable) {
                log.warning("Ингредиент " + d.id() + " не имеет рецепта крафта (только /mf give).");
            }
        }
    }

    private void loadIngredientRecipes(ConfigurationSection root) {
        if (root == null) {
            log.warning("В config.yml нет раздела ingredient_recipes.");
            return;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection c = root.getConfigurationSection(id);
            if (c == null) {
                continue;
            }
            String resultId = c.getString("result", id).toLowerCase(Locale.ROOT);
            IngredientItems.Def out = ingredients.get(resultId);
            if (out == null) {
                log.warning("ingredient_recipes." + id + ": неизвестный результат «" + resultId + "» — пропущен.");
                continue;
            }
            int amount = Math.max(1, Math.min(64, c.getInt("amount", 1)));
            Def def;
            if (c.isList("shapeless")) {
                List<Ing> list = new ArrayList<>();
                for (String spec : c.getStringList("shapeless")) {
                    Ing ing = ing(spec, "ingredient_recipes." + id);
                    if (ing == null) {
                        list = null;
                        break;
                    }
                    list.add(ing);
                }
                if (list == null || list.isEmpty() || list.size() > 9) {
                    continue;
                }
                def = new Def(resultId, Kind.INGREDIENT, null, null, list, () -> ingredients.create(out, 1), amount,
                        out.displayName(), "shapeless " + specs(list));
            } else {
                List<String> rows = c.getStringList("shape");
                ConfigurationSection k = c.getConfigurationSection("keys");
                Map<Character, Ing> map = shapedKeys(rows, k, "ingredient_recipes." + id);
                if (map == null) {
                    continue;
                }
                def = new Def(resultId, Kind.INGREDIENT, rows, map, null, () -> ingredients.create(out, 1), amount,
                        out.displayName(), String.join("/", rows) + " " + keyDesc(map));
            }
            recipes.add(def);
            ingredientCount++;
        }
    }

    /** Наполненный сосуд душ: крест из 4 дропов моба вокруг пустого сосуда душ. */
    private void loadSoulJarRecipes(ConfigurationSection root) {
        if (root == null) {
            return;
        }
        Ing jar = ing("mf:soul_jar", "soul_jars");
        if (jar == null) {
            return;
        }
        for (String mob : root.getKeys(false)) {
            ConfigurationSection c = root.getConfigurationSection(mob);
            IngredientItems.Def out = ingredients.get(IngredientItems.SOUL_JAR_PREFIX + mob.toLowerCase(Locale.ROOT));
            if (c == null || out == null) {
                continue;
            }
            Ing drop = ing(c.getString("drop", ""), "soul_jars." + mob + ".drop");
            if (drop == null) {
                continue;
            }
            Map<Character, Ing> map = new LinkedHashMap<>();
            map.put('D', drop);
            map.put('J', jar);
            List<String> rows = List.of(" D ", "DJD", " D ");
            int amount = Math.max(1, Math.min(64, c.getInt("amount", 1)));
            recipes.add(new Def(out.id(), Kind.INGREDIENT, rows, map, null, () -> ingredients.create(out, 1), amount,
                    out.displayName(), String.join("/", rows) + " " + keyDesc(map)));
            ingredientCount++;
        }
    }

    private void loadSeedRecipes(ConfigurationSection root) {
        ConfigurationSection list = root == null ? null : root.getConfigurationSection("crops");
        if (list == null) {
            log.warning("В config.yml нет раздела seed_recipes.crops — рецепты семян не загружены.");
            return;
        }
        String resourceBase = root.getString("resource_seed_base", "mf:prosperity_seed_base");
        String mobBase = root.getString("mob_seed_base", "mf:soulium_seed_base");
        Set<String> seen = new HashSet<>();
        for (String raw : list.getKeys(false)) {
            ConfigurationSection c = list.getConfigurationSection(raw);
            CropDefinition crop = crops.byId(raw.toLowerCase(Locale.ROOT));
            String where = "seed_recipes.crops." + raw;
            if (c == null || crop == null) {
                log.warning(where + ": неизвестная культура — пропущена.");
                continue;
            }
            int tier = c.getInt("tier", 0);
            if (tier < 1 || tier > 5) {
                log.warning(where + ": tier должен быть 1..5 — пропущена.");
                continue;
            }
            Ing material = ing(c.getString("material", ""), where + ".material");
            Ing essence = ing("tier:" + tier, where);
            String baseSpec = c.getString("seed_base", crop.isMob() ? mobBase : resourceBase);
            Ing base = ing(baseSpec, where + ".seed_base");
            if (material == null || essence == null || base == null) {
                continue;
            }
            Map<Character, Ing> map = new LinkedHashMap<>();
            map.put('M', material);
            map.put('E', essence);
            map.put('S', base);
            List<String> rows = List.of("MEM", "ESE", "MEM");
            recipes.add(new Def(crop.seedKey(), Kind.SEED, rows, map, null, () -> seedItem.create(crop, 1), 1,
                    crop.seedName(), "MEM/ESE/MEM " + keyDesc(map)));
            seen.add(crop.id());
            seedCount++;
        }
        for (CropDefinition crop : crops.all()) {
            if (!seen.contains(crop.id())) {
                log.warning("Культура " + crop.id() + " без рецепта семени (seed_recipes.crops).");
            }
        }
    }

    /** Рецепты крафта ванильных предметов и ресурсов из эссенций культур (раздел essence_recipes). */
    private void loadEssenceRecipes(ConfigurationSection root) {
        if (root == null) {
            log.warning("В config.yml нет раздела essence_recipes — крафт предметов из эссенций не загружен.");
            return;
        }
        Set<String> coveredEssences = new HashSet<>();
        Set<String> seenPatterns = new HashSet<>();
        for (String id : root.getKeys(false)) {
            ConfigurationSection c = root.getConfigurationSection(id);
            if (c == null) {
                continue;
            }
            String where = "essence_recipes." + id;
            String rawMat = c.getString("result", "").trim();
            Material mat = Material.matchMaterial(rawMat);
            if (mat == null || !mat.isItem() || mat.isAir()) {
                log.warning(where + ": неизвестный ванильный результат «" + rawMat + "» — пропущен.");
                continue;
            }
            int amount = Math.max(1, Math.min(mat.getMaxStackSize(), c.getInt("amount", 1)));
            Material outMat = mat;
            if (c.isList("shapeless")) {
                List<Ing> list = new ArrayList<>();
                for (String spec : c.getStringList("shapeless")) {
                    Ing ing = ing(spec, where + ".shapeless");
                    if (ing == null) {
                        list = null;
                        break;
                    }
                    list.add(ing);
                    if (crops.byId(ing.spec()) != null) {
                        coveredEssences.add(ing.spec());
                    }
                }
                if (list == null || list.isEmpty() || list.size() > 9) {
                    continue;
                }
                List<String> sorted = new ArrayList<>();
                for (Ing i : list) {
                    sorted.add(i.spec());
                }
                sorted.sort(null);
                String patternKey = "shapeless:" + String.join(",", sorted);
                if (!seenPatterns.add(patternKey)) {
                    log.warning(where + ": дублирующийся бесформенный рецепт — пропущен.");
                    continue;
                }
                recipes.add(new Def(id.toLowerCase(Locale.ROOT), Kind.ESSENCE, null, null, list,
                        () -> new ItemStack(outMat, 1), amount, outMat.name(),
                        "shapeless " + specs(list)));
                essenceCount++;
                continue;
            }
            List<String> rows = trimShape(c.getStringList("shape"));
            if (rows.isEmpty() || rows.size() > 3) {
                log.warning(where + ": shape должен содержать 1..3 непустых строки — пропущен.");
                continue;
            }
            Map<Character, Ing> map;
            String essenceId = c.getString("essence", "").trim().toLowerCase(Locale.ROOT);
            if (!essenceId.isEmpty()) {
                Ing ess = ing("mf:" + essenceId, where + ".essence");
                if (ess == null) {
                    continue;
                }
                map = new LinkedHashMap<>();
                map.put('E', ess);
                boolean validChars = true;
                for (String row : rows) {
                    if (row.length() > 3) {
                        validChars = false;
                        break;
                    }
                    for (char ch : row.toCharArray()) {
                        if (ch != ' ' && ch != 'E') {
                            validChars = false;
                            break;
                        }
                    }
                }
                if (!validChars) {
                    log.warning(where + ": при указании essence в shape допустимы только 'E' и пробел — пропущен.");
                    continue;
                }
                coveredEssences.add(essenceId);
            } else {
                map = shapedKeys(rows, c.getConfigurationSection("keys"), where);
                if (map == null) {
                    continue;
                }
                for (Ing i : map.values()) {
                    if (crops.byId(i.spec()) != null) {
                        coveredEssences.add(i.spec());
                    }
                }
            }
            String patternKey = canonicalShapedKey(rows, map);
            if (!seenPatterns.add(patternKey)) {
                log.warning(where + ": дублирующаяся форма рецепта (" + String.join("/", rows) + ") — пропущен.");
                continue;
            }
            recipes.add(new Def(id.toLowerCase(Locale.ROOT), Kind.ESSENCE, rows, map, null,
                    () -> new ItemStack(outMat, 1), amount, outMat.name(),
                    String.join("/", rows) + " " + keyDesc(map)));
            essenceCount++;
        }
        for (CropDefinition crop : crops.all()) {
            if (!crop.id().equals(TierItems.INFERIUM_ESSENCE) && !coveredEssences.contains(crop.id())) {
                log.warning("Эссенция " + crop.id() + " не имеет рецепта крафта предмета (essence_recipes).");
            }
        }
    }

    /** Убирает ведущие/хвостовые пустые строки и столбцы шаблона (как ванильный ShapedRecipePattern.shrink). */
    private static List<String> trimShape(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        int top = 0;
        int bottom = raw.size() - 1;
        while (top <= bottom && raw.get(top).trim().isEmpty()) {
            top++;
        }
        while (bottom >= top && raw.get(bottom).trim().isEmpty()) {
            bottom--;
        }
        if (top > bottom) {
            return List.of();
        }
        int minC = Integer.MAX_VALUE;
        int maxC = -1;
        for (int r = top; r <= bottom; r++) {
            String row = raw.get(r);
            for (int c = 0; c < row.length(); c++) {
                if (row.charAt(c) != ' ') {
                    minC = Math.min(minC, c);
                    maxC = Math.max(maxC, c);
                }
            }
        }
        if (maxC < minC) {
            return List.of();
        }
        List<String> out = new ArrayList<>(bottom - top + 1);
        for (int r = top; r <= bottom; r++) {
            String row = raw.get(r);
            StringBuilder sb = new StringBuilder(maxC - minC + 1);
            for (int c = minC; c <= maxC; c++) {
                sb.append(c < row.length() ? row.charAt(c) : ' ');
            }
            out.add(sb.toString());
        }
        return out;
    }

    /** Канонический ключ shaped-рецепта с учётом горизонтального зеркалирования. */
    private static String canonicalShapedKey(List<String> rows, Map<Character, Ing> map) {
        String a = encodeShaped(rows, map, false);
        String b = encodeShaped(rows, map, true);
        return "shaped:" + (a.compareTo(b) <= 0 ? a : b);
    }

    private static String encodeShaped(List<String> rows, Map<Character, Ing> map, boolean mirror) {
        StringBuilder sb = new StringBuilder();
        for (String row : rows) {
            int len = row.length();
            for (int c = 0; c < len; c++) {
                char ch = row.charAt(mirror ? len - 1 - c : c);
                sb.append(ch == ' ' ? "_" : map.get(ch).spec()).append(',');
            }
            sb.append('|');
        }
        return sb.toString();
    }

    private Map<Character, Ing> shapedKeys(List<String> rows, ConfigurationSection k, String where) {
        if (rows.isEmpty() || rows.size() > 3 || k == null) {
            log.warning(where + ": нужны shape (1..3 строки) и keys.");
            return null;
        }
        Map<Character, Ing> map = new LinkedHashMap<>();
        for (String row : rows) {
            if (row.length() > 3) {
                log.warning(where + ": строка shape длиннее 3 символов.");
                return null;
            }
            for (char ch : row.toCharArray()) {
                if (ch == ' ' || map.containsKey(ch)) {
                    continue;
                }
                Ing ing = ing(k.getString(String.valueOf(ch), ""), where + ".keys." + ch);
                if (ing == null) {
                    return null;
                }
                map.put(ch, ing);
            }
        }
        return map;
    }

    private static String specs(List<Ing> list) {
        List<String> s = new ArrayList<>();
        for (Ing i : list) {
            s.add(i.spec());
        }
        return String.join(" + ", s);
    }

    private static String keyDesc(Map<Character, Ing> map) {
        List<String> s = new ArrayList<>();
        for (Map.Entry<Character, Ing> e : map.entrySet()) {
            s.add(e.getKey() + "=" + e.getValue().spec());
        }
        return String.join(", ", s);
    }

    // =====================================================================================
    // ингредиенты (spec → проверка)
    // =====================================================================================

    /** Предмет без PDC MysticalFarms — значит, обычный ванильный. */
    private boolean plain(ItemStack s) {
        if (!s.hasItemMeta()) {
            return true;
        }
        for (NamespacedKey k : s.getItemMeta().getPersistentDataContainer().getKeys()) {
            if (k.getNamespace().equals(anyMfMarker.getNamespace())) {
                return false;
            }
        }
        return true;
    }

    /** Любой предмет MysticalFarms (эссенция, тир, камень, ингредиент, семя). */
    public boolean isMfItem(ItemStack s) {
        return s != null && !s.getType().isAir() && !plain(s);
    }

    /**
     * spec: {@code MATERIAL} (ванильный предмет без PDC), {@code #tag} (тег предметов minecraft),
     * {@code mf:<id>} (ингредиент / эссенция культуры / тировая эссенция / infusion_stone),
     * {@code tier:N} (эссенция тира N: 1 — inferium_essence, 2..5 — тировые).
     */
    private Ing ing(String rawSpec, String where) {
        String spec = rawSpec == null ? "" : rawSpec.trim();
        if (spec.isEmpty()) {
            log.warning(where + ": пустой ингредиент.");
            return null;
        }
        RecipeChoice sugar = new RecipeChoice.MaterialChoice(Material.SUGAR);
        String lower = spec.toLowerCase(Locale.ROOT);
        if (lower.startsWith("tier:")) {
            int tier;
            try {
                tier = Integer.parseInt(lower.substring(5));
            } catch (NumberFormatException ex) {
                tier = 0;
            }
            if (tier < 1 || tier > TierItems.TIERS.size()) {
                log.warning(where + ": неверный тир «" + spec + "».");
                return null;
            }
            if (tier == 1) {
                return ing("mf:" + TierItems.INFERIUM_ESSENCE, where);
            }
            String id = TierItems.TIERS.get(tier - 1);
            if (tierItems.get(id) == null) {
                log.warning(where + ": тировая эссенция " + id + " не загружена.");
                return null;
            }
            return new Ing(id + "_essence", s -> id.equals(tierItems.tierEssenceId(s)), sugar, "SUGAR");
        }
        if (lower.startsWith("mf:")) {
            String id = lower.substring(3);
            if (ingredients.get(id) != null) {
                return new Ing(id, s -> id.equals(ingredients.ingredientId(s)), sugar, "SUGAR");
            }
            if (crops.byId(id) != null) {
                return new Ing(id, s -> id.equals(essenceItem.essenceId(s)) && tierItems.tierEssenceId(s) == null,
                        sugar, "SUGAR");
            }
            if (id.equals(TierItems.INFUSION_CRYSTAL)) {
                return new Ing(id, tierItems::isInfusionCrystal, sugar, "SUGAR");
            }
            if (id.equals(TierItems.MASTER_INFUSION_CRYSTAL)) {
                return new Ing(id, tierItems::isMasterInfusionCrystal, sugar, "SUGAR");
            }
            TierItems.Def t = tierItems.resolve(id);
            if (t != null && !t.isCrystal()) {
                String tid = t.id();
                return new Ing(t.modelKey(), s -> tid.equals(tierItems.tierEssenceId(s)), sugar, "SUGAR");
            }
            log.warning(where + ": неизвестный предмет MysticalFarms «" + spec + "».");
            return null;
        }
        if (lower.startsWith("#")) {
            String name = lower.substring(1);
            NamespacedKey key = name.contains(":") ? NamespacedKey.fromString(name) : NamespacedKey.minecraft(name);
            Tag<Material> tag = key == null ? null : Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class);
            if (tag == null || tag.getValues().isEmpty()) {
                log.warning(where + ": неизвестный тег предметов «" + spec + "».");
                return null;
            }
            return new Ing(spec, s -> tag.isTagged(s.getType()) && plain(s),
                    new RecipeChoice.MaterialChoice(tag), "#" + key);
        }
        Material m = Material.matchMaterial(spec);
        if (m == null || !m.isItem() || m.isAir()) {
            log.warning(where + ": неизвестный материал «" + spec + "».");
            return null;
        }
        return new Ing(m.name(), s -> s.getType() == m && plain(s), new RecipeChoice.MaterialChoice(m), m.name());
    }

    // =====================================================================================
    // Bukkit-шаблоны
    // =====================================================================================

    /** Сигнатуры Bukkit-шаблонов TierRecipes (крест из сахара) — их не дублируем, чтобы TierRecipes срабатывал первым. */
    private static final Set<String> TIER_TEMPLATE_SIGNATURES = Set.of(
            "shaped:_,SUGAR,_,|SUGAR,_,SUGAR,|_,SUGAR,_,|",
            "shaped:_,SUGAR,_,|SUGAR,SUGAR,SUGAR,|_,SUGAR,_,|",
            "shaped:_,SUGAR,_,|SUGAR,DIAMOND,SUGAR,|_,SUGAR,_,|"
    );

    private void registerTemplates() {
        Map<String, Def> unique = new LinkedHashMap<>();
        for (Def d : recipes) {
            String sig = signature(d);
            if (!TIER_TEMPLATE_SIGNATURES.contains(sig)) {
                unique.putIfAbsent(sig, d);
            }
        }
        int n = 0;
        for (Map.Entry<String, Def> e : unique.entrySet()) {
            Def d = e.getValue();
            String prefix = switch (d.kind()) {
                case SEED -> "seed_tpl_";
                case INGREDIENT -> "ingredient_tpl_";
                case ESSENCE -> "essence_tpl_";
            };
            NamespacedKey key = new NamespacedKey(plugin, prefix + (n++));
            Recipe recipe;
            ItemStack icon = d.result().get();
            if (d.shapeless() != null) {
                ShapelessRecipe r = new ShapelessRecipe(key, icon);
                for (Ing i : d.shapeless()) {
                    r.addIngredient(i.choice());
                }
                recipe = r;
            } else {
                ShapedRecipe r = new ShapedRecipe(key, icon);
                r.shape(d.rows().toArray(new String[0]));
                for (Map.Entry<Character, Ing> k : d.keys().entrySet()) {
                    r.setIngredient(k.getKey(), k.getValue().choice());
                }
                recipe = r;
            }
            Bukkit.removeRecipe(key);
            if (Bukkit.addRecipe(recipe)) {
                keys.add(key);
            } else {
                log.warning("Не удалось зарегистрировать шаблон рецепта " + key);
            }
        }
    }

    private static String signature(Def d) {
        StringBuilder sb = new StringBuilder();
        if (d.shapeless() != null) {
            List<String> s = new ArrayList<>();
            for (Ing i : d.shapeless()) {
                s.add(i.sig());
            }
            s.sort(null);
            sb.append("shapeless:").append(String.join(",", s));
        } else {
            sb.append("shaped:");
            for (String row : d.rows()) {
                for (char ch : row.toCharArray()) {
                    sb.append(ch == ' ' ? "_" : d.keys().get(ch).sig()).append(',');
                }
                sb.append('|');
            }
        }
        return sb.toString();
    }

    public void unregister() {
        for (NamespacedKey key : keys) {
            Bukkit.removeRecipe(key);
        }
        keys.clear();
    }

    private boolean isOurs(Recipe recipe) {
        return recipe instanceof Keyed keyed && keys.contains(keyed.getKey());
    }

    // =====================================================================================
    // сопоставление сетки
    // =====================================================================================

    private static boolean empty(ItemStack s) {
        return s == null || s.getType().isAir() || s.getAmount() <= 0;
    }

    private Match match(ItemStack[] m) {
        if (m == null || (m.length != 9 && m.length != 4)) {
            return null;
        }
        for (Def d : recipes) {
            List<Integer> slots = d.shapeless() != null ? matchShapeless(d, m) : matchShaped(d, m);
            if (slots != null) {
                return new Match(d, slots);
            }
        }
        return null;
    }

    private static List<Integer> matchShaped(Def d, ItemStack[] m) {
        int w = m.length == 9 ? 3 : 2;
        int minR = w, minC = w, maxR = -1, maxC = -1;
        for (int i = 0; i < m.length; i++) {
            if (!empty(m[i])) {
                int r = i / w, c = i % w;
                minR = Math.min(minR, r);
                maxR = Math.max(maxR, r);
                minC = Math.min(minC, c);
                maxC = Math.max(maxC, c);
            }
        }
        if (maxR < 0) {
            return null;
        }
        int ph = d.rows().size();
        int pw = 0;
        for (String row : d.rows()) {
            pw = Math.max(pw, row.length());
        }
        // ведущие/хвостовые пустые строки и столбцы шаблона не учитываем: шаблоны в конфиге без них
        if (maxR - minR + 1 != ph || maxC - minC + 1 != pw) {
            return null;
        }
        for (int mirror = 0; mirror < 2; mirror++) {
            List<Integer> used = new ArrayList<>();
            boolean ok = true;
            for (int r = 0; r < ph && ok; r++) {
                String row = d.rows().get(r);
                for (int c = 0; c < pw; c++) {
                    int pc = mirror == 1 ? pw - 1 - c : c;
                    char ch = pc < row.length() ? row.charAt(pc) : ' ';
                    int slot = (minR + r) * w + (minC + c);
                    ItemStack s = m[slot];
                    if (ch == ' ') {
                        if (!empty(s)) {
                            ok = false;
                            break;
                        }
                    } else {
                        if (empty(s) || !d.keys().get(ch).test().test(s)) {
                            ok = false;
                            break;
                        }
                        used.add(slot);
                    }
                }
            }
            if (ok) {
                return used;
            }
        }
        return null;
    }

    private static List<Integer> matchShapeless(Def d, ItemStack[] m) {
        List<Integer> filled = new ArrayList<>();
        for (int i = 0; i < m.length; i++) {
            if (!empty(m[i])) {
                filled.add(i);
            }
        }
        if (filled.size() != d.shapeless().size()) {
            return null;
        }
        boolean[] taken = new boolean[filled.size()];
        return assign(d.shapeless(), 0, filled, m, taken) ? filled : null;
    }

    private static boolean assign(List<Ing> ings, int idx, List<Integer> filled, ItemStack[] m, boolean[] taken) {
        if (idx == ings.size()) {
            return true;
        }
        for (int j = 0; j < filled.size(); j++) {
            if (!taken[j] && ings.get(idx).test().test(m[filled.get(j)])) {
                taken[j] = true;
                if (assign(ings, idx + 1, filled, m, taken)) {
                    return true;
                }
                taken[j] = false;
            }
        }
        return false;
    }

    private static ItemStack resultOf(Match match) {
        ItemStack out = match.def().result().get();
        out.setAmount(match.def().amount());
        return out;
    }

    // =====================================================================================
    // события
    // =====================================================================================

    /** HIGHEST: выполняется после TierRecipes (HIGH), который обнуляет чужие рецепты с эссенциями. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepare(PrepareItemCraftEvent e) {
        CraftingInventory inv = e.getInventory();
        Recipe recipe = e.getRecipe();
        if (isOurs(recipe)) {
            Match match = match(inv.getMatrix());
            inv.setResult(match == null ? null : resultOf(match));
            return;
        }
        if (recipe == null) {
            return;
        }
        // рецепты MysticalFarms (тиры/камень инфузии) обрабатывает TierRecipes (HIGH);
        // если TierRecipes не нашёл тировый рецепт (result == null), проверяем наши эссенции в форме креста
        if (recipe instanceof Keyed keyed && keyed.getKey().getNamespace().equals(anyMfMarker.getNamespace())) {
            if (inv.getResult() == null) {
                Match match = match(inv.getMatrix());
                if (match != null) {
                    inv.setResult(resultOf(match));
                }
            }
            return;
        }
        // ингредиенты/семена/эссенции MysticalFarms не годятся как ванильный сахар или семена пшеницы
        for (ItemStack s : inv.getMatrix()) {
            if (!empty(s) && isMfItem(s)) {
                inv.setResult(null);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCraft(CraftItemEvent e) {
        Recipe recipe = e.getRecipe();
        boolean ours = isOurs(recipe);
        boolean ourNs = !ours && recipe instanceof Keyed keyed
                && keyed.getKey().getNamespace().equals(anyMfMarker.getNamespace());
        if (!ours && !ourNs) {
            return;
        }
        if (ourNs && e.isCancelled()) {
            // Уже обработано TierRecipes (HIGH)
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }
        CraftingInventory inv = e.getInventory();
        ItemStack[] m = inv.getMatrix();
        Match match = match(m);
        if (match == null) {
            inv.setResult(null);
            return;
        }
        ItemStack one = resultOf(match);
        int per = one.getAmount();
        ClickType click = e.getClick();
        int crafts = 0;
        if (click == ClickType.LEFT || click == ClickType.RIGHT) {
            ItemStack cursor = player.getItemOnCursor();
            if (empty(cursor)) {
                player.setItemOnCursor(one);
                crafts = 1;
            } else if (cursor.isSimilar(one) && cursor.getAmount() + per <= cursor.getMaxStackSize()) {
                cursor.setAmount(cursor.getAmount() + per);
                player.setItemOnCursor(cursor);
                crafts = 1;
            }
        } else if (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) {
            int want = Integer.MAX_VALUE;
            for (int slot : match.slots()) {
                want = Math.min(want, m[slot].getAmount());
            }
            int fit = Math.min(want, freeSpace(player, one) / per);
            if (fit > 0) {
                int total = fit * per;
                while (total > 0) {
                    ItemStack give = one.clone();
                    int n = Math.min(total, give.getMaxStackSize());
                    give.setAmount(n);
                    total -= n;
                    for (ItemStack left : player.getInventory().addItem(give).values()) {
                        player.getWorld().dropItemNaturally(player.getLocation(), left);
                    }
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
        List<ItemStack> extra = new ArrayList<>();
        for (int slot : match.slots()) {
            ItemStack s = m[slot];
            Material remainder = s.getType().getCraftingRemainingItem();
            ItemStack left = shrink(s, crafts);
            if (remainder != null && !remainder.isAir()) {
                if (left == null) {
                    left = new ItemStack(remainder, crafts);
                } else {
                    extra.add(new ItemStack(remainder, crafts));
                }
            }
            m[slot] = left;
        }
        inv.setMatrix(m);
        for (ItemStack x : extra) {
            for (ItemStack left : player.getInventory().addItem(x).values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), left);
            }
        }
        Match next = match(inv.getMatrix());
        inv.setResult(next == null ? null : resultOf(next));
        player.playSound(player.getLocation(),
                match.def().seed() ? Sound.BLOCK_ENCHANTMENT_TABLE_USE : Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.2f);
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

    public record GuideRecipe(String id, String kind, List<String> rows, Map<Character, String> keys,
                              List<String> shapeless, int amount) { }

    /** Уже загруженные рецепты для меню LAFun1. Новых рецептов здесь нет. */
    public List<GuideRecipe> guideRecipes() {
        List<GuideRecipe> out = new ArrayList<>();
        for (Def def : recipes) {
            Map<Character, String> keySpecs = new LinkedHashMap<>();
            if (def.keys() != null) {
                for (Map.Entry<Character, Ing> entry : def.keys().entrySet()) {
                    keySpecs.put(entry.getKey(), entry.getValue().spec());
                }
            }
            List<String> shapeless = new ArrayList<>();
            if (def.shapeless() != null) {
                for (Ing ing : def.shapeless()) {
                    shapeless.add(ing.spec());
                }
            }
            out.add(new GuideRecipe(def.id(), def.kind().name(),
                    def.rows() == null ? List.of() : List.copyOf(def.rows()),
                    keySpecs, shapeless, def.amount()));
        }
        return out;
    }

    /** Строки рецептов для журнала: "copper_seeds ← MEM/ESE/MEM M=COPPER_INGOT, ...". */
    public List<String> describe() {
        List<String> out = new ArrayList<>();
        for (Def d : recipes) {
            String tag = switch (d.kind()) {
                case SEED -> "[семя] ";
                case INGREDIENT -> "[ингредиент] ";
                case ESSENCE -> "[эссенция] ";
            };
            out.add(tag + d.id() + (d.amount() > 1 ? " ×" + d.amount() : "")
                    + " ← " + d.describe());
        }
        return out;
    }
}
