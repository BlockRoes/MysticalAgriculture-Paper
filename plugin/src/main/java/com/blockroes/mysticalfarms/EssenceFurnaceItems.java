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
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Тировые печи Mystical Agriculture (5 тиров: Инфериевая → Супремиевая).
 * Хранят {@code mysticalfarms:furnace_tier} в PDC предмета и блока ({@link org.bukkit.block.Furnace}).
 * Значения множителей времени плавки и горения взяты напрямую из {@code FurnaceTier.java} (BlakeBr0/MysticalAgriculture).
 */
public final class EssenceFurnaceItems {

    public static final String TYPE = "furnace";

    /**
     * Описание тира печи.
     *
     * @param tier               ключ тира ("inferium", "prudentium", "tercium", "imperium", "supremium")
     * @param displayName        русское название
     * @param color              RGB-цвет названия
     * @param cookTimeMultiplier множитель длительности плавки (меньше = быстрее)
     * @param burnTimeMultiplier множитель длительности горения топлива
     * @param speedLabel         человекочитаемая скорость для лора
     * @param fuelLabel          человекочитаемая экономичность топлива для лора
     */
    public record Def(
            String tier,
            String displayName,
            int color,
            double cookTimeMultiplier,
            double burnTimeMultiplier,
            String speedLabel,
            String fuelLabel) {
        public String id() {
            return tier + "_furnace";
        }
    }

    private final NamespacedKey typeKey;
    private final NamespacedKey furnaceTierKey;
    private final Map<String, Def> defs = new LinkedHashMap<>();

    public EssenceFurnaceItems(Plugin plugin) {
        this.typeKey = new NamespacedKey(plugin, "item_type");
        this.furnaceTierKey = new NamespacedKey(plugin, "furnace_tier");
        registerDefaults();
    }

    private void registerDefaults() {
        add(new Def("inferium", "Инфериевая печь", 0x82D628, 0.84, 0.84, "×1.19 (168 тиков)", "×1.00 (8 предметов/уголь)"));
        add(new Def("prudentium", "Прудентиевая печь", 0x46BE3C, 0.625, 0.84, "×1.60 (125 тиков)", "×1.34 (~10.7 предметов/уголь)"));
        add(new Def("tercium", "Терциевая печь", 0xE68228, 0.40, 0.68, "×2.50 (80 тиков)", "×1.70 (~13.6 предметов/уголь)"));
        add(new Def("imperium", "Империевая печь", 0x3CB4F0, 0.145, 0.50, "×6.90 (29 тиков)", "×3.45 (~27.6 предметов/уголь)"));
        add(new Def("supremium", "Супремиевая печь", 0xF03C32, 0.025, 0.20, "×40.0 (5 тиков)", "×8.00 (64 предмета/уголь)"));
    }

    private void add(Def def) {
        defs.put(def.tier(), def);
    }

    public NamespacedKey furnaceTierKey() {
        return furnaceTierKey;
    }

    public Def get(String tierOrId) {
        if (tierOrId == null) {
            return null;
        }
        String norm = tierOrId.toLowerCase(Locale.ROOT);
        if (norm.endsWith("_furnace")) {
            norm = norm.substring(0, norm.length() - "_furnace".length());
        }
        return defs.get(norm);
    }

    public List<String> tiers() {
        return List.copyOf(defs.keySet());
    }

    public List<String> ids() {
        List<String> out = new ArrayList<>(defs.size());
        for (Def d : defs.values()) {
            out.add(d.id());
        }
        return Collections.unmodifiableList(out);
    }

    public ItemStack create(String tierOrId, int amount) {
        Def def = get(tierOrId);
        if (def == null) {
            return null;
        }
        ItemStack stack = new ItemStack(Material.FURNACE, Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        meta.itemName(Component.text(def.displayName(), TextColor.color(def.color())));
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(def.id()));
        meta.setCustomModelDataComponent(cmd);

        List<Component> lore = new ArrayList<>();
        lore.add(line("Ускоренная печь Mystical Agriculture", NamedTextColor.GRAY));
        lore.add(line("Скорость плавки: " + def.speedLabel(), NamedTextColor.AQUA));
        lore.add(line("Эффективность топлива: " + def.fuelLabel(), NamedTextColor.GOLD));
        meta.lore(lore);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(typeKey, PersistentDataType.STRING, TYPE);
        pdc.set(furnaceTierKey, PersistentDataType.STRING, def.tier());
        stack.setItemMeta(meta);
        return stack;
    }

    /** Возвращает ключ тира печи ("inferium".."supremium"), если это кастомная печь, иначе null. */
    public String tierId(ItemStack stack) {
        if (stack == null || stack.getType() != Material.FURNACE || !stack.hasItemMeta()) {
            return null;
        }
        PersistentDataContainer pdc = stack.getItemMeta().getPersistentDataContainer();
        if (!TYPE.equals(pdc.get(typeKey, PersistentDataType.STRING))) {
            return null;
        }
        String tier = pdc.get(furnaceTierKey, PersistentDataType.STRING);
        return tier != null && defs.containsKey(tier) ? tier : null;
    }

    /** Обычная ванильная печь (не тировая). */
    public boolean isVanillaFurnace(ItemStack stack) {
        return stack != null && stack.getType() == Material.FURNACE && tierId(stack) == null;
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }
}
