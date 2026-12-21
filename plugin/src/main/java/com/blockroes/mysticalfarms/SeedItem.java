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

/** Семя культуры: {@link Material#WHEAT_SEEDS} с custom_model_data из ресурс-пака lol. */
public final class SeedItem {

    private final NamespacedKey cropKey;

    public SeedItem(Plugin plugin) {
        this.cropKey = new NamespacedKey(plugin, "seed_crop");
    }

    public ItemStack create(CropDefinition def, int amount) {
        ItemStack stack = new ItemStack(Material.WHEAT_SEEDS, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = stack.getItemMeta();
        meta.itemName(Component.text(def.seedName()));

        // Строковый custom_model_data (1.21.4): совпадает с "when" в wheat_seeds.json
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(def.seedKey()));
        meta.setCustomModelDataComponent(cmd);

        meta.getPersistentDataContainer().set(cropKey, PersistentDataType.STRING, def.id());
        stack.setItemMeta(meta);
        return stack;
    }

    /** Возвращает id культуры, если предмет — семя MysticalFarms, иначе null. */
    public String cropId(ItemStack stack) {
        if (stack == null || stack.getType() != Material.WHEAT_SEEDS || !stack.hasItemMeta()) {
            return null;
        }
        return stack.getItemMeta().getPersistentDataContainer().get(cropKey, PersistentDataType.STRING);
    }
}
