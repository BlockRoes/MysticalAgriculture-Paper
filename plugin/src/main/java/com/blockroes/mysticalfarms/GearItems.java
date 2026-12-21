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
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Тировые инструменты (25 шт.), дальнобойное оружие (6 луков + 6 арбалетов) и броня (20 шт.)
 * из оригинального Mystical Agriculture 1.21 ({@code ModItemTier.java}, {@code ModArmorMaterials.java},
 * {@code EssenceBowItem.java}, {@code EssenceCrossbowItem.java}).
 * Для брони задаётся {@link EquippableComponent} с моделью {@code mysticalfarms:<tier>},
 * чтобы надетые доспехи отображались текстурами из ресурс-пака Paper 1.21.4.
 */
public final class GearItems {

    public static final String TYPE = "gear";
    public static final String AWAKENED_SUPREMIUM = "awakened_supremium";

    public enum Kind { TOOL, ARMOR }

    public enum Piece {
        SWORD("sword", Kind.TOOL, EquipmentSlotGroup.MAINHAND, null, Material.DIAMOND_SWORD, Material.NETHERITE_SWORD, "меч", "m", false),
        PICKAXE("pickaxe", Kind.TOOL, EquipmentSlotGroup.MAINHAND, null, Material.DIAMOND_PICKAXE, Material.NETHERITE_PICKAXE, "кирка", "f", false),
        AXE("axe", Kind.TOOL, EquipmentSlotGroup.MAINHAND, null, Material.DIAMOND_AXE, Material.NETHERITE_AXE, "топор", "m", false),
        SHOVEL("shovel", Kind.TOOL, EquipmentSlotGroup.MAINHAND, null, Material.DIAMOND_SHOVEL, Material.NETHERITE_SHOVEL, "лопата", "f", false),
        HOE("hoe", Kind.TOOL, EquipmentSlotGroup.MAINHAND, null, Material.DIAMOND_HOE, Material.NETHERITE_HOE, "мотыга", "f", false),
        BOW("bow", Kind.TOOL, EquipmentSlotGroup.MAINHAND, null, Material.BOW, Material.BOW, "лук", "m", true),
        CROSSBOW("crossbow", Kind.TOOL, EquipmentSlotGroup.MAINHAND, null, Material.CROSSBOW, Material.CROSSBOW, "арбалет", "m", true),
        HELMET("helmet", Kind.ARMOR, EquipmentSlotGroup.HEAD, EquipmentSlot.HEAD, Material.DIAMOND_HELMET, Material.NETHERITE_HELMET, "шлем", "m", false),
        CHESTPLATE("chestplate", Kind.ARMOR, EquipmentSlotGroup.CHEST, EquipmentSlot.CHEST, Material.DIAMOND_CHESTPLATE, Material.NETHERITE_CHESTPLATE, "нагрудник", "m", false),
        LEGGINGS("leggings", Kind.ARMOR, EquipmentSlotGroup.LEGS, EquipmentSlot.LEGS, Material.DIAMOND_LEGGINGS, Material.NETHERITE_LEGGINGS, "поножи", "p", false),
        BOOTS("boots", Kind.ARMOR, EquipmentSlotGroup.FEET, EquipmentSlot.FEET, Material.DIAMOND_BOOTS, Material.NETHERITE_BOOTS, "ботинки", "p", false);

        public final String key;
        public final Kind kind;
        public final EquipmentSlotGroup slotGroup;
        public final EquipmentSlot equipSlot;
        public final Material diamondBase;
        public final Material netheriteBase;
        public final String ruNoun;
        public final String gender;
        public final boolean ranged;

        Piece(String key, Kind kind, EquipmentSlotGroup slotGroup, EquipmentSlot equipSlot,
              Material diamondBase, Material netheriteBase, String ruNoun, String gender, boolean ranged) {
            this.key = key;
            this.kind = kind;
            this.slotGroup = slotGroup;
            this.equipSlot = equipSlot;
            this.diamondBase = diamondBase;
            this.netheriteBase = netheriteBase;
            this.ruNoun = ruNoun;
            this.gender = gender;
            this.ranged = ranged;
        }
    }

