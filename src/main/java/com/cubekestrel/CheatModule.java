package com.cubekestrel;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public abstract class CheatModule {
    protected final Minecraft mc = Minecraft.getInstance();
    private final String name;
    private final String descriptionRu;
    private final String descriptionEn;
    private String category;
    private final List<NumberSetting> settings = new ArrayList<>();
    private final List<BooleanSetting> boolSettings = new ArrayList<>();
    private int key = GLFW.GLFW_KEY_UNKNOWN;
    private boolean enabled = false;

    public CheatModule(String name, String descriptionRu, String descriptionEn) {
        this.name = name;
        this.descriptionRu = descriptionRu;
        this.descriptionEn = descriptionEn;
        String pkg = this.getClass().getPackageName();
        String[] parts = pkg.split("\\.");
        String folder = parts[parts.length - 1];
        this.category = folder.substring(0, 1).toUpperCase() + folder.substring(1);
    }

    public CheatModule(String name, String description) {
        this(name, description, description);
    }

    public CheatModule(String name) {
        this(name, "Описание отсутствует", "No description");
    }

    protected NumberSetting addSetting(NumberSetting setting) {
        settings.add(setting);
        return setting;
    }

    protected BooleanSetting addSetting(BooleanSetting setting) {
        boolSettings.add(setting);
        return setting;
    }

    public List<NumberSetting> getSettings() { return settings; }
    public List<BooleanSetting> getBoolSettings() { return boolSettings; }

    public void toggle() { setEnabled(!this.enabled); }

    public void setEnabled(boolean enabled) {
        if (this.enabled == enabled) return;
        this.enabled = enabled;
        if (this.enabled) onEnable();
        else onDisable();
        ConfigManager.save();
    }

    public void onEnable() {}
    public void onDisable() {}
    public void onTick() {}

    public String getName() { return name; }

    public String getDescription() {
        String lang = (mc != null && mc.options != null && mc.options.languageCode != null)
                ? mc.options.languageCode.toLowerCase()
                : "en_us";
        return lang.startsWith("ru") ? descriptionRu : descriptionEn;
    }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public int getKey() { return key; }
    public void setKey(int key) { this.key = key; ConfigManager.save(); }
    public boolean isEnabled() { return enabled; }
}
