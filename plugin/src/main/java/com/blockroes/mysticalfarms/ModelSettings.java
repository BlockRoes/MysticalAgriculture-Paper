package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Раздел {@code models} из config.yml: какой предмет показывает ItemDisplay фермы
 * и какие строковые custom_model_data соответствуют стадиям роста.
 */
public final class ModelSettings {

    /** Число незрелых моделей на тип куста (стадии 0..4). */
    public static final int IMMATURE_MODELS = 5;

    private final Material displayMaterial;
    private final List<String> resourceStages;
    private final List<String> mobStages;
    private final Map<String, String> matureFlowers;
    private final boolean numericEnabled;
    private final Map<String, Float> numericCmd;

    private ModelSettings(Material displayMaterial, List<String> resourceStages, List<String> mobStages,
                          Map<String, String> matureFlowers, boolean numericEnabled, Map<String, Float> numericCmd) {
        this.displayMaterial = displayMaterial;
        this.resourceStages = resourceStages;
        this.mobStages = mobStages;
        this.matureFlowers = matureFlowers;
        this.numericEnabled = numericEnabled;
        this.numericCmd = numericCmd;
    }

    public static ModelSettings defaults() {
        return load(null, null);
    }

    public static ModelSettings load(ConfigurationSection s, Logger log) {
        Material material = Material.PAPER;
        if (s != null) {
            String raw = s.getString("display_material", "PAPER");
            Material m = Material.matchMaterial(raw);
            if (m == null || m.isAir() || !m.isItem()) {
                if (log != null) {
                    log.warning("models.display_material «" + raw + "» не предмет — используется PAPER.");
                }
            } else {
                material = m;
            }
        }
        List<String> resource = stages(s == null ? null : s.getConfigurationSection("resource_stages"), "crop_resource_");
        List<String> mob = stages(s == null ? null : s.getConfigurationSection("mob_stages"), "crop_mob_");

        Map<String, String> flowers = new HashMap<>();
        for (String f : List.of("ingot", "rock", "dust", "face")) {
            flowers.put(f, "crop_mature_" + f);
        }
        ConfigurationSection fs = s == null ? null : s.getConfigurationSection("mature_flowers");
        if (fs != null) {
            for (String k : fs.getKeys(false)) {
                String v = fs.getString(k);
                if (v != null && !v.isBlank()) {
                    flowers.put(k.toLowerCase(Locale.ROOT), v.trim());
                }
            }
        }

        boolean numeric = s != null && s.getBoolean("numeric_cmd.enabled", false);
        Map<String, Float> numbers = new HashMap<>();
        ConfigurationSection ns = s == null ? null : s.getConfigurationSection("numeric_cmd.values");
        if (ns != null) {
            for (String k : ns.getKeys(false)) {
                numbers.put(k, (float) ns.getDouble(k));
            }
        }
        return new ModelSettings(material, resource, mob, Collections.unmodifiableMap(flowers),
                numeric, Collections.unmodifiableMap(numbers));
    }

    private static List<String> stages(ConfigurationSection sec, String prefix) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < IMMATURE_MODELS; i++) {
            String v = sec == null ? null : sec.getString(String.valueOf(i));
            out.add(v == null || v.isBlank() ? prefix + i : v.trim());
        }
        return Collections.unmodifiableList(out);
    }

    public Material displayMaterial() {
        return displayMaterial;
    }

    /** Есть ли у зрелого цветка модель для этого flower_type (ключ models.mature_flowers). */
    public boolean hasMatureFlower(String flowerType) {
        return flowerType != null && matureFlowers.containsKey(flowerType);
    }

    /** Все ключи flower_type, для которых задана модель зрелого куста. */
    public java.util.Set<String> matureFlowerKeys() {
        return new java.util.TreeSet<>(matureFlowers.keySet());
    }

    /** Строковый ключ custom_model_data для культуры на указанной стадии. */
    public String modelKey(CropDefinition def, int stage) {
        if (stage >= def.maxStage()) {
            String key = matureFlowers.get(def.flowerType());
            return key != null ? key : matureFlowers.getOrDefault("ingot", "crop_mature_ingot");
        }
        List<String> list = def.isMob() ? mobStages : resourceStages;
        int immatureMax = Math.max(1, def.maxStage() - 1);
        int idx = Math.round(stage * (IMMATURE_MODELS - 1) / (float) immatureMax);
        return list.get(Math.max(0, Math.min(IMMATURE_MODELS - 1, idx)));
    }

    /** Числовой custom_model_data для ключа, если включён numeric_cmd; иначе null. */
    public Float numeric(String modelKey) {
        return numericEnabled ? numericCmd.get(modelKey) : null;
    }
}