    public record TierStats(
            String tier,
            String adjM,
            String adjF,
            String adjP,
            int color,
            int toolDurability,
            double attackBonus,
            int armorDurabilityFactor,
            int helmDef,
            int chestDef,
            int legsDef,
            int bootsDef,
            double toughness,
            double knockbackRes,
            boolean unbreakable,
            float drawSpeedMulti,
            float rangedBonusDamage) {
        public String adjective(String gender) {
            return switch (gender) {
                case "f" -> adjF;
                case "p" -> adjP;
                default -> adjM;
            };
        }

        public int armorDefense(Piece p) {
            return switch (p) {
                case HELMET -> helmDef;
                case CHESTPLATE -> chestDef;
                case LEGGINGS -> legsDef;
                case BOOTS -> bootsDef;
                default -> 0;
            };
        }

        public int armorDurability(Piece p) {
            int base = switch (p) {
                case HELMET -> 11;
                case CHESTPLATE -> 16;
                case LEGGINGS -> 15;
                case BOOTS -> 13;
                default -> 0;
            };
            return armorDurabilityFactor * base;
        }
    }

    public record Def(String id, TierStats tier, Piece piece, Material baseMaterial, String displayName) { }

    private final Plugin plugin;
    private final NamespacedKey typeKey;
    private final NamespacedKey gearIdKey;
    private final NamespacedKey gearTierKey;
    private final NamespacedKey gearKindKey;
    private final Map<String, Def> defs = new LinkedHashMap<>();
    private final List<String> toolIds = new ArrayList<>();
    private final List<String> armorIds = new ArrayList<>();
    private final List<TierStats> tiers;

    public GearItems(Plugin plugin) {
        this.plugin = plugin;
        this.typeKey = new NamespacedKey(plugin, "item_type");
        this.gearIdKey = new NamespacedKey(plugin, "gear_id");
        this.gearTierKey = new NamespacedKey(plugin, "gear_tier");
        this.gearKindKey = new NamespacedKey(plugin, "gear_kind");
        this.tiers = List.of(
                new TierStats("inferium", "Инфериевый", "Инфериевая", "Инфериевые", 0x82D628,
                        2000, 4.0, 40, 3, 8, 6, 4, 2.0, 0.0, false, 1.10f, 1.0f),
                new TierStats("prudentium", "Прудентиевый", "Прудентиевая", "Прудентиевые", 0x46BE3C,
                        2800, 6.0, 60, 4, 8, 7, 4, 2.25, 0.0, false, 1.20f, 1.5f),
                new TierStats("tercium", "Терциевый", "Терциевая", "Терциевые", 0xE68228,
                        4000, 9.0, 80, 4, 9, 8, 5, 2.5, 0.0, false, 1.35f, 2.0f),
                new TierStats("imperium", "Империевый", "Империевая", "Империевые", 0x3CB4F0,
                        6000, 13.0, 140, 5, 9, 8, 5, 2.75, 0.0, false, 1.55f, 2.5f),
                new TierStats("supremium", "Супремиевый", "Супремиевая", "Супремиевые", 0xF03C32,
                        0, 20.0, 280, 5, 10, 8, 6, 3.0, 0.1, true, 1.80f, 3.0f)
        );
        TierStats awakened = new TierStats(
                AWAKENED_SUPREMIUM, "Пробуждённый Супремиевый", "Пробуждённая Супремиевая", "Пробуждённые Супремиевые",
                0xFF5522, 0, 25.0, 320, 6, 11, 9, 7, 3.5, 0.15, true, 2.10f, 4.0f);

        for (TierStats t : tiers) {
            for (Piece p : Piece.values()) {
                registerPiece(t, p);
            }
        }
        // Пробуждённый Супремиевый лук и арбалет (6-я ступень дальнобойного оружия)
        registerPiece(awakened, Piece.BOW);
        registerPiece(awakened, Piece.CROSSBOW);
    }

    private void registerPiece(TierStats t, Piece p) {
        String id = t.tier() + "_" + p.key;
        Material base = ("supremium".equals(t.tier()) || AWAKENED_SUPREMIUM.equals(t.tier()))
                ? p.netheriteBase : p.diamondBase;
        String name = t.adjective(p.gender) + " " + p.ruNoun;
        Def def = new Def(id, t, p, base, name);
        defs.put(id, def);
        if (p.kind == Kind.TOOL) {
            toolIds.add(id);
        } else {
            armorIds.add(id);
        }
    }

