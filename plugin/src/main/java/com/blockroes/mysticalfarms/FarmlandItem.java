package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Предмет кастомной пашни: {@code models.display_material} со строковым custom_model_data = model_key
 * и PDC-тегом {@code farmland_id}.
 */
public final class FarmlandItem {

    private final NamespacedKey idKey;
    private final CropRegistry crops;

    public FarmlandItem(Plugin plugin, CropRegistry crops) {
        this.idKey = new NamespacedKey(plugin, "farmland_id");
        this.crops = crops;
    }

    public ItemStack create(FarmlandDefinition def, int amount) {
        ItemStack stack = FarmlandBlock.visualItem(def, crops.models());
        stack.setAmount(Math.max(1, Math.min(64, amount)));
        ItemMeta meta = stack.getItemMeta();
        meta.itemName(Component.text(def.displayName()));
        meta.lore(lore(def));
        meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, def.id());
        stack.setItemMeta(meta);
        return stack;
    }

    private static List<Component> lore(FarmlandDefinition def) {
        List<Component> lines = new ArrayList<>();
        lines.add(line("Тир: " + def.tier(), NamedTextColor.GRAY));
        lines.add(line("Скорость роста: ×" + FarmlandDefinition.num(def.growthSpeedMultiplier()), NamedTextColor.GREEN));
        lines.add(line("Урожай: ×" + FarmlandDefinition.num(def.yieldMultiplier()), NamedTextColor.GREEN));
        lines.add(line("Шанс доп. семени: " + FarmlandDefinition.percent(def.secondarySeedChance()), NamedTextColor.GREEN));
        if (!def.allowPlanting()) {
            lines.add(line("Посадка запрещена", NamedTextColor.RED));
        }
        lines.add(line("ПКМ по блоку — поставить пашню", NamedTextColor.DARK_GRAY));
        return lines;
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    /** Возвращает id пашни, если предмет — пашня MysticalFarms, иначе null. */
    public String farmlandId(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) {
            return null;
        }
        return stack.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
    }
}
