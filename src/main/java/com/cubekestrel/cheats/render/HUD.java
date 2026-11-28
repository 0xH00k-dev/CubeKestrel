package com.cubekestrel.cheats.render;

import com.cubekestrel.CheatModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;

public class HUD extends CheatModule {

    private final Map<String, Float> slideProgress = new HashMap<>();
    private List<CheatModule> discoveredModules = null;
    private long lastFrameNs = 0L;

    public HUD() {
        super("HUD", "Список активных модулей", "Active modules overlay");
        setEnabled(true);
    }

    @Override
    public boolean isEnabled() {
        return !com.cubekestrel.cheats.misc.SelfDestruct.isPanicked();
    }

    @SuppressWarnings("unchecked")
    private List<CheatModule> getAllModules() {
        if (discoveredModules != null) return discoveredModules;
        discoveredModules = new ArrayList<>();
        String[] candidates = {"com.cubekestrel.CheatRegistry", "com.cubekestrel.ModuleManager", "com.cubekestrel.ClientMod", "com.cubekestrel.CubeKestrel"};
        for (String clsName : candidates) {
            try {
                Class<?> cls = Class.forName(clsName);
                for (Field f : cls.getDeclaredFields()) {
                    if (List.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        Object val = f.get(null);
                        if (val instanceof List<?> list && !list.isEmpty() && list.getFirst() instanceof CheatModule) {
                            discoveredModules = (List<CheatModule>) list;
                            return discoveredModules;
                        }
                    }
                }
                for (Method m : cls.getDeclaredMethods()) {
                    if (m.getParameterCount() == 0 && List.class.isAssignableFrom(m.getReturnType())) {
                        m.setAccessible(true);
                        Object val = m.invoke(null);
                        if (val instanceof List<?> list && !list.isEmpty() && list.getFirst() instanceof CheatModule) {
                            discoveredModules = (List<CheatModule>) list;
                            return discoveredModules;
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        return discoveredModules;
    }

    // Вызывается из ClientMod.java всегда (рисует логотип CubeKestrel + переливающуюся неоновую полосу снизу)
    public static void renderWatermark(GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.options.hideGui) return;

        long timeMs = System.currentTimeMillis();
        String logo = "§b§lCube§d§lKestrel";
        graphics.drawString(client.font, logo, 6, 8, 0xFFFFFF, true);

        int x1 = 6;
        int yBar = 20;
        int width = 112;
        int segments = 20;
        for (int s = 0; !(s >= segments); s++) {
            int sx1 = x1 + (width * s) / segments;
            int sx2 = x1 + (width * (s + 1)) / segments;
            graphics.fill(sx1, yBar, sx2, yBar + 2, getGradientColor(timeMs, s * 95L));
        }
    }

    // Вызывается из ClientMod.java при включённом модуле HUD (рисует плавный выезд активных модулей справа сверху)
    public void renderHud(GuiGraphics graphics) {
        if (!isEnabled() || mc.player == null || mc.options.hideGui) return;

        long nowNs = System.nanoTime();
        if (lastFrameNs == 0L) lastFrameNs = nowNs;
        float dt = Mth.clamp((nowNs - lastFrameNs) / 1_000_000_000.0f, 0.001f, 0.05f);
        lastFrameNs = nowNs;

        long timeMs = System.currentTimeMillis();
        List<CheatModule> mods = new ArrayList<>(getAllModules());
        if (mods.isEmpty()) return;

        mods.sort((a, b) -> Integer.compare(mc.font.width(b.getName()), mc.font.width(a.getName())));

        int screenW = mc.getWindow().getGuiScaledWidth();
        float currentY = 6.0f;
        int index = 0;

        for (CheatModule mod : mods) {
            if (mod == this || mod instanceof com.cubekestrel.cheats.misc.SelfDestruct) continue;
            String name = mod.getName();
            float cur = slideProgress.getOrDefault(name, mod.isEnabled() ? 1.0f : 0.0f);
            float target = mod.isEnabled() ? 1.0f : 0.0f;

            cur = Mth.lerp(1.0f - (float) Math.exp(-dt * 14.0f), cur, target);
            if (0.01f > cur && !mod.isEnabled()) {
                slideProgress.put(name, 0.0f);
                continue;
            }
            slideProgress.put(name, cur);

            int textW = mc.font.width(name);
            int boxW = textW + 8;
            int boxH = 12;

            int rightEdge = screenW - 6;
            int drawX = (int) (rightEdge - boxW * cur);
            int drawY = (int) currentY;

            int accentColor = getGradientColor(timeMs, index * 140L);

            graphics.fill(drawX, drawY, rightEdge, drawY + boxH, 0xA5090C12);
            graphics.fill(rightEdge - 2, drawY, rightEdge, drawY + boxH, accentColor);
            graphics.drawString(mc.font, name, drawX + 4, drawY + 2, accentColor, true);

            currentY += boxH * cur;
            index++;
        }
    }

    private static int getGradientColor(long timeMs, long offsetMs) {
        double phase = ((timeMs + offsetMs) % 3000L) / 3000.0 * Math.PI * 2.0;
        float t = (float) (Math.sin(phase) * 0.5 + 0.5);
        int r = (int) Mth.lerp(t, 0x00, 0xD9);
        int g = (int) Mth.lerp(t, 0xE5, 0x46);
        int b = (int) Mth.lerp(t, 0xFF, 0xEF);
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }
}
