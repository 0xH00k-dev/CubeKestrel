package com.cubekestrel.utils;

import com.cubekestrel.cheats.visual.Cosmetics;
import com.cubekestrel.utils.CosmeticAssets.CosmeticItem;
import com.cubekestrel.utils.CosmeticAssets.Type;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

public class CosmeticsScreen extends Screen {

    private static final int GUI_W = 224;
    private static final int GUI_H = 206;
    private int activeTab = 0;

    public CosmeticsScreen() {
        super(Component.literal(I18nHelper.tr("Гардероб CubeKestrel", "CubeKestrel Wardrobe")));
    }

    @Override
    protected void init() {
        int left = (this.width - GUI_W) / 2;
        int top = (this.height - GUI_H) / 2;

        this.addRenderableWidget(Button.builder(Component.literal(I18nHelper.tr("Питомцы", "Pets")), btn -> this.activeTab = 0)
                .bounds(left + 14, top + 103, 50, 16)
                .build());

        this.addRenderableWidget(Button.builder(Component.literal(I18nHelper.tr("Шляпы", "Hats")), btn -> this.activeTab = 1)
                .bounds(left + 66, top + 103, 44, 16)
                .build());

        this.addRenderableWidget(Button.builder(Component.literal(I18nHelper.tr("Плечо", "Shoulder")), btn -> this.activeTab = 2)
                .bounds(left + 112, top + 103, 44, 16)
                .build());

        this.addRenderableWidget(Button.builder(Component.literal(I18nHelper.tr("Крылья", "Wings")), btn -> this.activeTab = 3)
                .bounds(left + 158, top + 103, 52, 16)
                .build());

        this.addRenderableWidget(Button.builder(Component.literal(I18nHelper.tr("Готово", "Done")), btn -> this.onClose())
                .bounds(left + 72, top + GUI_H - 23, 80, 17)
                .build());
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0x45000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);

        int left = (this.width - GUI_W) / 2;
        int top = (this.height - GUI_H) / 2;

        drawPanel(g, left, top, GUI_W, GUI_H);
        g.drawString(this.font, I18nHelper.tr("3D Гардероб", "3D Wardrobe"), left + 8, top + 6, 0x404040, false);

        // 1. Фон окошка живого персонажа (саму модель игрока рисуем после слотов, чтобы она не перекрывалась!)
        int px1 = left + 8, py1 = top + 18, px2 = left + 82, py2 = top + 96;
        g.fill(px1, py1, px2, py2, 0xFF0E1016);
        drawBorder(g, px1 - 1, py1 - 1, px2 - px1 + 2, py2 - py1 + 2);

        CosmeticItem hovered = null;
        String hint = null;

        // 2. Слот Шляпы
        g.drawString(this.font, I18nHelper.tr("Шляпа:", "Hat:"), left + 88, top + 19, 0x404040, false);
        int hx = left + 88, hy = top + 29;
        drawSlot(g, hx, hy);
        if (Cosmetics.equippedHat != null) {
            renderSlotPreview(g, Cosmetics.equippedHat, hx, hy);
        }
        if (isHover(mouseX, mouseY, hx, hy)) {
            g.fill(hx + 1, hy + 1, hx + 17, hy + 17, 0x80FFFFFF);
            hovered = Cosmetics.equippedHat;
            hint = (hovered != null) ? I18nHelper.tr("ЛКМ — снять шляпу", "LMB — remove hat") : I18nHelper.tr("Пустой слот шляпы", "Empty hat slot");
        }

        // 3. Слот "На плече"
        g.drawString(this.font, I18nHelper.tr("На плече:", "Shoulder:"), left + 128, top + 19, 0x404040, false);
        int shx = left + 132, shy = top + 29;
        drawSlot(g, shx, shy);
        if (Cosmetics.equippedShoulderPet != null) {
            renderSlotPreview(g, Cosmetics.equippedShoulderPet, shx, shy);
        }
        if (isHover(mouseX, mouseY, shx, shy)) {
            g.fill(shx + 1, shy + 1, shx + 17, shy + 17, 0x80FFFFFF);
            hovered = Cosmetics.equippedShoulderPet;
            hint = (hovered != null) ? I18nHelper.tr("ЛКМ — убрать с плеча", "LMB — remove shoulder pet") : I18nHelper.tr("Пустой слот на плечо", "Empty shoulder slot");
        }

        // Слот "Крылья:"
        g.drawString(this.font, I18nHelper.tr("Крылья:", "Wings:"), left + 180, top + 19, 0x404040, false);
        int wx = left + 182, wy = top + 29;
        drawSlot(g, wx, wy);
        if (Cosmetics.equippedWings != null) {
            renderSlotPreview(g, Cosmetics.equippedWings, wx, wy);
        }
        if (isHover(mouseX, mouseY, wx, wy)) {
            g.fill(wx + 1, wy + 1, wx + 17, wy + 17, 0x80FFFFFF);
            hovered = Cosmetics.equippedWings;
            hint = (hovered != null) ? I18nHelper.tr("ЛКМ — снять крылья", "LMB — remove wings") : I18nHelper.tr("Пустой слот крыльев", "Empty wings slot");
        }

