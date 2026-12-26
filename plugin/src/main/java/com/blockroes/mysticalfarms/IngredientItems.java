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
import org.bukkit.Color;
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
 * Предметы-ингредиенты рецептов семян из Mystical Agriculture: осколок процветания, основы семян,
 * пыль сулиума, агломератио, сосуды душ и капсула опыта.
 * Как и {@link TierItems}: {@link Material#SUGAR} со строковым custom_model_data (ключ в sugar.json пака lol)
 * и PDC-тегами {@code mysticalfarms:ingredient_id} / {@code mysticalfarms:item_type = ingredient}.
 * Наполненные сосуды душ ({@code soul_jar_<моб>}) делят одну модель {@code soul_jar_filled};
 * души внутри красятся цветом моба через custom_model_data colors[0] (tint в sugar.json).
 */
public final class IngredientItems {

    public static final String TYPE = "ingredient";
    public static final String SOUL_JAR_PREFIX = "soul_jar_";
    public static final String FILLED_JAR_MODEL = "soul_jar_filled";

    /**
     * Ингредиент: id (= значение PDC ingredient_id), русское имя, цвет имени, строковый custom_model_data,
     * моб (только у наполненных сосудов душ, иначе null), цвет душ (tint) и строки описания.
     */
    public record Def(String id, String displayName, int color, String modelKey, String mob, int tint,
                      List<String> lore) {
        public boolean isSoulJar() {
            return mob != null;
        }
    }

    private final Logger log;
    private final NamespacedKey ingredientKey;
    private final NamespacedKey typeKey;
    private final NamespacedKey mobKey;
    private final Map<String, Def> defs = new LinkedHashMap<>();

    public IngredientItems(Plugin plugin) {
        this.log = plugin.getLogger();
        this.ingredientKey = new NamespacedKey(plugin, "ingredient_id");
        this.typeKey = new NamespacedKey(plugin, "item_type");
        this.mobKey = new NamespacedKey(plugin, "soul_mob");
    }

    /** Читает разделы ingredient_items и soul_jars из config.yml. */
    public void load(FileConfiguration config) {
        defs.clear();
        ConfigurationSection items = config.getConfigurationSection("ingredient_items");
        if (items != null) {
            for (String raw : items.getKeys(false)) {
                ConfigurationSection c = items.getConfigurationSection(raw);
                if (c == null) {
                    continue;
                }
                String id = raw.toLowerCase(Locale.ROOT);
                defs.put(id, new Def(id, c.getString("display_name", id), color(c.getString("color"), 0xFFFFFF, id),
                        c.getString("model_key", id), null, 0xFFFFFF, c.getStringList("lore")));
            }
        } else {
            log.warning("В config.yml нет раздела ingredient_items — ингредиенты семян не загружены.");
        }
        ConfigurationSection jars = config.getConfigurationSection("soul_jars");
        if (jars != null) {
            for (String raw : jars.getKeys(false)) {
                ConfigurationSection c = jars.getConfigurationSection(raw);
                if (c == null) {
                    continue;
                }
                String mob = raw.toLowerCase(Locale.ROOT);
                String id = SOUL_JAR_PREFIX + mob;
                int tint = color(c.getString("color"), 0xFFFFFF, id);
                String mobName = c.getString("mob_name", mob);
                List<String> lore = new ArrayList<>();
                lore.add("Наполнен душами: " + mobName);
                lore.addAll(c.getStringList("lore"));
                defs.put(id, new Def(id, c.getString("display_name", "Сосуд душ: " + mobName), 0xB18CFF,
                        c.getString("model_key", FILLED_JAR_MODEL), mob, tint, List.copyOf(lore)));
            }
        }
        ensureBuiltin("mystical_fertilizer", "Мистическое удобрение", 0x82D628);
        ensureBuiltin("air_essence", "Эссенция воздуха", 0xE8E8E8);
        ensureBuiltin("earth_essence", "Эссенция земли", 0x8B5A2B);
        ensureBuiltin("awakened_supremium_essence", "Пробуждённая супремиевая эссенция", 0xFF5522);
        ensureBuiltin("awakened_supremium_ingot", "Пробуждённый супремиевый слиток", 0xFF5522);
        ensureBuiltin("awakened_supremium_gemstone", "Пробуждённый супремиевый самоцвет", 0xFF5522);
        long jarsCount = defs.values().stream().filter(Def::isSoulJar).count();
        log.info("Загружено ингредиентов семян: " + defs.size() + " (из них наполненных сосудов душ: " + jarsCount + ")");
    }

    private void ensureBuiltin(String id, String name, int color) {
        if (!defs.containsKey(id)) {
            defs.put(id, new Def(id, name, color, id, null, 0xFFFFFF, List.of()));
        }
    }

    private int color(String raw, int def, String id) {
        if (raw == null || raw.isBlank()) {
            return def;
        }
        String s = raw.trim();
        if (s.startsWith("#")) {
            s = s.substring(1);
        }
        try {
            if (s.length() != 6) {
                throw new NumberFormatException(s);
            }
            return Integer.parseInt(s, 16) & 0xFFFFFF;
        } catch (NumberFormatException ex) {
            log.warning("Ингредиент " + id + ": неверный color «" + raw + "» — используется по умолчанию.");
            return def;
        }
    }

    public Set<String> ids() {
        return Collections.unmodifiableSet(defs.keySet());
    }

    public List<Def> all() {
        return List.copyOf(defs.values());
    }

    public Def get(String id) {
        return id == null ? null : defs.get(id.toLowerCase(Locale.ROOT));
    }

    /** Находит ингредиент по id или по имени моба для сосуда душ ("zombie" → soul_jar_zombie). */
    public Def resolve(String input) {
        if (input == null) {
            return null;
        }
        String k = input.toLowerCase(Locale.ROOT).trim();
        Def d = defs.get(k);
        return d != null ? d : defs.get(SOUL_JAR_PREFIX + k);
    }

    // ---------- создание ----------

    public ItemStack create(Def def, int amount) {
        ItemStack stack = new ItemStack(Material.SUGAR, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = stack.getItemMeta();
        meta.itemName(Component.text(def.displayName(), TextColor.color(def.color())));
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(def.modelKey()));
        if (def.isSoulJar()) {
            cmd.setColors(List.of(Color.fromRGB(def.tint())));
        }
        meta.setCustomModelDataComponent(cmd);
        List<Component> lore = new ArrayList<>();
        lore.add(line("Ингредиент рецептов семян", NamedTextColor.GRAY));
        for (String s : def.lore()) {
            lore.add(line(s, NamedTextColor.DARK_GRAY));
        }
        meta.lore(lore);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(ingredientKey, PersistentDataType.STRING, def.id());
        pdc.set(typeKey, PersistentDataType.STRING, TYPE);
        if (def.isSoulJar()) {
            pdc.set(mobKey, PersistentDataType.STRING, def.mob());
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    // ---------- распознавание ----------

    /** id ингредиента по PDC (строго: SUGAR + item_type = ingredient + известный id), иначе null. */
    public String ingredientId(ItemStack stack) {
        if (stack == null || stack.getType() != Material.SUGAR || !stack.hasItemMeta()) {
            return null;
        }
        PersistentDataContainer p = stack.getItemMeta().getPersistentDataContainer();
        String id = p.get(ingredientKey, PersistentDataType.STRING);
        if (id == null || !TYPE.equals(p.get(typeKey, PersistentDataType.STRING)) || !defs.containsKey(id)) {
            return null;
        }
        return id;
    }
}