    public Def get(String id) {
        if (id == null) {
            return null;
        }
        String k = id.toLowerCase(Locale.ROOT).trim();
        if (k.startsWith("tertium_")) {
            k = "tercium_" + k.substring("tertium_".length());
        }
        return defs.get(k);
    }

    public List<String> toolIds() {
        return Collections.unmodifiableList(toolIds);
    }

    public List<String> armorIds() {
        return Collections.unmodifiableList(armorIds);
    }

    public List<String> allIds() {
        return List.copyOf(defs.keySet());
    }

    public List<TierStats> tiers() {
        return tiers;
    }

    public ItemStack create(String id) {
        Def def = get(id);
        if (def == null) {
            return null;
        }
        ItemStack stack = new ItemStack(def.baseMaterial(), 1);
        ItemMeta meta = stack.getItemMeta();
        TierStats t = def.tier();
        Piece p = def.piece();

        meta.itemName(Component.text(def.displayName(), TextColor.color(t.color())));
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(def.id()));
        meta.setCustomModelDataComponent(cmd);

        List<Component> lore = new ArrayList<>();
        if (p.ranged) {
            applyRangedMeta(meta, def, lore);
        } else if (p.kind == Kind.TOOL) {
            applyToolMeta(meta, def, lore);
        } else {
            applyArmorMeta(meta, def, lore);
        }
        meta.lore(lore);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(typeKey, PersistentDataType.STRING, TYPE);
        pdc.set(gearIdKey, PersistentDataType.STRING, def.id());
        pdc.set(gearTierKey, PersistentDataType.STRING, t.tier());
        pdc.set(gearKindKey, PersistentDataType.STRING, p.kind.name().toLowerCase(Locale.ROOT));

