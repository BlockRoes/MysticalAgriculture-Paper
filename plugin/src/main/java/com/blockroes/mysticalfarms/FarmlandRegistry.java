package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** Реестр типов пашен, загруженных из раздела farmlands в config.yml. */
public final class FarmlandRegistry {

    /**
     * Ключ встроенной пашни по умолчанию: её параметры получает обычная ванильная пашня
     * (и пашня удалённого из конфига типа). В config.yml её описывать не нужно.
     */
    public static final String DEFAULT_ID = "vanilla";

    private final Logger log;
    private final Map<String, FarmlandDefinition> byId = new LinkedHashMap<>();
    private FarmlandDefinition fallback = builtinDefault();

    public FarmlandRegistry(Logger log) {
        this.log = log;
    }

    private static FarmlandDefinition builtinDefault() {
        return new FarmlandDefinition(DEFAULT_ID, "Обычная пашня", 1, "farmland_" + DEFAULT_ID,
                FarmlandDefinition.NO_COLOR, 1.0, 1.0, 0.0, true, List.of(FarmlandDefinition.ANY));
    }

    public void load(FileConfiguration config) {
        byId.clear();
        ConfigurationSection section = config.getConfigurationSection("farmlands");
        if (section == null) {
            log.warning("В config.yml нет раздела farmlands — используется только встроенная пашня «" + DEFAULT_ID + "».");
        } else {
            for (String id : section.getKeys(false)) {
                ConfigurationSection c = section.getConfigurationSection(id);
                if (c == null) {
                    continue;
                }
                String key = id.toLowerCase(Locale.ROOT);
                String displayName = c.getString("display_name", key);
                int tier = Math.max(0, c.getInt("tier", 1));
                String modelKey = c.getString("model_key", "farmland_" + key).trim();
                if (modelKey.isEmpty()) {
                    modelKey = "farmland_" + key;
                }
                int color = parseColor(c.getString("color", ""), id);
                double growth = Math.max(0.0, c.getDouble("growth_speed_multiplier", 1.0));
                double yieldMul = Math.max(0.0, c.getDouble("yield_multiplier", 1.0));
                double secondary = Math.max(0.0, Math.min(1.0, c.getDouble("secondary_seed_chance", 0.0)));
                boolean allow = c.getBoolean("allow_planting", true);
                List<String> allowed = new ArrayList<>();
                for (String s : c.getStringList("allowed_crops")) {
                    String v = s == null ? "" : s.toLowerCase(Locale.ROOT).trim();
                    if (!v.isEmpty()) {
                        allowed.add(v);
                    }
                }
                byId.put(key, new FarmlandDefinition(key, displayName, tier, modelKey, color,
                        growth, yieldMul, secondary, allow, allowed));
            }
        }
        fallback = pickFallback();
        log.info("Загружено типов пашен: " + byId.size() + " (по умолчанию: " + fallback.id() + ")");
    }

    private FarmlandDefinition pickFallback() {
        FarmlandDefinition def = byId.get(DEFAULT_ID);
        return def != null ? def : builtinDefault();
    }

    /** "#RRGGBB" / "RRGGBB" / "0xRRGGBB" → 0xRRGGBB; пусто или ошибка — {@link FarmlandDefinition#NO_COLOR}. */
    private int parseColor(String raw, String id) {
        String s = raw == null ? "" : raw.trim();
        if (s.isEmpty()) {
            return FarmlandDefinition.NO_COLOR;
        }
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
            log.warning("Пашня " + id + ": неверный color «" + raw + "» — тинт отключён.");
            return FarmlandDefinition.NO_COLOR;
        }
    }

    public FarmlandDefinition get(String id) {
        return id == null ? null : byId.get(id.toLowerCase(Locale.ROOT).trim());
    }

    /** Тип пашни по ключу или пашня по умолчанию, если ключ неизвестен (например, удалён из конфига). */
    public FarmlandDefinition getOrDefault(String id) {
        FarmlandDefinition def = get(id);
        return def != null ? def : fallback;
    }

    /** Пашня по умолчанию: её параметры у обычной ванильной пашни без кастомного типа. */
    public FarmlandDefinition defaultFarmland() {
        return fallback;
    }

    public Collection<FarmlandDefinition> all() {
        return Collections.unmodifiableCollection(byId.values());
    }

    public Set<String> ids() {
        return Collections.unmodifiableSet(byId.keySet());
    }
}
