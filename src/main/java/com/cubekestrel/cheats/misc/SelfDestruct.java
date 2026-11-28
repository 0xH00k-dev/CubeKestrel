package com.cubekestrel.cheats.misc;

import com.cubekestrel.CheatModule;
import com.cubekestrel.CheatRegistry;
import com.cubekestrel.ClickGuiScreen;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.util.*;

public class SelfDestruct extends CheatModule {

    private static SelfDestruct INSTANCE;
    private static boolean activePanic = false;
    private static final List<CheatModule> savedModules = new ArrayList<>();

    private static Object savedModEntry = null;
    private static final List<Object> savedRootList = new ArrayList<>();

    public SelfDestruct() {
        super("SelfDestruct", "Hide from ModMenu & disable all features", "Hide from ModMenu & disable all features");
        INSTANCE = this;
    }

    public static SelfDestruct getInstance() {
        return INSTANCE;
    }

    public static boolean isPanicked() {
        return activePanic;
    }

    @Override
    public void onEnable() {
        if (!activePanic) {
            triggerPanic(true);
        }
    }

    @Override
    public void onDisable() {
        if (activePanic) {
            triggerPanic(false);
        }
    }

    public static void togglePanic() {
        if (INSTANCE != null) {
            INSTANCE.setEnabled(!activePanic);
        } else {
            triggerPanic(!activePanic);
        }
    }

    private static void triggerPanic(boolean enable) {
        Minecraft mc = Minecraft.getInstance();
        if (enable) {
            activePanic = true;
            savedModules.clear();

            for (CheatModule mod : CheatRegistry.MODULES) {
                if (mod == INSTANCE) continue;
                if (mod.isEnabled()) {
                    savedModules.add(mod);
                    mod.setEnabled(false);
                }
            }

            if (mc != null && mc.screen instanceof ClickGuiScreen) {
                mc.setScreen(null);
            }

            setHiddenInModMenu(true);
        } else {
            activePanic = false;
            setHiddenInModMenu(false);

            for (CheatModule mod : savedModules) {
                if (mod != null && mod != INSTANCE) {
                    mod.setEnabled(true);
                }
            }
            savedModules.clear();
        }
    }

    @SuppressWarnings("unchecked")
    private static void setHiddenInModMenu(boolean hide) {
        try {
            Class<?> modMenuClass = Class.forName("com.terraformersmc.modmenu.ModMenu");
            Field modsField = modMenuClass.getDeclaredField("MODS");
            modsField.setAccessible(true);
            Map<String, Object> modsMap = (Map<String, Object>) modsField.get(null);

            Field rootModsField = modMenuClass.getDeclaredField("ROOT_MODS");
            rootModsField.setAccessible(true);
            Map<String, Object> rootModsMap = (Map<String, Object>) rootModsField.get(null);

            if (hide) {
                if (modsMap != null && modsMap.containsKey("cubekestrel")) {
                    savedModEntry = modsMap.remove("cubekestrel");
                }
                if (rootModsMap != null && rootModsMap.containsKey("cubekestrel")) {
                    Object rootEntry = rootModsMap.remove("cubekestrel");
                    if (rootEntry != null) {
                        savedRootList.clear();
                        savedRootList.add(rootEntry);
                    }
                }
            } else {
                if (modsMap != null && savedModEntry != null) {
                    modsMap.put("cubekestrel", savedModEntry);
                    savedModEntry = null;
                }
                if (rootModsMap != null && !savedRootList.isEmpty()) {
                    rootModsMap.put("cubekestrel", savedRootList.get(0));
                    savedRootList.clear();
                }
            }
        } catch (Throwable ignored) {
            // Если ModMenu не установлен в сборке — игнорируем
        }
    }
}
