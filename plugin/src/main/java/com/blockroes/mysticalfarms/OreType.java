package com.blockroes.mysticalfarms;

import org.bukkit.Axis;
import org.bukkit.Material;

/**
 * Кастомные руды и связанные блоки. Ключевой ванильный блок задаётся явно,
 * а тип хранится в ores.yml, поэтому одинаковый материал не смешивает разные руды.
 */
public enum OreType {
    INFERIUM("inferium_ore", "Инфериевая руда", "inferium_ore", Material.DEEPSLATE, Axis.Y),
    DEEPSLATE_INFERIUM("deepslate_inferium_ore", "Глубинная инфериевая руда", "deepslate_inferium_ore", Material.DEEPSLATE, Axis.Y),
    NETHER_INFERIUM("nether_inferium_ore", "Незерская инфериевая руда", "nether_inferium_ore", Material.DEEPSLATE, Axis.X),
    PROSPERITY("prosperity_ore", "Руда процветания", "prosperity_ore", Material.DEEPSLATE, Axis.Z),
    NETHER_PROSPERITY("nether_prosperity_ore", "Незерская руда процветания", "nether_prosperity_ore", Material.NETHERRACK, null),
    END_PROSPERITY("end_prosperity_ore", "Эндер-руда процветания", "end_prosperity_ore", Material.END_STONE, null),
    END_INFERIUM("end_inferium_ore", "Эндер-инфериевая руда", "end_inferium_ore", Material.END_STONE, null),
    SOULSTONE("soulstone", "Камень душ", "soulstone", Material.LODESTONE, null),
    SOULIUM("soulium_ore", "Сулиумовая руда", "soulium_ore", Material.WAXED_COPPER_BLOCK, null);

    private final String id;
    private final String displayName;
    private final String modelKey;
    private final Material keyBlock;
    private final Axis axis;

    OreType(String id, String displayName, String modelKey, Material keyBlock, Axis axis) {
        this.id = id;
        this.displayName = displayName;
        this.modelKey = modelKey;
        this.keyBlock = keyBlock;
        this.axis = axis;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String modelKey() {
        return modelKey;
    }

    public Material keyBlock() {
        return keyBlock;
    }

    public Axis axis() {
        return axis;
    }

    public static OreType byId(String id) {
        if (id == null) {
            return null;
        }
        for (OreType type : values()) {
            if (type.id.equalsIgnoreCase(id) || type.name().equalsIgnoreCase(id)) {
                return type;
            }
        }
        return null;
    }
}
