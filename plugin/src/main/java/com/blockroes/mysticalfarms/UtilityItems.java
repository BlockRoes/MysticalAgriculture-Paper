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
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.inventory.meta.components.ToolComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.Tag;

/**
 * Лейки, серпы, косы, ускорители роста, паксели, удочки и ножницы.
 * Базовый ванильный предмет + строковый custom_model_data, как у остального снаряжения плагина.
 */
public final class UtilityItems {

    public static final List<String> TIERS = List.of(
            "inferium", "prudentium", "tercium", "imperium", "supremium", "awakened_supremium");

    public record Def(String id, String displayName, int color, Material base, String kind, String tier,
                      int range, double chance, int durability, boolean unbreakable) { }

    private final NamespacedKey idKey;
    private final NamespacedKey filledKey;
    private final NamespacedKey autoKey;
    private final Map<String, Def> defs = new LinkedHashMap<>();

    public UtilityItems(Plugin plugin) {
        this.idKey = new NamespacedKey(plugin, "utility_id");
        this.filledKey = new NamespacedKey(plugin, "watering_filled");
        this.autoKey = new NamespacedKey(plugin, "watering_auto");
        add("watering_can", "Лейка", 0xC0C0C0, Material.BOWL, "can", "", 1, 0.25, 0, true);
        addCan("inferium", "Инфериевая лейка", 0x82D628, 1, 0.25);
        addCan("prudentium", "Прудентиевая лейка", 0x46BE3C, 2, 0.30);
        addCan("tercium", "Терциевая лейка", 0xE68228, 3, 0.35);
        addCan("imperium", "Империевая лейка", 0x3CB4F0, 4, 0.40);
        addCan("supremium", "Супремиевая лейка", 0xF03C32, 5, 0.45);
        addCan("awakened_supremium", "Пробуждённая супремиевая лейка", 0xFF5522, 6, 0.50);
        add("diamond_sickle", "Алмазный серп", 0x4AEDD9, Material.DIAMOND_HOE, "sickle", "diamond", 3, 0, 1561, false);
        add("diamond_scythe", "Алмазная коса", 0x4AEDD9, Material.DIAMOND_SWORD, "scythe", "diamond", 3, 0, 1561, false);
        for (String tier : TIERS) {
            int range = switch (tier) {
                case "inferium" -> 3;
                case "prudentium" -> 4;
                case "tercium" -> 5;
                case "imperium" -> 6;
                case "supremium" -> 7;
                default -> 8;
            };
            boolean unbreakable = tier.equals("supremium") || tier.equals("awakened_supremium");
            int uses = durability(tier);
            Material hoe = unbreakable ? Material.NETHERITE_HOE : Material.DIAMOND_HOE;
            Material sword = unbreakable ? Material.NETHERITE_SWORD : Material.DIAMOND_SWORD;
            Material axe = unbreakable ? Material.NETHERITE_AXE : Material.DIAMOND_AXE;
            add(tier + "_sickle", adjective(tier) + " серп", color(tier), hoe, "sickle", tier, range, 0, uses, unbreakable);
            add(tier + "_scythe", adjective(tier) + " коса", color(tier), sword, "scythe", tier, range, 0, uses, unbreakable);
            add(tier + "_growth_accelerator", adjective(tier) + " ускоритель роста", color(tier),
                    Material.COAL_BLOCK, "accelerator", tier, acceleratorRange(tier), 0, 0, true);
            int paxelUses = (int) Math.round(uses * 1.5);
            add(tier + "_paxel", adjective(tier) + " паксель", color(tier), axe, "paxel", tier, 0, 0, paxelUses, unbreakable);
            add(tier + "_fishing_rod", adjective(tier) + " удочка", color(tier), Material.FISHING_ROD, "rod", tier, 0, 0, uses, unbreakable);
            add(tier + "_shears", adjective(tier) + " ножницы", color(tier), Material.SHEARS, "shears", tier, 0, 0, uses, unbreakable);
        }
    }

    private void addCan(String tier, String name, int color, int range, double chance) {
        add(tier + "_watering_can", name, color, Material.BOWL, "can", tier, range, chance, 0, true);
    }

    private void add(String id, String name, int color, Material base, String kind, String tier,
                     int range, double chance, int durability, boolean unbreakable) {
        defs.put(id, new Def(id, name, color, base, kind, tier, range, chance, durability, unbreakable));
    }

    public Def get(String id) {
        if (id == null) {
            return null;
        }
        String key = id.toLowerCase(Locale.ROOT).trim();
        if (key.startsWith("tertium_")) {
            key = "tercium_" + key.substring("tertium_".length());
        }
        return defs.get(key);
    }

    public List<String> ids() {
        return Collections.unmodifiableList(new ArrayList<>(defs.keySet()));
    }

