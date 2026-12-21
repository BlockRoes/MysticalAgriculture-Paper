package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.inventory.meta.components.FoodComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffectType;

/**
 * Тировый уголь (6 тиров: Инфериевый → Инсаниумовый) и тировые яблоки с баффами (6 тиров)
 * из официального аддона Mystical Agradditions 1.21 ({@code BlakeBr0/MysticalAgradditions}).
 */
public final class AgradditionsItems {

    public static final String TYPE_COAL = "essence_coal";
    public static final String TYPE_APPLE = "essence_apple";
    public static final int DEFAULT_APPLE_DURATION_SECONDS = 180;

    public record CoalDef(
            String tier,
            String displayName,
            int color,
            int burnTicks,
            String essenceName) {
        public String id() {
            return tier + "_coal";
        }

        public int vanillaItemsSmelted() {
            return burnTicks / 200;
        }
    }

    public record EffectInfo(PotionEffectType type, String ruName) { }

    public record AppleDef(
            String tier,
            String displayName,
            int color,
            int nutrition,
            float saturationModifier,
            List<EffectInfo> effects,
            String essenceName) {
        public String id() {
            return tier + "_apple";
        }

        /** Итоговое насыщение в единицах Paper FoodComponent (= nutrition * saturationModifier * 2). */
        public float saturation() {
            return nutrition * saturationModifier * 2.0f;
        }
    }

    private final NamespacedKey typeKey;
    private final NamespacedKey coalTierKey;
    private final NamespacedKey appleTierKey;
    private final Map<String, CoalDef> coals = new LinkedHashMap<>();
    private final Map<String, AppleDef> apples = new LinkedHashMap<>();
    private int appleDurationSeconds = DEFAULT_APPLE_DURATION_SECONDS;

    public AgradditionsItems(Plugin plugin) {
        this.typeKey = new NamespacedKey(plugin, "item_type");
        this.coalTierKey = new NamespacedKey(plugin, "coal_tier");
        this.appleTierKey = new NamespacedKey(plugin, "apple_tier");
        registerDefaults();
    }

    private void registerDefaults() {
        // Время горения 1-в-1 из ModItems.java (BlakeBr0/MysticalAgradditions 1.21)
        addCoal(new CoalDef("inferium", "Инфериевый уголь", 0x82D628, 2400, "Инфериевая эссенция"));
        addCoal(new CoalDef("prudentium", "Прудентиевый уголь", 0x46BE3C, 4800, "Прудентиевая эссенция"));
        addCoal(new CoalDef("tercium", "Терциевый уголь", 0xFA9628, 9600, "Терциевая эссенция"));
        addCoal(new CoalDef("imperium", "Империевый уголь", 0x32AAF0, 19200, "Империевая эссенция"));
        addCoal(new CoalDef("supremium", "Супремиевый уголь", 0xF03C32, 38400, "Супремиевая эссенция"));
        addCoal(new CoalDef("insanium", "Инсаниумовый уголь", 0x9C32FF, 76800, "Инсаниумовая эссенция"));

        // Статы и баффы 1-в-1 из EssenceAppleTier.java (BlakeBr0/MysticalAgradditions 1.21)
        EffectInfo absorption = new EffectInfo(PotionEffectType.ABSORPTION, "Поглощение II");
        EffectInfo speed = new EffectInfo(PotionEffectType.SPEED, "Скорость II");
        EffectInfo resistance = new EffectInfo(PotionEffectType.RESISTANCE, "Сопротивление II");
        EffectInfo regeneration = new EffectInfo(PotionEffectType.REGENERATION, "Регенерация II");
        EffectInfo strength = new EffectInfo(PotionEffectType.STRENGTH, "Сила II");
        EffectInfo haste = new EffectInfo(PotionEffectType.HASTE, "Спешка II");

        addApple(new AppleDef("inferium", "Инфериевое яблоко", 0x82D628, 6, 0.3f,
                List.of(absorption), "Инфериевая эссенция"));
        addApple(new AppleDef("prudentium", "Прудентиевое яблоко", 0x46BE3C, 8, 0.4f,
                List.of(absorption, speed), "Прудентиевая эссенция"));
        addApple(new AppleDef("tercium", "Терциевое яблоко", 0xFA9628, 10, 0.5f,
                List.of(absorption, speed, resistance), "Терциевая эссенция"));
        addApple(new AppleDef("imperium", "Империевое яблоко", 0x32AAF0, 12, 0.6f,
                List.of(absorption, speed, resistance, regeneration), "Империевая эссенция"));
        addApple(new AppleDef("supremium", "Супремиевое яблоко", 0xF03C32, 16, 0.7f,
                List.of(absorption, speed, resistance, regeneration, strength), "Супремиевая эссенция"));
        addApple(new AppleDef("insanium", "Инсаниумовое яблоко", 0x9C32FF, 20, 0.8f,
                List.of(absorption, speed, resistance, regeneration, strength, haste), "Инсаниумовая эссенция"));
    }

    private void addCoal(CoalDef def) {
        coals.put(def.tier(), def);
    }

    private void addApple(AppleDef def) {
        apples.put(def.tier(), def);
    }

    public void load(FileConfiguration config) {
        int sec = config.getInt("agradditions.essence_apple_duration_seconds", DEFAULT_APPLE_DURATION_SECONDS);
        this.appleDurationSeconds = Math.max(1, sec);
    }

    public int appleDurationSeconds() {
        return appleDurationSeconds;
    }

    public List<String> coalTiers() {
        return List.copyOf(coals.keySet());
    }

