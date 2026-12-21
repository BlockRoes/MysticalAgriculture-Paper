package com.blockroes.mysticalfarms;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/**
 * Описание одного типа пашни из раздела {@code farmlands} в config.yml (черновик модификаторов).
 *
 * @param id                   ключ пашни, например {@code prudentium}
 * @param displayName          русское название предмета пашни
 * @param tier                 тир пашни (1 — обычная ванильная и inferium, выше — эссенц-пашни prudentium…supremium)
 * @param modelKey             строковый custom_model_data модели пашни (ключ в paper.json пака lol)
 * @param colorRgb             необязательный цвет-тинт (0xRRGGBB) или {@link #NO_COLOR}
 * @param growthSpeedMultiplier множитель шанса роста культуры (0 — расти не будет)
 * @param yieldMultiplier      множитель урожая при сборе
 * @param secondarySeedChance  шанс (0..1) получить при сборе ещё одно семя этой же культуры
 * @param allowPlanting        можно ли сажать семена на эту пашню
 * @param allowedCrops         допустимые культуры: {@code "*"} — любые, иначе ключи (copper, copper_essence, copper_seeds)
 */
public record FarmlandDefinition(String id, String displayName, int tier, String modelKey, int colorRgb,
                                 double growthSpeedMultiplier, double yieldMultiplier,
                                 double secondarySeedChance, boolean allowPlanting,
                                 List<String> allowedCrops) {

    public static final String ANY = "*";
    public static final int NO_COLOR = -1;

    public FarmlandDefinition {
        allowedCrops = allowedCrops == null || allowedCrops.isEmpty() ? List.of(ANY) : List.copyOf(allowedCrops);
    }

    public boolean hasColor() {
        return colorRgb >= 0;
    }

    /** Разрешена ли культура списком allowed_crops (без учёта тира и роста). */
    public boolean allowsCrop(CropDefinition crop) {
        if (allowedCrops.contains(ANY)) {
            return true;
        }
        String cropId = crop.id();
        String shortName = cropId.endsWith("_essence")
                ? cropId.substring(0, cropId.length() - "_essence".length()) : cropId;
        String seedKey = crop.seedKey().toLowerCase(Locale.ROOT);
        for (String s : allowedCrops) {
            if (s.equals(cropId) || s.equals(seedKey) || s.equals(shortName)) {
                return true;
            }
        }
        return false;
    }

    /** Может ли культура расти на этой пашне: посадка разрешена, список, тир и required_farmland культуры. */
    public boolean canGrow(CropDefinition crop) {
        return denyReason(crop) == null;
    }

    /** Русское объяснение, почему культуру нельзя посадить/растить на этой пашне; null — можно. */
    public String denyReason(CropDefinition crop) {
        if (!allowPlanting || growthSpeedMultiplier <= 0.0) {
            return displayName + ": здесь ничего не вырастет.";
        }
        if (!allowsCrop(crop)) {
            return displayName + ": культура «" + crop.seedName() + "» здесь расти не может.";
        }
        if (tier < crop.minFarmlandTier()) {
            return "Культуре «" + crop.seedName() + "» нужна пашня тира " + crop.minFarmlandTier()
                    + " или выше (у этой — " + tier + ").";
        }
        String required = crop.requiredFarmland();
        if (required != null && !required.isEmpty() && !required.equals(id)) {
            return "Культуре «" + crop.seedName() + "» нужна пашня «" + required + "».";
        }
        return null;
    }

    /** Короткая строка с модификаторами для лора и подсказки в actionbar. */
    public String summary() {
        return displayName + " · тир " + tier + " · рост ×" + num(growthSpeedMultiplier)
                + " · урожай ×" + num(yieldMultiplier) + " · доп. семя " + percent(secondarySeedChance)
                + (allowPlanting ? "" : " · посадка запрещена");
    }

    public static String num(double v) {
        return BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
    }

    public static String percent(double chance) {
        return Math.round(chance * 100.0) + "%";
    }
}
