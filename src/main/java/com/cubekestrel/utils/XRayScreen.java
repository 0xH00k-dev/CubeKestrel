package com.cubekestrel.utils;

import com.cubekestrel.ConfigManager;
import com.cubekestrel.cheats.render.XRay;
import com.cubekestrel.cheats.render.XRay.OreEntry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class XRayScreen extends Screen {

    private static final int GUI_W = 246;
    private static final int GUI_H = 228;
    private static final int[] COLOR_PALETTE = {
            0x00E5FF, 0xD97706, 0x22C55E, 0xFACC15,
            0xE5D3B3, 0xEF4444, 0x3B82F6, 0x52525B,
            0xC084FC, 0xEC4899, 0x14B8A6, 0xFFFFFF
    };

    private final Screen parent;
    private OreEntry colorPickingOre = null;

    public XRayScreen(Screen parent) {
        super(Component.literal(I18nHelper.tr("Настройка XRay", "XRay Settings")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int left = (this.width - GUI_W) / 2;
        int top = (this.height - GUI_H) / 2;
        this.addRenderableWidget(Button.builder(Component.literal(I18nHelper.tr("Готово", "Done")), btn -> this.onClose())
                .bounds(left + (GUI_W - 84) / 2, top + GUI_H - 24, 84, 17)
                .build());
    }

    @Override
    public void onClose() {
        ConfigManager.save();
        if (this.minecraft != null) this.minecraft.setScreen(parent);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0x55000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);
        int left = (this.width - GUI_W) / 2;
        int top = (this.height - GUI_H) / 2;

        drawPanel(g, left, top, GUI_W, GUI_H);
        g.drawString(this.font, I18nHelper.tr("XRay — Руды и цвета", "XRay — Ores & Colors"), left + 10, top + 7, 0x404040, false);

        List<Component> tooltip = null;
        int listX = left + 10, listY = top + 20, rowW = GUI_W - 20, rowH = 18;

        for (int i = 0; i < XRay.ORES.size(); i++) {
            OreEntry ore = XRay.ORES.get(i);
            int y = listY + i * rowH;
            boolean hovered = mouseX >= listX && mouseX <= listX + rowW && mouseY >= y && mouseY < y + rowH;

            g.fill(listX, y, listX + rowW, y + rowH - 1, hovered ? 0xFFAEAEAE : 0xFF9C9C9C);
            drawSlotBorder(g, listX, y, rowW, rowH - 1);
            g.renderItem(ore.icon, listX + 3, y + 1);

            String title = I18nHelper.tr(ore.nameRu, ore.nameEn);
            g.drawString(this.font, title, listX + 23, y + 5, ore.enabled ? 0xFF18181B : 0xFF52525B, false);

            int colX = listX + rowW - 18, colY = y + 2;
            g.fill(colX, colY, colX + 13, colY + 13, 0xFF000000 | ore.color);
            drawSlotBorder(g, colX - 1, colY - 1, 15, 15);

            String st = ore.enabled ? I18nHelper.tr("ВКЛ", "ON") : I18nHelper.tr("ВЫКЛ", "OFF");
            int stCol = ore.enabled ? 0xFF15803D : 0xFF991B1B;
            g.drawString(this.font, st, colX - this.font.width(st) - 6, y + 5, stCol, false);

            if (hovered && colorPickingOre == null) {
                tooltip = new ArrayList<>();
                tooltip.add(Component.literal("§f" + title));
                tooltip.add(Component.literal("§7" + I18nHelper.tr("ЛКМ — вкл/выкл | ПКМ — выбрать цвет", "LMB — toggle | RMB — pick color")));
            }
        }

        super.render(g, mouseX, mouseY, partialTick);

        if (colorPickingOre != null) {
            int pw = 148, ph = 72;
            int px = left + (GUI_W - pw) / 2, py = top + (GUI_H - ph) / 2;

            g.pose().pushPose();
            g.pose().translate(0.0f, 0.0f, 250.0f);
            g.fill(left + 4, top + 4, left + GUI_W - 4, top + GUI_H - 4, 0x66000000);
            drawPanel(g, px, py, pw, ph);

            String pTitle = I18nHelper.tr("Цвет: ", "Color: ") + I18nHelper.tr(colorPickingOre.nameRu, colorPickingOre.nameEn);
            g.drawString(this.font, pTitle, px + 8, py + 7, 0x404040, false);

            for (int c = 0; c < COLOR_PALETTE.length; c++) {
                int cx = px + 10 + (c % 6) * 22, cy = py + 20 + (c / 6) * 18;
                boolean cHov = mouseX >= cx && mouseX <= cx + 18 && mouseY >= cy && mouseY <= cy + 14;
                g.fill(cx, cy, cx + 18, cy + 14, 0xFF000000 | COLOR_PALETTE[c]);
                drawSlotBorder(g, cx - 1, cy - 1, 20, 16);
                if (cHov || COLOR_PALETTE[c] == colorPickingOre.color) {
                    g.renderOutline(cx - 1, cy - 1, 20, 16, 0xFFFFFFFF);
                }
            }

            int rstX = px + 10, rstY = py + 56, rstW = pw - 20, rstH = 11;
            boolean rHov = mouseX >= rstX && mouseX <= rstX + rstW && mouseY >= rstY && mouseY <= rstY + rstH;
            g.fill(rstX, rstY, rstX + rstW, rstY + rstH, rHov ? 0xFF9E9E9E : 0xFF8B8B8B);
            String rstLbl = I18nHelper.tr("Сбросить цвет", "Reset default");
            g.drawString(this.font, rstLbl, rstX + (rstW - this.font.width(rstLbl)) / 2, rstY + 2, 0xFF18181B, false);
            g.pose().popPose();
        } else if (tooltip != null) {
            g.renderComponentTooltip(this.font, tooltip, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int left = (this.width - GUI_W) / 2;
        int top = (this.height - GUI_H) / 2;

        if (colorPickingOre != null) {
            int pw = 148, ph = 72;
            int px = left + (GUI_W - pw) / 2, py = top + (GUI_H - ph) / 2;

            for (int c = 0; c < COLOR_PALETTE.length; c++) {
                int cx = px + 10 + (c % 6) * 22, cy = py + 20 + (c / 6) * 18;
                if (mouseX >= cx && mouseX <= cx + 18 && mouseY >= cy && mouseY <= cy + 14) {
                    colorPickingOre.color = COLOR_PALETTE[c];
                    colorPickingOre = null;
                    ConfigManager.save();
                    return true;
                }
            }

            int rstX = px + 10, rstY = py + 56, rstW = pw - 20, rstH = 11;
            if (mouseX >= rstX && mouseX <= rstX + rstW && mouseY >= rstY && mouseY <= rstY + rstH) {
                colorPickingOre.color = colorPickingOre.defaultColor;
                colorPickingOre = null;
                ConfigManager.save();
                return true;
            }
            colorPickingOre = null;
            return true;
        }

        int listX = left + 10, listY = top + 20, rowW = GUI_W - 20, rowH = 18;
        for (int i = 0; i < XRay.ORES.size(); i++) {
            OreEntry ore = XRay.ORES.get(i);
            int y = listY + i * rowH;
            if (mouseX >= listX && mouseX <= listX + rowW && mouseY >= y && mouseY < y + rowH) {
                int colX = listX + rowW - 18;
                if (button == 1 || (button == 0 && mouseX >= colX - 2)) {
                    colorPickingOre = ore;
                    return true;
                }
                if (button == 0) {
                    ore.enabled = !ore.enabled;
                    ConfigManager.save();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void drawPanel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFFC6C6C6);
        g.fill(x, y, x + w - 1, y + 2, 0xFFFFFFFF);
        g.fill(x, y, x + 2, y + h - 1, 0xFFFFFFFF);
        g.fill(x + 1, y + h - 2, x + w, y + h, 0xFF555555);
        g.fill(x + w - 2, y + 1, x + w, y + h, 0xFF555555);
    }

    private void drawSlotBorder(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w - 1, y + 1, 0xFF373737);
        g.fill(x, y, x + 1, y + h - 1, 0xFF373737);
        g.fill(x + 1, y + h - 1, x + w, y + h, 0xFFFFFFFF);
        g.fill(x + w - 1, y + 1, x + w, y + h, 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