    public String idOf(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) {
            return null;
        }
        String id = stack.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
        return id != null && defs.containsKey(id) ? id : null;
    }

    public Def defOf(ItemStack stack) {
        return get(idOf(stack));
    }

    public boolean filled(ItemStack stack) {
        return stack != null && stack.hasItemMeta()
                && stack.getItemMeta().getPersistentDataContainer().getOrDefault(filledKey, PersistentDataType.BYTE, (byte) 0) == 1;
    }

    public boolean auto(ItemStack stack) {
        return stack != null && stack.hasItemMeta()
                && stack.getItemMeta().getPersistentDataContainer().getOrDefault(autoKey, PersistentDataType.BYTE, (byte) 0) == 1;
    }

    public void setFilled(ItemStack stack, boolean filled) {
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(filledKey, PersistentDataType.BYTE, (byte) (filled ? 1 : 0));
        stack.setItemMeta(meta);
        refreshCanLore(stack);
    }

    public void setAuto(ItemStack stack, boolean auto) {
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(autoKey, PersistentDataType.BYTE, (byte) (auto ? 1 : 0));
        stack.setItemMeta(meta);
        refreshCanLore(stack);
    }

    public ItemStack create(String id) {
        Def def = get(id);
        if (def == null) {
            return null;
        }
        ItemStack stack = new ItemStack(def.base(), 1);
        ItemMeta meta = stack.getItemMeta();
        meta.itemName(Component.text(def.displayName(), TextColor.color(def.color())));
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(def.id()));
        meta.setCustomModelDataComponent(cmd);
        if (meta instanceof Damageable damageable && def.durability() > 0) {
            damageable.setMaxDamage(def.durability());
            if (def.unbreakable()) {
                meta.setUnbreakable(true);
            }
        } else if (def.unbreakable() && def.durability() == 0 && !"can".equals(def.kind()) && !"accelerator".equals(def.kind())) {
            meta.setUnbreakable(true);
        }
        if ("paxel".equals(def.kind())) {
            applyPaxelTool(meta, def);
        }
        meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, def.id());
        stack.setItemMeta(meta);
        if ("can".equals(def.kind())) {
            refreshCanLore(stack);
        } else {
            applyLore(stack, def);
        }
        return stack;
    }

    private void applyPaxelTool(ItemMeta meta, Def def) {
        ToolComponent tool = meta.getTool();
        float speed = switch (def.tier()) {
            case "inferium" -> 8f;
            case "prudentium" -> 9f;
            case "tercium" -> 12f;
            case "imperium" -> 14f;
            case "supremium" -> 18f;
            default -> 22f;
        };
        tool.setDefaultMiningSpeed(speed);
        tool.setDamagePerBlock(1);
        tool.addRule(Tag.MINEABLE_PICKAXE, speed, true);
        tool.addRule(Tag.MINEABLE_SHOVEL, speed, true);
        tool.addRule(Tag.MINEABLE_AXE, speed, true);
        meta.setTool(tool);
    }

    private void applyLore(ItemStack stack, Def def) {
        ItemMeta meta = stack.getItemMeta();
        List<Component> lore = new ArrayList<>();
        switch (def.kind()) {
            case "sickle" -> lore.add(line("Область: " + area(def.range()) + "×" + area(def.range()), NamedTextColor.GRAY));
            case "scythe" -> {
                lore.add(line("Сбор области: " + area(def.range()) + "×" + area(def.range()), NamedTextColor.GRAY));
                lore.add(line("ПКМ собирает зрелые культуры и заново сажает их", NamedTextColor.DARK_GRAY));
            }
            case "accelerator" -> lore.add(line("Радиус: " + def.range() + ". Ставится под пашню.", NamedTextColor.GRAY));
            case "paxel" -> lore.add(line("Кирка, лопата и топор в одном предмете", NamedTextColor.GRAY));
            case "rod", "shears" -> lore.add(line(def.unbreakable() ? "Неразрушимый" : "Прочность: " + def.durability(), NamedTextColor.GRAY));
            default -> {
            }
        }
        meta.lore(lore);
        stack.setItemMeta(meta);
    }

    private void refreshCanLore(ItemStack stack) {
        Def def = defOf(stack);
        if (def == null) {
            return;
        }
        ItemMeta meta = stack.getItemMeta();
        List<Component> previous = meta.lore() == null ? List.of() : meta.lore();
        List<Component> lore = new ArrayList<>();
        lore.add(line("Область: " + area(def.range()) + "×" + area(def.range()), NamedTextColor.GRAY));
        lore.add(line("Шанс роста: " + Math.round(def.chance() * 100) + "%", NamedTextColor.GREEN));
        lore.add(line(filled(stack) ? "Наполнена" : "Пустая — ПКМ по источнику воды", NamedTextColor.AQUA));
        if (!def.tier().isEmpty()) {
            lore.add(line(auto(stack) ? "Автополив: вкл" : "Автополив: выкл (Shift+ПКМ в воздух)", NamedTextColor.YELLOW));
        }
        for (Component extra : previous) {
            String plain = PlainTextComponentSerializer.plainText().serialize(extra);
            if (plain.startsWith("Область:") || plain.startsWith("Шанс роста:")
                    || plain.startsWith("Наполнена") || plain.startsWith("Пустая")
                    || plain.startsWith("Автополив:")) {
                continue;
            }
            lore.add(extra);
        }
        meta.lore(lore);
        stack.setItemMeta(meta);
    }

    public static int area(int range) {
        return range * 2 + 1;
    }

    private static int acceleratorRange(String tier) {
        return switch (tier) {
            case "inferium" -> 9;
            case "prudentium" -> 18;
            case "tercium" -> 27;
            case "imperium" -> 36;
            case "supremium" -> 45;
            default -> 54;
        };
    }

    private static int durability(String tier) {
        return switch (tier) {
            case "inferium" -> 2000;
            case "prudentium" -> 2800;
            case "tercium" -> 4000;
            case "imperium" -> 6000;
            default -> 0;
        };
    }

    private static int color(String tier) {
        return switch (tier) {
            case "inferium" -> 0x82D628;
            case "prudentium" -> 0x46BE3C;
            case "tercium" -> 0xE68228;
            case "imperium" -> 0x3CB4F0;
            case "supremium" -> 0xF03C32;
            default -> 0xFF5522;
        };
    }

    private static String adjective(String tier) {
        return switch (tier) {
            case "inferium" -> "Инфериевый";
            case "prudentium" -> "Прудентиевый";
            case "tercium" -> "Терциевый";
            case "imperium" -> "Империевый";
            case "supremium" -> "Супремиевый";
            default -> "Пробуждённый супремиевый";
        };
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }
}