    public List<String> coalIds() {
        List<String> out = new ArrayList<>(coals.size());
        for (CoalDef d : coals.values()) {
            out.add(d.id());
        }
        return Collections.unmodifiableList(out);
    }

    public List<String> appleTiers() {
        return List.copyOf(apples.keySet());
    }

    public List<String> appleIds() {
        List<String> out = new ArrayList<>(apples.size());
        for (AppleDef d : apples.values()) {
            out.add(d.id());
        }
        return Collections.unmodifiableList(out);
    }

    public List<String> allIds() {
        List<String> out = new ArrayList<>(coals.size() + apples.size());
        out.addAll(coalIds());
        out.addAll(appleIds());
        return Collections.unmodifiableList(out);
    }

    private static String normTier(String input, String suffix) {
        if (input == null) {
            return null;
        }
        String k = input.toLowerCase(Locale.ROOT).trim();
        if (k.endsWith(suffix)) {
            k = k.substring(0, k.length() - suffix.length());
        }
        if (k.equals("tertium")) {
            k = "tercium";
        }
        return k;
    }

    public CoalDef getCoal(String tierOrId) {
        String t = normTier(tierOrId, "_coal");
        return t == null ? null : coals.get(t);
    }

    public AppleDef getApple(String tierOrId) {
        String t = normTier(tierOrId, "_apple");
        return t == null ? null : apples.get(t);
    }

    public ItemStack createCoal(String tierOrId, int amount) {
        CoalDef def = getCoal(tierOrId);
        if (def == null) {
            return null;
        }
        int clamped = Math.max(1, Math.min(64, amount));
        ItemStack stack = new ItemStack(Material.COAL, clamped);
        ItemMeta meta = stack.getItemMeta();
        meta.itemName(Component.text(def.displayName(), TextColor.color(def.color())));
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(def.id()));
        meta.setCustomModelDataComponent(cmd);

        List<Component> lore = new ArrayList<>();
        lore.add(line("Топливо Mystical Agradditions", NamedTextColor.GRAY));
        lore.add(line("Горение: " + def.burnTicks() + " тиков (" + def.vanillaItemsSmelted() + " предм. в обычной печи)", NamedTextColor.YELLOW));
        lore.add(line("В тировых печах бонус экономичности суммируется", NamedTextColor.AQUA));
        lore.add(line("Крафт: 1 × Уголь + 2 × " + def.essenceName(), NamedTextColor.DARK_GRAY));
        meta.lore(lore);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(typeKey, PersistentDataType.STRING, TYPE_COAL);
        pdc.set(coalTierKey, PersistentDataType.STRING, def.tier());
        stack.setItemMeta(meta);
        return stack;
    }

    public ItemStack createApple(String tierOrId, int amount) {
        AppleDef def = getApple(tierOrId);
        if (def == null) {
            return null;
        }
        int clamped = Math.max(1, Math.min(64, amount));
        ItemStack stack = new ItemStack(Material.APPLE, clamped);
        ItemMeta meta = stack.getItemMeta();
        meta.itemName(Component.text(def.displayName(), TextColor.color(def.color())));
        meta.setEnchantmentGlintOverride(true);
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(def.id()));
        meta.setCustomModelDataComponent(cmd);

        FoodComponent food = meta.getFood();
        food.setNutrition(def.nutrition());
        food.setSaturation(def.saturation());
        food.setCanAlwaysEat(true);
        meta.setFood(food);

        String durLabel = formatDuration(appleDurationSeconds);
        List<Component> lore = new ArrayList<>();
        lore.add(line("Еда Mystical Agradditions · можно есть при полном голоде", NamedTextColor.GRAY));
        lore.add(line("Сытость: +" + def.nutrition() + " · Насыщение: " + String.format(Locale.US, "%.1f", def.saturation()), NamedTextColor.GOLD));
        lore.add(line("Эффекты (" + durLabel + ", длительность суммируется):", NamedTextColor.AQUA));
        for (EffectInfo e : def.effects()) {
            lore.add(line("  • " + e.ruName() + " (" + durLabel + ")", NamedTextColor.GREEN));
        }
        lore.add(line("Крафт: 4 × " + def.essenceName() + " крестом + Золотое яблоко в центре", NamedTextColor.DARK_GRAY));
        meta.lore(lore);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(typeKey, PersistentDataType.STRING, TYPE_APPLE);
        pdc.set(appleTierKey, PersistentDataType.STRING, def.tier());
        stack.setItemMeta(meta);
        return stack;
    }

    public String coalTier(ItemStack stack) {
        if (stack == null || stack.getType() != Material.COAL || !stack.hasItemMeta()) {
            return null;
        }
        PersistentDataContainer pdc = stack.getItemMeta().getPersistentDataContainer();
        if (!TYPE_COAL.equals(pdc.get(typeKey, PersistentDataType.STRING))) {
            return null;
        }
        String t = pdc.get(coalTierKey, PersistentDataType.STRING);
        return t != null && coals.containsKey(t) ? t : null;
    }

    public String appleTier(ItemStack stack) {
        if (stack == null || stack.getType() != Material.APPLE || !stack.hasItemMeta()) {
            return null;
        }
        PersistentDataContainer pdc = stack.getItemMeta().getPersistentDataContainer();
        if (!TYPE_APPLE.equals(pdc.get(typeKey, PersistentDataType.STRING))) {
            return null;
        }
        String t = pdc.get(appleTierKey, PersistentDataType.STRING);
        return t != null && apples.containsKey(t) ? t : null;
    }

    private static String formatDuration(int seconds) {
        int mins = seconds / 60;
        int secs = seconds % 60;
        return mins + ":" + String.format(Locale.ROOT, "%02d", secs);
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }
}
