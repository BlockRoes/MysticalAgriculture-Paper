package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Предмет инфериевой руды: PAPER со строковым custom_model_data и PDC {@code ore_id}. */
public final class OreItem {

    private final NamespacedKey idKey;
    private final CropRegistry crops;

    public OreItem(Plugin plugin, CropRegistry crops) {
        this.idKey = new NamespacedKey(plugin, "ore_id");
        this.crops = crops;
    }

    public ItemStack create(OreType type, int amount) {
        ItemStack stack = OreNode.visualItem(type, crops.models());
        stack.setAmount(Math.max(1, Math.min(64, amount)));
        ItemMeta meta = stack.getItemMeta();
        meta.itemName(Component.text(type.displayName()));
        meta.lore(lore(type));
        meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, type.id());
        stack.setItemMeta(meta);
        return stack;
    }

    private static List<Component> lore(OreType type) {
        List<Component> lines = new ArrayList<>();
        lines.add(line("При добыче выпадает этот предмет", NamedTextColor.GREEN));
        lines.add(line("ПКМ по блоку — поставить", NamedTextColor.DARK_GRAY));
        return lines;
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    public String oreId(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) {
            return null;
        }
        return stack.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
    }
}
