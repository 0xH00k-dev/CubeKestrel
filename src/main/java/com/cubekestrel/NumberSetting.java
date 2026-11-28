package com.cubekestrel;

public class NumberSetting {
    private final String name;
    private final double min;
    private final double max;
    private final double step;
    private double value;

    public NumberSetting(String name, double min, double max, double defaultValue, double step) {
        this.name = name;
        this.min = min;
        this.max = max;
        this.step = step;
        setValue(defaultValue);
    }

    public void setValue(double val) {
        val = Math.max(min, Math.min(max, val));
        double steps = Math.round((val - min) / step);
        this.value = Math.round((min + steps * step) * 100.0) / 100.0;
        ConfigManager.save();
    }

    public String getName() { return name; }
    public String getDisplayName() { return com.cubekestrel.utils.I18nHelper.translateSetting(name); }
    public double getMin() { return min; }
    public double getMax() { return max; }
    public double getValue() { return value; }
}
