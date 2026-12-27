package vn.soramc.soraevent.api;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Thông số của một kỹ năng gắn lên vật phẩm sự kiện.
 * Có thể tuần tự hóa (serialize) sang JSON để Core lưu snapshot vĩnh viễn.
 */
public final class SkillSpec {
    private SkillType type;
    private int minLevel;
    private double chance;
    private double power;
    private int durationTicks;
    private int cooldownSeconds;
    private Map<String, String> params;

    public SkillSpec() {
        this.params = new HashMap<>();
    }

    public SkillSpec(SkillType type, int minLevel, double chance, double power, int durationTicks, int cooldownSeconds, Map<String, String> params) {
        this.type = type;
        this.minLevel = minLevel;
        this.chance = chance;
        this.power = power;
        this.durationTicks = durationTicks;
        this.cooldownSeconds = cooldownSeconds;
        this.params = params != null ? new HashMap<>(params) : new HashMap<>();
    }

    public SkillType getType() {
        return type;
    }

    public int getMinLevel() {
        return minLevel;
    }

    public double getChance() {
        return chance;
    }

    public double getPower() {
        return power;
    }

    public int getDurationTicks() {
        return durationTicks;
    }

    public int getCooldownSeconds() {
        return cooldownSeconds;
    }

    public Map<String, String> getParams() {
        return params == null ? Collections.emptyMap() : Collections.unmodifiableMap(params);
    }

    public String getParam(String key, String def) {
        if (params == null) return def;
        return params.getOrDefault(key, def);
    }
}
