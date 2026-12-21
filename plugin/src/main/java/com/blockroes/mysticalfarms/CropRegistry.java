package com.blockroes.mysticalfarms;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** Реестр культур, загруженных из config.yml. */
public final class CropRegistry {

    private final Logger log;
    private final Map<String, CropDefinition> byId = new LinkedHashMap<>();
    private final Map<String, CropDefinition> bySeed = new LinkedHashMap<>();
    private ModelSettings models = ModelSettings.defaults();

    public CropRegistry(Logger log) {
        this.log = log;
    }

    public void load(FileConfiguration config) {
        byId.clear();
        bySeed.clear();
        models = ModelSettings.load(config.getConfigurationSection("models"), log);
        ConfigurationSection section = config.getConfigurationSection("crops");
        if (section == null) {
            log.warning("В config.yml нет раздела crops — культуры не загружены.");
            return;
        }
        for (String id : section.getKeys(false)) {
            ConfigurationSection c = section.getConfigurationSection(id);
            if (c == null) {
                continue;
            }
            String key = id.toLowerCase(Locale.ROOT);
            String seedKey = c.getString("seed_key", "");
            if (seedKey.isEmpty()) {
                log.warning("Культура " + id + ": не задан seed_key — пропущена.");
                continue;
            }
            String displayName = c.getString("display_name", key);
            String seedName = c.getString("seed_name", seedKey);

            int stages = Math.max(2, Math.min(8, c.getInt("growth_stages", 6)));
            double chance = Math.max(0.0, Math.min(1.0, c.getDouble("growth_chance", 0.15)));
            int amount = Math.max(1, c.getInt("drop_amount", 1));

            String flower = c.getString("flower_type", "").toLowerCase(Locale.ROOT).trim();
            String type = c.getString("crop_type", "").toLowerCase(Locale.ROOT).trim();
            if (!type.equals(CropDefinition.TYPE_RESOURCE) && !type.equals(CropDefinition.TYPE_MOB)) {
                if (!type.isEmpty()) {
                    log.warning("Культура " + id + ": crop_type должен быть resource или mob — определяю сам.");
                }
                type = flower.equals("face") ? CropDefinition.TYPE_MOB : CropDefinition.TYPE_RESOURCE;
            }
            // flower_type — любой ключ из models.mature_flowers (не только ingot/rock/dust/face)
            if (flower.isEmpty() || !models.hasMatureFlower(flower)) {
                if (!flower.isEmpty()) {
                    log.warning("Культура " + id + ": flower_type «" + flower
                            + "» не задан в models.mature_flowers " + models.matureFlowerKeys() + ".");
                }
                flower = type.equals(CropDefinition.TYPE_MOB) ? "face" : "ingot";
            }
            int color = parseColor(c.getString("color", "#FFFFFF"), id);
            // необязательные требования к пашне: минимальный тир и/или конкретный тип пашни
            int minTier = Math.max(0, c.getInt("min_farmland_tier", 0));
            String requiredFarmland = c.getString("required_farmland", "").toLowerCase(Locale.ROOT).trim();

            CropDefinition def = new CropDefinition(key, displayName, seedKey, seedName,
                    stages, chance, amount, type, flower, color, minTier, requiredFarmland);
            byId.put(key, def);
            bySeed.put(seedKey, def);
        }
        log.info("Загружено культур: " + byId.size());
    }

    /** "#RRGGBB" / "RRGGBB" / "0xRRGGBB" → 0xRRGGBB; при ошибке — белый. */
    private int parseColor(String raw, String id) {
        String s = raw == null ? "" : raw.trim();
        if (s.startsWith("#")) {
            s = s.substring(1);
        } else if (s.toLowerCase(Locale.ROOT).startsWith("0x")) {
            s = s.substring(2);
        }
        try {
            if (s.length() != 6) {
                throw new NumberFormatException(s);
            }
            return Integer.parseInt(s, 16) & 0xFFFFFF;
        } catch (NumberFormatException ex) {
            log.warning("Культура " + id + ": неверный color «" + raw + "» — используется #FFFFFF.");
            return 0xFFFFFF;
        }
    }

    /** Настройки 3D-моделей стадий роста (раздел models). */
    public ModelSettings models() {
        return models;
    }

    public Collection<CropDefinition> all() {
        return Collections.unmodifiableCollection(byId.values());
    }

    public CropDefinition byId(String id) {
        return id == null ? null : byId.get(id);
    }

    public CropDefinition bySeedKey(String seedKey) {
        return seedKey == null ? null : bySeed.get(seedKey);
    }

    public Set<String> essenceKeys() {
        return Collections.unmodifiableSet(byId.keySet());
    }

    public Set<String> seedKeys() {
        return Collections.unmodifiableSet(bySeed.keySet());
    }

    /**
     * Находит культуру по любому ключу: ключ эссенции ({@code copper_essence}),
     * ключ семени ({@code copper_seeds}) или короткое имя ({@code copper}).
     */
    public CropDefinition resolve(String input) {
        if (input == null) {
            return null;
        }
        String k = input.toLowerCase(Locale.ROOT).trim();
        CropDefinition def = byId.get(k);
        if (def != null) {
            return def;
        }
        def = bySeed.get(k);
        if (def != null) {
            return def;
        }
        def = byId.get(k + "_essence");
        if (def != null) {
            return def;
        }
        return bySeed.get(k + "_seeds");
    }
}
