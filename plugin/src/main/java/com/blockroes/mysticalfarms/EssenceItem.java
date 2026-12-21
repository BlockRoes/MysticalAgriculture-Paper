package com.blockroes.mysticalfarms;

import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Эссенция культуры: {@link Material#SUGAR} с custom_model_data из ресурс-пака lol. */
public final class EssenceItem {

    private final NamespacedKey essenceKey;

    public EssenceItem(Plugin plugin) {
        this.essenceKey = new NamespacedKey(plugin, "essence_id");
    }

    public ItemStack create(CropDefinition def, int amount) {
        ItemStack stack = new ItemStack(Material.SUGAR, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = stack.getItemMeta();
        meta.itemName(Component.text(def.displayName()));

        // Строковый custom_model_data (1.21.4): совпадает с "when" в sugar.json
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(def.id()));
        meta.setCustomModelDataComponent(cmd);

        meta.getPersistentDataContainer().set(essenceKey, PersistentDataType.STRING, def.id());
        stack.setItemMeta(meta);
        return stack;
    }

    /** Возвращает id культуры, если предмет — эссенция MysticalFarms, иначе null. */
    public String essenceId(ItemStack stack) {
        if (stack == null || stack.getType() != Material.SUGAR || !stack.hasItemMeta()) {
            return null;
        }
        return stack.getItemMeta().getPersistentDataContainer().get(essenceKey, PersistentDataType.STRING);
    }
}
