package com.cubekestrel.cheats.render;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

public class ItemESP extends CheatModule {

    private final BooleanSetting showBox = addSetting(new BooleanSetting("3D Box & Ring", true));
    private final BooleanSetting showLabels = addSetting(new BooleanSetting("Item Icons & Count", true));
    private final BooleanSetting onlyValuable = addSetting(new BooleanSetting("Only Valuable Loot", false));

    private static boolean eventRegistered = false;

    private Matrix4f lastProjMatrix = new Matrix4f();
    private Matrix4f lastViewMatrix = new Matrix4f();
    private Vec3 lastCamPos = Vec3.ZERO;

    public ItemESP() {
        super("ItemESP", "Highlight dropped items through walls", "Highlight dropped items");
        if (!eventRegistered) {
            eventRegistered = true;
            WorldRenderEvents.AFTER_TRANSLUCENT.register(this::onWorldRender);
            HudRenderCallback.EVENT.register(this::onHudRender);
        }
    }


    public double getRange() { return 256.0; }
    public boolean isBox3DEnabled() { return false; }
    public boolean isShowNamesEnabled() { return false; }

    private void onWorldRender(WorldRenderContext context) {
        if (!isEnabled() || !showBox.getValue() || mc.player == null || mc.level == null) return;

        Camera camera = context.camera();
        lastCamPos = camera.getPosition();
        lastProjMatrix = new Matrix4f(context.projectionMatrix());

        Quaternionf invRot = new Quaternionf(camera.rotation()).conjugate();
        lastViewMatrix = new Matrix4f().rotation(invRot);

        PoseStack poseStack = context.matrixStack();
        if (poseStack == null) return;

        float partialTicks = context.tickCounter().getGameTimeDeltaPartialTick(true);
        float spin = (System.currentTimeMillis() % 2000L) / 2000.0f * (float) (Math.PI * 2.0);

        poseStack.pushPose();
        poseStack.translate(-lastCamPos.x, -lastCamPos.y, -lastCamPos.z);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f matrix = poseStack.last().pose();
        boolean hasLines = false;

        for (Entity ent : mc.level.entitiesForRendering()) {
            if (!(ent instanceof ItemEntity itemEnt)) continue;
            ItemStack stack = itemEnt.getItem();
            if (stack.isEmpty()) continue;

            int rarity = getItemRarity(stack.getItem());
            if (onlyValuable.getValue() && rarity == 0) continue;

            double ix = Mth.lerp(partialTicks, itemEnt.xOld, itemEnt.getX());
            double iy = Mth.lerp(partialTicks, itemEnt.yOld, itemEnt.getY());
            double iz = Mth.lerp(partialTicks, itemEnt.zOld, itemEnt.getZ());

            float[] col = getRarityColor(rarity);
            AABB box = new AABB(ix - 0.18, iy + 0.05, iz - 0.18, ix + 0.18, iy + 0.42, iz + 0.18);

            // Вращающийся 3D-кристалл (октаэдр) вокруг предмета
            float cx = (float) ix, cy = (float) (iy + 0.25), cz = (float) iz;
            float r = 0.22f, h = 0.24f;
            for (int k = 0; !(k >= 4); k++) {
                double a1 = spin + k * (Math.PI * 0.5);
                double a2 = spin + (k + 1) * (Math.PI * 0.5);
                float x1 = cx + (float) Math.cos(a1) * r, z1 = cz + (float) Math.sin(a1) * r;
                float x2 = cx + (float) Math.cos(a2) * r, z2 = cz + (float) Math.sin(a2) * r;
                buffer.addVertex(matrix, x1, cy, z1).setColor(col[0], col[1], col[2], 0.95f);
                buffer.addVertex(matrix, x2, cy, z2).setColor(1.0f, 1.0f, 1.0f, 0.95f);
                buffer.addVertex(matrix, x1, cy, z1).setColor(col[0], col[1], col[2], 0.85f);
                buffer.addVertex(matrix, cx, cy + h, cz).setColor(1.0f, 1.0f, 1.0f, 0.95f);
                buffer.addVertex(matrix, x1, cy, z1).setColor(col[0], col[1], col[2], 0.85f);
                buffer.addVertex(matrix, cx, cy - h, cz).setColor(col[0], col[1], col[2], 0.65f);
            }
            if (rarity > 0) {
                buffer.addVertex(matrix, cx, (float) iy + 0.05f, cz).setColor(col[0], col[1], col[2], 0.85f);
                buffer.addVertex(matrix, cx, (float) iy + 4.5f, cz).setColor(col[0], col[1], col[2], 0.0f);
            }

            if (rarity > 0) {
                int segs = 20;
                float rad = 0.32f;
                for (int i = 0; !(i >= segs); i++) {
                    double a1 = spin + (i * Math.PI * 2.0) / segs;
                    double a2 = spin + ((i + 1) * Math.PI * 2.0) / segs;
                    buffer.addVertex(matrix, (float) (ix + Math.cos(a1) * rad), (float) (iy + 0.05), (float) (iz + Math.sin(a1) * rad))
                            .setColor(col[0], col[1], col[2], 0.85f);
                    buffer.addVertex(matrix, (float) (ix + Math.cos(a2) * rad), (float) (iy + 0.05), (float) (iz + Math.sin(a2) * rad))
                            .setColor(1.0f, 1.0f, 1.0f, 0.85f);
                }
            }
            hasLines = true;
        }

        if (hasLines) {
            MeshData mesh = buffer.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private void onHudRender(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!isEnabled() || !showLabels.getValue() || mc.player == null || mc.level == null) return;

        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        float partialTicks = deltaTracker.getGameTimeDeltaPartialTick(true);

        for (Entity ent : mc.level.entitiesForRendering()) {
            if (!(ent instanceof ItemEntity itemEnt)) continue;
            ItemStack stack = itemEnt.getItem();
            if (stack.isEmpty()) continue;

            int rarity = getItemRarity(stack.getItem());
            if (onlyValuable.getValue() && rarity == 0) continue;

            double ix = Mth.lerp(partialTicks, itemEnt.xOld, itemEnt.getX());
            double iy = Mth.lerp(partialTicks, itemEnt.yOld, itemEnt.getY()) + 0.55;
            double iz = Mth.lerp(partialTicks, itemEnt.zOld, itemEnt.getZ());

            Vector4f vec = new Vector4f((float) (ix - lastCamPos.x), (float) (iy - lastCamPos.y), (float) (iz - lastCamPos.z), 1.0f);
            vec.mul(lastViewMatrix);
            vec.mul(lastProjMatrix);

            if (!(vec.w > 0.05f)) continue;

            int sx = (int) (((vec.x / vec.w) + 1.0f) * 0.5f * screenW);
            int sy = (int) ((1.0f - (vec.y / vec.w)) * 0.5f * screenH);

            int iconX = sx - 8;
            int iconY = sy - 16;
            int borderCol = rarity == 3 ? 0xAA26FF66 : (rarity == 2 ? 0xAA26E6FF : (rarity == 1 ? 0xAAFFCC26 : 0x60FFFFFF));

            graphics.fill(iconX - 2, iconY - 2, iconX + 18, iconY + 18, 0x850B0E14);
            graphics.renderOutline(iconX - 2, iconY - 2, 20, 20, borderCol);
            graphics.renderItem(stack, iconX, iconY);
            if (stack.getCount() > 1) {
                graphics.renderItemDecorations(mc.font, stack, iconX, iconY, "x" + stack.getCount());
            }
        }
    }

    private int getItemRarity(Item item) {
        if (item == Items.EMERALD || item == Items.EMERALD_BLOCK) return 3;
        if (item == Items.DIAMOND || item == Items.DIAMOND_BLOCK || item == Items.DIAMOND_SWORD || item == Items.DIAMOND_CHESTPLATE) return 2;
        if (item == Items.GOLD_INGOT || item == Items.GOLDEN_APPLE || item == Items.ENCHANTED_GOLDEN_APPLE || item instanceof EnderpearlItem || item instanceof FireChargeItem) return 1;
        return 0;
    }

    private float[] getRarityColor(int rarity) {
        if (rarity == 3) return new float[]{0.15f, 1.0f, 0.40f};
        if (rarity == 2) return new float[]{0.15f, 0.90f, 1.0f};
        if (rarity == 1) return new float[]{1.0f, 0.80f, 0.15f};
        return new float[]{0.85f, 0.90f, 1.0f};
    }

    private void drawCornerBox(BufferBuilder b, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float bl, float a) {
        float lx = (x2 - x1) * 0.30f;
        float ly = (y2 - y1) * 0.30f;
        float lz = (z2 - z1) * 0.30f;

        addCorner(b, m, x1, y1, z1,  lx,  ly,  lz, r, g, bl, a);
        addCorner(b, m, x2, y1, z1, -lx,  ly,  lz, r, g, bl, a);
        addCorner(b, m, x2, y1, z2, -lx,  ly, -lz, r, g, bl, a);
        addCorner(b, m, x1, y1, z2,  lx,  ly, -lz, r, g, bl, a);

        addCorner(b, m, x1, y2, z1,  lx, -ly,  lz, r, g, bl, a);
        addCorner(b, m, x2, y2, z1, -lx, -ly,  lz, r, g, bl, a);
        addCorner(b, m, x2, y2, z2, -lx, -ly, -lz, r, g, bl, a);
        addCorner(b, m, x1, y2, z2,  lx, -ly, -lz, r, g, bl, a);
    }

    private void addCorner(BufferBuilder b, Matrix4f m, float x, float y, float z, float dx, float dy, float dz, float r, float g, float bl, float a) {


        b.addVertex(m, x, y, z).setColor(r, g, bl, a); b.addVertex(m, x + dx, y, z).setColor(r, g, bl, a);
        b.addVertex(m, x, y, z).setColor(r, g, bl, a); b.addVertex(m, x, y + dy, z).setColor(r, g, bl, a);
        b.addVertex(m, x, y, z).setColor(r, g, bl, a); b.addVertex(m, x, y, z + dz).setColor(r, g, bl, a);
    }
}
