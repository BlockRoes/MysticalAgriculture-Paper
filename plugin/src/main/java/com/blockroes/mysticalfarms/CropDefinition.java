package com.blockroes.mysticalfarms;

/**
 * Описание одной культуры из config.yml.
 *
 * @param id               ключ эссенции, например {@code copper_essence}
 * @param displayName      русское название эссенции
 * @param seedKey          ключ семени, например {@code copper_seeds}
 * @param seedName         русское название семени
 * @param growthStages     число стадий роста (0..growthStages-1)
 * @param growthChance     шанс роста за один тик задачи роста (0..1)
 * @param dropAmount       сколько эссенций выпадает при сборе
 * @param cropType         {@code resource} или {@code mob} — какой куст рисовать на незрелых стадиях
 * @param flowerType       {@code ingot}, {@code rock}, {@code dust} или {@code face} — цветок зрелой стадии
 * @param colorRgb         цвет цветка зрелой стадии (0xRRGGBB)
 * @param minFarmlandTier  минимальный тир пашни (farmlands.&lt;id&gt;.tier), 0 — любая пашня
 * @param requiredFarmland ключ конкретной пашни из раздела farmlands; пустая строка — любая
 */
public record CropDefinition(String id, String displayName, String seedKey, String seedName,
                             int growthStages, double growthChance, int dropAmount,
                             String cropType, String flowerType, int colorRgb,
                             int minFarmlandTier, String requiredFarmland) {

    public static final String TYPE_RESOURCE = "resource";
    public static final String TYPE_MOB = "mob";

    /** Последняя (созревшая) стадия. */
    public int maxStage() {
        return growthStages - 1;
    }

    public boolean isMob() {
        return TYPE_MOB.equals(cropType);
    }
}
