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
 * Тировые эссенции (prudentium, tercium, imperium, supremium) и Камень инфузии.
 * Как и {@link EssenceItem}: {@link Material#SUGAR} со строковым custom_model_data (ключ в sugar.json пака lol)
 * и PDC-тегом {@code essence_id}. Inferium — обычная культура-эссенция из config.yml, здесь только как нижний тир.
 */
public final class TierItems {

    public static final String INFUSION_STONE = "infusion_stone";
    public static final String INFERIUM = "inferium";
    public static final String INFERIUM_ESSENCE = "inferium_essence";
    /** Порядок тиров: индекс = номер тира − 1. */
    public static final List<String> TIERS = List.of("inferium", "prudentium", "tercium", "imperium", "supremium");

    /** Предмет-тир: id ("prudentium"…"infusion_stone"), русское имя, цвет, номер тира (0 у камня). */
    public record Def(String id, String displayName, int color, int tier, boolean stone) {
        /** Строковый custom_model_data и значение PDC essence_id. */
        public String modelKey() {
            return stone ? id : id + "_essence";
        }
    }

    private final Logger log;
    private final CropRegistry crops;
    private final EssenceItem essenceItem;
    private final NamespacedKey essenceKey;
    private final NamespacedKey typeKey;
    private final NamespacedKey tierKey;
    private final NamespacedKey stoneKey;
    private final Map<String, Def> defs = new LinkedHashMap<>();

    public TierItems(Plugin plugin, CropRegistry crops, EssenceItem essenceItem) {
        this.log = plugin.getLogger();
        this.crops = crops;
        this.essenceItem = essenceItem;
        this.essenceKey = new NamespacedKey(plugin, "essence_id");
        this.typeKey = new NamespacedKey(plugin, "item_type");
        this.tierKey = new NamespacedKey(plugin, "essence_tier");
        this.stoneKey = new NamespacedKey(plugin, "infusion_stone");
    }

    /** Читает раздел tier_items из config.yml; недостающие значения берутся из встроенных. */
    public void load(FileConfiguration config) {
        defs.clear();
        ConfigurationSection s = config.getConfigurationSection("tier_items");
        add(s, "prudentium", "Прудентиевая эссенция", 0x46BE3C, 2, false);
        add(s, "tercium", "Терциевая эссенция", 0xFA9628, 3, false);
        add(s, "imperium", "Империевая эссенция", 0x32AAF0, 4, false);
        add(s, "supremium", "Супремиевая эссенция", 0xF03C32, 5, false);
        add(s, INFUSION_STONE, "Камень инфузии", 0xC850FF, 0, true);
        log.info("Загружено тировых предметов: " + defs.size() + " " + defs.keySet());
    }

    private void add(ConfigurationSection root, String id, String name, int color, int tier, boolean stone) {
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
        defs.put(id, new Def(id, displayName, rgb, tier, stone));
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

    /** Находит предмет по id, ключу модели или короткому имени (prudentium, prudentium_essence, tertium, stone, infusion). */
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
        if (k.equals("stone") || k.equals("infusion") || k.equals("infusionstone") || k.equals("infusion_crystal")) {
            k = INFUSION_STONE;
        }
        return defs.get(k);
    }

    // ---------- создание ----------

    public ItemStack create(Def def, int amount) {
        ItemStack stack = new ItemStack(Material.SUGAR, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = stack.getItemMeta();
        meta.itemName(Component.text(def.displayName(), TextColor.color(def.color())));
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(def.modelKey()));
        meta.setCustomModelDataComponent(cmd);
        meta.lore(lore(def));
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (def.stone()) {
            pdc.set(typeKey, PersistentDataType.STRING, "infusion_stone");
            pdc.set(stoneKey, PersistentDataType.BYTE, (byte) 1);
            meta.setEnchantmentGlintOverride(true);
        } else {
            pdc.set(essenceKey, PersistentDataType.STRING, def.modelKey());
            pdc.set(typeKey, PersistentDataType.STRING, "tier_essence");
            pdc.set(tierKey, PersistentDataType.INTEGER, def.tier());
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

    private List<Component> lore(Def def) {
        List<Component> lines = new ArrayList<>();
        if (def.stone()) {
            lines.add(line("Используется для крафта тировых эссенций", NamedTextColor.LIGHT_PURPLE));
            lines.add(line("Многоразовый: не расходуется при крафте", NamedTextColor.GRAY));
            lines.add(line("Крафт: 4 × " + nameOfTier("prudentium") + " крестом + алмаз в центре", NamedTextColor.DARK_GRAY));
            return lines;
        }
        String prev = TIERS.get(def.tier() - 2);
        lines.add(line("Тировая эссенция · тир " + def.tier(), NamedTextColor.GRAY));
        if (def.tier() == 2) {
            lines.add(line("Крафт: 4 × " + nameOfTier(prev) + " крестом (камень инфузии в центре — по желанию)", NamedTextColor.DARK_GRAY));
        } else {
            lines.add(line("Крафт: 4 × " + nameOfTier(prev) + " крестом + Камень инфузии в центре", NamedTextColor.DARK_GRAY));
        }
        lines.add(line("ПКМ по пашне — превратить её в пашню этого тира", NamedTextColor.YELLOW));
        return lines;
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    // ---------- распознавание ----------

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
        return def != null && !def.stone() ? tier : null;
    }

    /** Тир предмета-эссенции среди inferium…supremium (по PDC), иначе null. */
    public String tierOf(ItemStack stack) {
        String t = tierEssenceId(stack);
        if (t != null) {
            return t;
        }
        return INFERIUM_ESSENCE.equals(essenceItem.essenceId(stack)) ? INFERIUM : null;
    }

    public boolean isStone(ItemStack stack) {
        if (!isSugar(stack)) {
            return false;
        }
        PersistentDataContainer p = pdc(stack);
        Byte b = p.get(stoneKey, PersistentDataType.BYTE);
        return b != null && b == 1 && "infusion_stone".equals(p.get(typeKey, PersistentDataType.STRING));
    }

    /** Любой предмет MysticalFarms-эссенции/камня (для защиты от ванильных рецептов). */
    public boolean isMfEssence(ItemStack stack) {
        return isStone(stack) || tierEssenceId(stack) != null || essenceItem.essenceId(stack) != null;
    }
}
