package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Тировые эссенции (prudentium, tercium, imperium, supremium) и кристаллы инфузии
 * ({@code infusion_crystal} на 1000 использований и бесконечный {@code master_infusion_crystal}).
 * Как и {@link EssenceItem}: {@link Material#SUGAR} со строковым custom_model_data (ключ в sugar.json пака lol).
 * Inferium — обычная культура-эссенция из config.yml, здесь только как нижний тир.
 */
public final class TierItems {

    public static final String INFUSION_CRYSTAL = "infusion_crystal";
    public static final String MASTER_INFUSION_CRYSTAL = "master_infusion_crystal";
    public static final String INFERIUM = "inferium";
    public static final String INFERIUM_ESSENCE = "inferium_essence";
    public static final int DEFAULT_CRYSTAL_USES = 1000;
    /** Порядок тиров: индекс = номер тира − 1. */
    public static final List<String> TIERS = List.of("inferium", "prudentium", "tercium", "imperium", "supremium");
    /** Все тиры эссенций, включая 6-й тир (Инсаниум из Mystical Agradditions). */
    public static final List<String> ALL_TIERS = List.of("inferium", "prudentium", "tercium", "imperium", "supremium", "insanium");

    public enum Kind { ESSENCE, CRYSTAL, MASTER_CRYSTAL }

    /** Предмет-тир: id ("prudentium"…"master_infusion_crystal"), русское имя, цвет, номер тира (0 у кристаллов). */
    public record Def(String id, String displayName, int color, int tier, Kind kind) {
        /** Строковый custom_model_data и значение PDC essence_id для эссенций. */
        public String modelKey() {
            return kind == Kind.ESSENCE ? id + "_essence" : id;
        }

        public boolean isCrystal() {
            return kind == Kind.CRYSTAL || kind == Kind.MASTER_CRYSTAL;
        }

        public boolean isMasterCrystal() {
            return kind == Kind.MASTER_CRYSTAL;
        }
    }

    private final Logger log;
    private final CropRegistry crops;
    private final EssenceItem essenceItem;
    private final NamespacedKey essenceKey;
    private final NamespacedKey typeKey;
    private final NamespacedKey tierKey;
    private final NamespacedKey usesKey;
    private final NamespacedKey maxUsesKey;
    private final Map<String, Def> defs = new LinkedHashMap<>();
    private int infusionCrystalMaxUses = DEFAULT_CRYSTAL_USES;

    public TierItems(Plugin plugin, CropRegistry crops, EssenceItem essenceItem) {
        this.log = plugin.getLogger();
        this.crops = crops;
        this.essenceItem = essenceItem;
        this.essenceKey = new NamespacedKey(plugin, "essence_id");
        this.typeKey = new NamespacedKey(plugin, "item_type");
        this.tierKey = new NamespacedKey(plugin, "essence_tier");
        this.usesKey = new NamespacedKey(plugin, "uses_left");
        this.maxUsesKey = new NamespacedKey(plugin, "max_uses");
    }

    /** Читает раздел tier_items из config.yml; недостающие значения берутся из встроенных. */
    public void load(FileConfiguration config) {
        defs.clear();
        ConfigurationSection s = config.getConfigurationSection("tier_items");
        add(s, "prudentium", "Прудентиевая эссенция", 0x46BE3C, 2, Kind.ESSENCE);
        add(s, "tercium", "Терциевая эссенция", 0xFA9628, 3, Kind.ESSENCE);
        add(s, "imperium", "Империевая эссенция", 0x32AAF0, 4, Kind.ESSENCE);
        add(s, "supremium", "Супремиевая эссенция", 0xF03C32, 5, Kind.ESSENCE);
        add(s, "insanium", "Инсаниумовая эссенция", 0x9C32FF, 6, Kind.ESSENCE);
        add(s, INFUSION_CRYSTAL, "Кристалл инфузии", 0x55E678, 0, Kind.CRYSTAL);
        add(s, MASTER_INFUSION_CRYSTAL, "Мастер-кристалл инфузии", 0xC850FF, 0, Kind.MASTER_CRYSTAL);

        ConfigurationSection crystalSec = s == null ? null : s.getConfigurationSection(INFUSION_CRYSTAL);
        int configuredUses = crystalSec == null ? DEFAULT_CRYSTAL_USES : crystalSec.getInt("max_uses", DEFAULT_CRYSTAL_USES);
        infusionCrystalMaxUses = Math.max(1, configuredUses);

        log.info("Загружено тировых предметов: " + defs.size() + " " + defs.keySet()
                + " (прочность Кристалла инфузии: " + infusionCrystalMaxUses + ")");
    }

    private void add(ConfigurationSection root, String id, String name, int color, int tier, Kind kind) {
        ConfigurationSection c = root == null ? null : root.getConfigurationSection(id);
        String displayName = c == null ? name : c.getString("display_name", name);
        int rgb = color;
        if (c != null) {
            String raw = c.getString("color", "").trim();
            if (raw.startsWith("#")) {
                raw = raw.substring(1);
            }
            if (!raw.isEmpty()) {
                try {
                    if (raw.length() != 6) {
                        throw new NumberFormatException(raw);
                    }
                    rgb = Integer.parseInt(raw, 16) & 0xFFFFFF;
                } catch (NumberFormatException ex) {
                    log.warning("tier_items." + id + ": неверный color «" + c.getString("color") + "» — используется по умолчанию.");
                }
            }
        }
        defs.put(id, new Def(id, displayName, rgb, tier, kind));
    }

    public int infusionCrystalMaxUses() {
        return infusionCrystalMaxUses;
    }

    public Set<String> ids() {
        return Collections.unmodifiableSet(defs.keySet());
    }

    public List<Def> all() {
        return List.copyOf(defs.values());
    }

    public Def get(String id) {
        return id == null ? null : defs.get(id);
    }

    /** Находит предмет по id, ключу модели или короткому имени (prudentium, tertium, crystal, master_crystal и т.д.). */
    public Def resolve(String input) {
        if (input == null) {
            return null;
        }
        String k = input.toLowerCase(Locale.ROOT).trim();
        if (k.endsWith("_essence")) {
            k = k.substring(0, k.length() - "_essence".length());
        }
        if (k.equals("tertium")) {
            k = "tercium";
        }
        if (k.equals("crystal") || k.equals("infusion") || k.equals("infusioncrystal")
                || k.equals("infusion_stone") || k.equals("stone")) {
            k = INFUSION_CRYSTAL;
        } else if (k.equals("master") || k.equals("master_crystal") || k.equals("mastercrystal")
                || k.equals("master_infusion")) {
            k = MASTER_INFUSION_CRYSTAL;
        }
        return defs.get(k);
    }

    // ---------- создание ----------

    public ItemStack create(Def def, int amount) {
        int clamped = def.isCrystal() ? 1 : Math.max(1, Math.min(64, amount));
        ItemStack stack = new ItemStack(Material.SUGAR, clamped);
        ItemMeta meta = stack.getItemMeta();
        meta.itemName(Component.text(def.displayName(), TextColor.color(def.color())));
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(def.modelKey()));
        meta.setCustomModelDataComponent(cmd);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (def.kind() == Kind.CRYSTAL) {
            meta.setMaxStackSize(1);
            pdc.set(typeKey, PersistentDataType.STRING, INFUSION_CRYSTAL);
            pdc.set(usesKey, PersistentDataType.INTEGER, infusionCrystalMaxUses);
            pdc.set(maxUsesKey, PersistentDataType.INTEGER, infusionCrystalMaxUses);
            meta.lore(crystalLore(infusionCrystalMaxUses, infusionCrystalMaxUses));
        } else if (def.kind() == Kind.MASTER_CRYSTAL) {
            meta.setMaxStackSize(1);
            meta.setEnchantmentGlintOverride(true);
            pdc.set(typeKey, PersistentDataType.STRING, MASTER_INFUSION_CRYSTAL);
            meta.lore(masterCrystalLore());
        } else {
            pdc.set(essenceKey, PersistentDataType.STRING, def.modelKey());
            pdc.set(typeKey, PersistentDataType.STRING, "tier_essence");
            pdc.set(tierKey, PersistentDataType.INTEGER, def.tier());
            meta.lore(essenceLore(def));
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private String nameOfTier(String tierId) {
        if (tierId.equals(INFERIUM)) {
            CropDefinition inf = crops.byId(INFERIUM_ESSENCE);
            return inf == null ? "Инфериевая эссенция" : inf.displayName();
        }
        Def d = defs.get(tierId);
        return d == null ? tierId : d.displayName();
    }

    private List<Component> crystalLore(int usesLeft, int maxUses) {
        List<Component> lines = new ArrayList<>();
        lines.add(line("Используется для крафта тировых эссенций", NamedTextColor.GREEN));
        lines.add(line("Использований: " + usesLeft + " / " + maxUses, NamedTextColor.YELLOW));
        lines.add(line("Возвращается в верстак (−1 прочность за крафт)", NamedTextColor.GRAY));
        lines.add(line("Крафт: 4 × " + nameOfTier(INFERIUM) + " по углам + 4 × Осколок процветания крестом + алмаз", NamedTextColor.DARK_GRAY));
        return lines;
    }

    private List<Component> masterCrystalLore() {
        List<Component> lines = new ArrayList<>();
        lines.add(line("Используется для крафта тировых эссенций", NamedTextColor.LIGHT_PURPLE));
        lines.add(line("Бесконечный: не теряет прочность и не ломается", NamedTextColor.GOLD));
        lines.add(line("Крафт: 4 × " + nameOfTier("supremium") + " по углам + 4 × Осколок процветания крестом + Супремиевый самоцвет", NamedTextColor.DARK_GRAY));
        return lines;
    }

    private List<Component> essenceLore(Def def) {
        List<Component> lines = new ArrayList<>();
        String prev = ALL_TIERS.get(def.tier() - 2);
        lines.add(line("Тировая эссенция · тир " + def.tier(), NamedTextColor.GRAY));
        lines.add(line("Крафт: 4 × " + nameOfTier(prev) + " крестом + Кристалл инфузии в центре", NamedTextColor.DARK_GRAY));
        if (def.tier() <= 5) {
            lines.add(line("ПКМ по пашне — превратить её в пашню этого тира", NamedTextColor.YELLOW));
        } else {
            lines.add(line("Высший тир · уголь, яблоко и пробуждённое дальнобойное оружие", NamedTextColor.LIGHT_PURPLE));
        }
        return lines;
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    // ---------- распознавание и прочность ----------

    private static PersistentDataContainer pdc(ItemStack stack) {
        return stack.getItemMeta().getPersistentDataContainer();
    }

    private static boolean isSugar(ItemStack stack) {
        return stack != null && stack.getType() == Material.SUGAR && stack.hasItemMeta();
    }

    /** id тировой эссенции ("prudentium"…"supremium") по PDC, иначе null. Inferium здесь не считается. */
    public String tierEssenceId(ItemStack stack) {
        if (!isSugar(stack)) {
            return null;
        }
        PersistentDataContainer p = pdc(stack);
        String type = p.get(typeKey, PersistentDataType.STRING);
        String id = p.get(essenceKey, PersistentDataType.STRING);
        if (!"tier_essence".equals(type) || id == null || !id.endsWith("_essence")) {
            return null;
        }
        String tier = id.substring(0, id.length() - "_essence".length());
        Def def = defs.get(tier);
        return def != null && !def.isCrystal() ? tier : null;
    }

    /** Тир предмета-эссенции среди inferium…supremium (по PDC), иначе null. */
    public String tierOf(ItemStack stack) {
        String t = tierEssenceId(stack);
        if (t != null) {
            return t;
        }
        return INFERIUM_ESSENCE.equals(essenceItem.essenceId(stack)) ? INFERIUM : null;
    }

    public boolean isInfusionCrystal(ItemStack stack) {
        if (!isSugar(stack)) {
            return false;
        }
        return INFUSION_CRYSTAL.equals(pdc(stack).get(typeKey, PersistentDataType.STRING));
    }

    public boolean isMasterInfusionCrystal(ItemStack stack) {
        if (!isSugar(stack)) {
            return false;
        }
        return MASTER_INFUSION_CRYSTAL.equals(pdc(stack).get(typeKey, PersistentDataType.STRING));
    }

    public boolean isAnyCrystal(ItemStack stack) {
        return isInfusionCrystal(stack) || isMasterInfusionCrystal(stack);
    }

    /** Оставшиеся использования у обычного Кристалла инфузии; 0 для иных предметов. */
    public int getUsesLeft(ItemStack stack) {
        if (!isInfusionCrystal(stack)) {
            return 0;
        }
        Integer v = pdc(stack).get(usesKey, PersistentDataType.INTEGER);
        return v == null ? infusionCrystalMaxUses : v;
    }

    public int getMaxUses(ItemStack stack) {
        if (!isInfusionCrystal(stack)) {
            return infusionCrystalMaxUses;
        }
        Integer v = pdc(stack).get(maxUsesKey, PersistentDataType.INTEGER);
        return (v == null || v <= 0) ? infusionCrystalMaxUses : v;
    }

    /**
     * Возвращает копию Кристалла инфузии с обновлённым числом использований и лором,
     * либо {@code null}, если прочность исчерпана ({@code usesLeft <= 0}).
     */
    public ItemStack withUsesLeft(ItemStack crystal, int usesLeft) {
        if (!isInfusionCrystal(crystal) || usesLeft <= 0) {
            return null;
        }
        ItemStack copy = crystal.clone();
        copy.setAmount(1);
        ItemMeta meta = copy.getItemMeta();
        meta.setMaxStackSize(1);
        int maxUses = Math.max(usesLeft, getMaxUses(copy));
        PersistentDataContainer p = meta.getPersistentDataContainer();
        p.set(usesKey, PersistentDataType.INTEGER, usesLeft);
        p.set(maxUsesKey, PersistentDataType.INTEGER, maxUses);
        meta.lore(crystalLore(usesLeft, maxUses));
        copy.setItemMeta(meta);
        return copy;
    }

    /** Любой предмет MysticalFarms-эссенции/кристалла (включая старый infusion_stone для защиты от ванильных рецептов). */
    public boolean isMfEssence(ItemStack stack) {
        if (isAnyCrystal(stack) || tierEssenceId(stack) != null || essenceItem.essenceId(stack) != null) {
            return true;
        }
        return isSugar(stack) && "infusion_stone".equals(pdc(stack).get(typeKey, PersistentDataType.STRING));
    }
}
