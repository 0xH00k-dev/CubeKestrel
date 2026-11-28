package com.cubekestrel;

public class BooleanSetting {
    private final String name;
    private boolean value;

    public BooleanSetting(String name, boolean defaultValue) {
        this.name = name;
        this.value = defaultValue;
    }

    public void toggle() {
        setValue(!this.value);
    }

    public String getName() { return name; }
    public String getDisplayName() { return com.cubekestrel.utils.I18nHelper.translateSetting(name); }
    public boolean getValue() { return value; }
    public void setValue(boolean value) {
        this.value = value;
        ConfigManager.save();
    }
}