        stack.setItemMeta(meta);
        return stack;
    }

    private void applyRangedMeta(ItemMeta meta, Def def, List<Component> lore) {
        TierStats t = def.tier();
        Piece p = def.piece();

        if (t.unbreakable()) {
            meta.setUnbreakable(true);
        } else if (meta instanceof Damageable dmg) {
            dmg.setMaxDamage(t.toolDurability());
        }

        lore.add(line("Дальнобойное оружие Mystical Agriculture", NamedTextColor.GRAY));
        lore.add(line("Бонус урона стрелы: +" + String.format(Locale.US, "%.1f", t.rangedBonusDamage()), NamedTextColor.GREEN));
        lore.add(line("Ускорение выстрела: ×" + String.format(Locale.US, "%.2f", t.drawSpeedMulti()), NamedTextColor.AQUA));
        if (t.unbreakable()) {
            lore.add(line("Прочность: неразрушимый", NamedTextColor.GOLD));
        } else {
            lore.add(line("Прочность: " + t.toolDurability(), NamedTextColor.DARK_GRAY));
        }
        if (AWAKENED_SUPREMIUM.equals(t.tier())) {
            String prevName = p == Piece.BOW ? "Супремиевый лук" : "Супремиевый арбалет";
            lore.add(line("Крафт: 2 × Инсаниумовая эссенция + 2 × Супремиевый слиток + " + prevName, NamedTextColor.DARK_GRAY));
        }
    }

    private void applyToolMeta(ItemMeta meta, Def def, List<Component> lore) {
        TierStats t = def.tier();
        Piece p = def.piece();

        if (t.unbreakable()) {
            meta.setUnbreakable(true);
        } else if (meta instanceof Damageable dmg) {
            dmg.setMaxDamage(t.toolDurability());
        }

        double damageAdd = switch (p) {
            case SWORD -> t.attackBonus() + 3.0;
            case PICKAXE -> t.attackBonus() + 1.0;
            case AXE -> t.attackBonus() + 5.0;
            case SHOVEL -> t.attackBonus() + 1.5;
            case HOE -> 0.0;
            default -> 0.0;
        };
        double speedAdd = switch (p) {
            case SWORD -> -2.4;
            case PICKAXE -> -2.8;
            case AXE -> -3.0;
            case SHOVEL -> -3.0;
            case HOE -> 0.0;
            default -> -2.4;
        };

        meta.removeAttributeModifier(Attribute.ATTACK_DAMAGE);
        meta.removeAttributeModifier(Attribute.ATTACK_SPEED);
        meta.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(
                new NamespacedKey(plugin, "dmg_" + def.id()),
                damageAdd, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        meta.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
                new NamespacedKey(plugin, "spd_" + def.id()),
                speedAdd, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));

        lore.add(line("Инструмент Mystical Agriculture", NamedTextColor.GRAY));
        if (t.unbreakable()) {
            lore.add(line("Прочность: неразрушимый", NamedTextColor.GOLD));
        } else {
            lore.add(line("Прочность: " + t.toolDurability(), NamedTextColor.DARK_GRAY));
        }
    }

    private void applyArmorMeta(ItemMeta meta, Def def, List<Component> lore) {
        TierStats t = def.tier();
        Piece p = def.piece();

        if (t.unbreakable()) {
            meta.setUnbreakable(true);
        } else if (meta instanceof Damageable dmg) {
            dmg.setMaxDamage(t.armorDurability(p));
        }

        int armorVal = t.armorDefense(p);
        meta.removeAttributeModifier(Attribute.ARMOR);
        meta.removeAttributeModifier(Attribute.ARMOR_TOUGHNESS);
        meta.removeAttributeModifier(Attribute.KNOCKBACK_RESISTANCE);

        meta.addAttributeModifier(Attribute.ARMOR, new AttributeModifier(
                new NamespacedKey(plugin, "arm_" + def.id()),
                armorVal, AttributeModifier.Operation.ADD_NUMBER, p.slotGroup));
        meta.addAttributeModifier(Attribute.ARMOR_TOUGHNESS, new AttributeModifier(
                new NamespacedKey(plugin, "tgh_" + def.id()),
                t.toughness(), AttributeModifier.Operation.ADD_NUMBER, p.slotGroup));
        if (t.knockbackRes() > 0.0) {
            meta.addAttributeModifier(Attribute.KNOCKBACK_RESISTANCE, new AttributeModifier(
                    new NamespacedKey(plugin, "kbr_" + def.id()),
                    t.knockbackRes(), AttributeModifier.Operation.ADD_NUMBER, p.slotGroup));
        }

        // Paper 1.21.4 EquippableComponent -> assets/mysticalfarms/equipment/<tier>.json
        EquippableComponent eq = meta.getEquippable();
        eq.setSlot(p.equipSlot);
        eq.setModel(new NamespacedKey("mysticalfarms", t.tier()));
        meta.setEquippable(eq);

        lore.add(line("Броня Mystical Agriculture", NamedTextColor.GRAY));
        if (t.unbreakable()) {
            lore.add(line("Прочность: неразрушимая", NamedTextColor.GOLD));
            lore.add(line("Полный комплект: полёт, огнестойкость, без урона от падения", NamedTextColor.YELLOW));
        } else {
            lore.add(line("Прочность: " + t.armorDurability(p), NamedTextColor.DARK_GRAY));
        }
    }

    /** Возвращает gear_id ("inferium_sword".."awakened_supremium_crossbow"), если это предмет снаряжения, иначе null. */
    public String gearId(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) {
            return null;
        }
        PersistentDataContainer pdc = stack.getItemMeta().getPersistentDataContainer();
        if (!TYPE.equals(pdc.get(typeKey, PersistentDataType.STRING))) {
            return null;
        }
        String id = pdc.get(gearIdKey, PersistentDataType.STRING);
        return id != null && defs.containsKey(id) ? id : null;
    }

    /** Возвращает тир снаряжения ("inferium".."awakened_supremium"), если это наш предмет, иначе null. */
    public String gearTier(ItemStack stack) {
        String id = gearId(stack);
        if (id == null) {
            return null;
        }
        Def d = defs.get(id);
        return d == null ? null : d.tier().tier();
    }

    /** Обычный ванильный предмет-основа (без нашего PDC gear_id; чары разрешены). */
    public boolean isPlainVanillaBase(ItemStack stack, Material expected) {
        return stack != null && stack.getType() == expected && gearId(stack) == null;
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }
}
