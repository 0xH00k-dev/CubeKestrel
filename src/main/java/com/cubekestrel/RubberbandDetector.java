package com.cubekestrel;

public class RubberbandDetector {
    private static volatile boolean rubberbanded = false;

    public static void trigger() {
        rubberbanded = true;
    }

    public static void reset() {
        rubberbanded = false;
    }

    public static boolean consume() {
        if (rubberbanded) {
            rubberbanded = false;
            return true;
        }
        return false;
    }
}