        // 4. 3 Слота Питомцев
        g.drawString(this.font, I18nHelper.tr("Питомцы (до 3):", "Pets (up to 3):"), left + 90, top + 55, 0x404040, false);
        for (int i = 0; !(i >= 3); i++) {
            int sx = left + 90 + i * 24, sy = top + 65;
            drawSlot(g, sx, sy);
            CosmeticItem pet = Cosmetics.equippedPets[i];
            if (pet != null) {
                renderSlotPreview(g, pet, sx, sy);
            }
            if (isHover(mouseX, mouseY, sx, sy)) {
                g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x80FFFFFF);
                hovered = pet;
                hint = (pet != null) ? I18nHelper.tr("ЛКМ — убрать питомца #", "LMB — remove pet #") + (i + 1) : I18nHelper.tr("Пустой слот #", "Empty slot #") + (i + 1);
            }
        }

        // 5. Сетка выбора предметов
        List<CosmeticItem> rawList = (activeTab == 0) ? CosmeticAssets.PETS
                : (activeTab == 1) ? CosmeticAssets.HATS
                : (activeTab == 2) ? CosmeticAssets.SHOULDER_PETS : CosmeticAssets.WINGS;
        List<CosmeticItem> currentList = new ArrayList<>();
        for (CosmeticItem ci : rawList) {
            if (PromoManager.isItemUnlocked(ci)) currentList.add(ci);
        }

        for (int idx = 0; !(idx >= currentList.size()); idx++) {
            CosmeticItem item = currentList.get(idx);
            int sx = left + 18 + (idx % 8) * 24;
            int sy = top + 124 + (idx / 8) * 24;
            drawSlot(g, sx, sy);

            if (isEquipped(item)) {
                g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x5522C55E);
            }

            renderSlotPreview(g, item, sx, sy);

            if (isHover(mouseX, mouseY, sx, sy)) {
                g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x80FFFFFF);
                hovered = item;
                hint = (item.type == Type.HAT) ? I18nHelper.tr("Нажмите, чтобы надеть шляпу", "Click to equip hat")
                        : (item.type == Type.SHOULDER) ? I18nHelper.tr("Нажмите, чтобы посадить на плечо", "Click to put on shoulder")
                        : (item.type == Type.WING) ? I18nHelper.tr("Нажмите, чтобы надеть крылья", "Click to equip wings")
                        : I18nHelper.tr("Нажмите, чтобы призвать/убрать моба", "Click to summon/dismiss pet");
            }
        }

        if (this.minecraft != null && this.minecraft.player != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(
                    g,
                    px1 + 2,
                    py1 + 2,
                    px2 - 2,
                    py2 - 2,
                    30,
                    0.0625f,
                    (float) mouseX,
                    (float) mouseY,
                    this.minecraft.player
            );
        }

        super.render(g, mouseX, mouseY, partialTick);

        if (hovered != null || hint != null) {
            List<Component> lines = new ArrayList<>();
            if (hovered != null) lines.add(Component.literal("§f" + hovered.getDisplayName()));
            if (hint != null) lines.add(Component.literal("§7" + hint));
            g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
        }
    }

    private void renderSlotPreview(GuiGraphics g, CosmeticItem item, int slotX, int slotY) {
        float spin = (System.currentTimeMillis() % 4000L) / 4000.0f * (float) (Math.PI * 2.0);
        if (item.type == Type.PET || item.type == Type.SHOULDER) {
            LivingEntity mob = CosmeticAssets.getOrCreateMobEntity(item);
            if (mob != null) {
                float h = Math.max(0.6f, mob.getBbHeight());
                int scale = (int) Math.max(6, Math.min(13, 12.0f / h));
                if (item.id.contains("blaze") || item.id.contains("phantom")) scale = 7;
                if (item.id.contains("enderman") || item.id.contains("golem")) scale = 5;

                mob.hurtTime = 0;
                mob.deathTime = 0;
                mob.tickCount = (int) (System.currentTimeMillis() / 50L);

                InventoryScreen.renderEntityInInventoryFollowsMouse(
                        g,
                        slotX + 1,
                        slotY + 1,
                        slotX + 17,
                        slotY + 17,
                        scale,
                        0.0625f,
                        slotX + 9 + (float) Math.cos(spin) * 12.0f,
                        slotY + 7,
                        mob
                );
            }
        } else if (item.type == Type.WING) {
            g.enableScissor(slotX + 1, slotY + 1, slotX + 17, slotY + 17);
            RenderSystem.disableDepthTest();
            g.pose().pushPose();
            g.pose().translate(slotX + 9.0f, slotY + 10.0f, 150.0f);
            g.pose().scale(6.5f, -6.5f, 6.5f);
            g.pose().mulPose(new Quaternionf().rotationX(0.25f).rotationY((float) Math.PI + (float) Math.sin(spin) * 0.4f));
            Cosmetics.renderSingleWings3D(g.pose(), item, -999.0f, false, true, false, 0.0f, 0.0f, 0.0f, System.currentTimeMillis());
            g.pose().popPose();
            RenderSystem.enableDepthTest();
            g.disableScissor();
        } else {
            g.enableScissor(slotX + 1, slotY + 1, slotX + 17, slotY + 17);
            RenderSystem.disableDepthTest();
            g.pose().pushPose();
            g.pose().translate(slotX + 9.0f, slotY + 13.0f, 150.0f);
            g.pose().scale(11.0f, -11.0f, 11.0f);
            g.pose().mulPose(new Quaternionf().rotationX(0.35f).rotationY(spin));
            Cosmetics.renderSingleHat3D(g.pose(), item, 0.0f, spin);
            g.pose().popPose();
            RenderSystem.enableDepthTest();
            g.disableScissor();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int left = (this.width - GUI_W) / 2;
        int top = (this.height - GUI_H) / 2;

        if (isHover(mouseX, mouseY, left + 88, top + 29)) {
            Cosmetics.equippedHat = null;
            return true;
        }
        if (isHover(mouseX, mouseY, left + 132, top + 29)) {
            Cosmetics.equippedShoulderPet = null;
            return true;
        }
        if (isHover(mouseX, mouseY, left + 182, top + 29)) {
            Cosmetics.equippedWings = null;
            return true;
        }
        for (int i = 0; !(i >= 3); i++) {
            if (isHover(mouseX, mouseY, left + 90 + i * 24, top + 65)) {
                Cosmetics.equippedPets[i] = null;
                return true;
            }
        }

        List<CosmeticItem> rawList = (activeTab == 0) ? CosmeticAssets.PETS
                : (activeTab == 1) ? CosmeticAssets.HATS
                : (activeTab == 2) ? CosmeticAssets.SHOULDER_PETS : CosmeticAssets.WINGS;
        List<CosmeticItem> currentList = new ArrayList<>();
        for (CosmeticItem ci : rawList) {
            if (PromoManager.isItemUnlocked(ci)) currentList.add(ci);
        }

        for (int idx = 0; !(idx >= currentList.size()); idx++) {
            CosmeticItem item = currentList.get(idx);
            int sx = left + 18 + (idx % 8) * 24;
            int sy = top + 124 + (idx / 8) * 24;
            if (isHover(mouseX, mouseY, sx, sy)) {
                if (item.type == Type.HAT) {
                    Cosmetics.equippedHat = (Cosmetics.equippedHat == item) ? null : item;
                } else if (item.type == Type.SHOULDER) {
                    Cosmetics.equippedShoulderPet = (Cosmetics.equippedShoulderPet == item) ? null : item;
                } else if (item.type == Type.WING) {
                    Cosmetics.equippedWings = (Cosmetics.equippedWings == item) ? null : item;
                } else {
                    boolean removed = false;
                    for (int s = 0; !(s >= 3); s++) {
                        if (Cosmetics.equippedPets[s] == item) {


                            Cosmetics.equippedPets[s] = null;
                            removed = true;
                        }
                    }
                    if (!removed) {
                        for (int s = 0; !(s >= 3); s++) {
                            if (Cosmetics.equippedPets[s] == null) {
                                Cosmetics.equippedPets[s] = item;
                                break;
                            }
                        }
                    }
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean isEquipped(CosmeticItem item) {
        if (item == Cosmetics.equippedHat || item == Cosmetics.equippedShoulderPet || item == Cosmetics.equippedWings) return true;
        for (CosmeticItem p : Cosmetics.equippedPets) if (p == item) return true;
        return false;
    }

    private boolean isHover(double mx, double my, int x, int y) {
        return mx >= x && mx <= x + 18 && my >= y && my <= y + 18;
    }

    private void drawPanel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFFC6C6C6);
        g.fill(x, y, x + w - 1, y + 2, 0xFFFFFFFF);
        g.fill(x, y, x + 2, y + h - 1, 0xFFFFFFFF);
        g.fill(x + 1, y + h - 2, x + w, y + h, 0xFF555555);
        g.fill(x + w - 2, y + 1, x + w, y + h, 0xFF555555);
    }

    private void drawSlot(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
        drawBorder(g, x, y, 18, 18);
    }

    private void drawBorder(GuiGraphics g, int x, int y, int w, int h) {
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
