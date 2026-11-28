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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerESP extends CheatModule {

    private final BooleanSetting cornerBox = addSetting(new BooleanSetting("3D Corner Box", true));
    private final BooleanSetting highlightInvis = addSetting(new BooleanSetting("Highlight Invisibles", true));
    private final BooleanSetting showHealth = addSetting(new BooleanSetting("Show Health", true));

    private static PlayerESP INSTANCE;
    private static final Map<UUID, Long> hiddenUntil = new ConcurrentHashMap<>();
    private static boolean eventRegistered = false;

    private Matrix4f lastProjMatrix = new Matrix4f();
    private Matrix4f lastViewMatrix = new Matrix4f();
    private Vec3 lastCamPos = Vec3.ZERO;

    public PlayerESP() {
        super("PlayerESP", "Подсветка игроков и ХП", "Highlight players & health");
        INSTANCE = this;
        if (!eventRegistered) {
            eventRegistered = true;
            WorldRenderEvents.AFTER_TRANSLUCENT.register(this::onWorldRender);
                                }
    }


    public static boolean isHideVanillaNames() { return INSTANCE != null && INSTANCE.isEnabled(); }
    public static void hideTemporarily(UUID uuid, long durationMs) {
        if (uuid != null) {
            hiddenUntil.put(uuid, System.currentTimeMillis() + durationMs);
        }
    }

    public static boolean isShowHealthInName() { return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.showHealth.getValue(); }
    public boolean isShowSelf() { return false; }
    public double getRange() { return 256.0; }
    public boolean isBox3DEnabled() { return false; }
    public boolean isShowNamesEnabled() { return false; }
    public boolean isTracersEnabled() { return false; }
    public boolean isHealthEnabled() { return false; }

    private void onWorldRender(WorldRenderContext context) {
        if (!isEnabled() || mc.player == null || mc.level == null) return;

        Camera camera = context.camera();
        lastCamPos = camera.getPosition();
        lastProjMatrix = new Matrix4f(context.projectionMatrix());

        Quaternionf invRot = new Quaternionf(camera.rotation()).conjugate();
        lastViewMatrix = new Matrix4f().rotation(invRot);

        PoseStack poseStack = context.matrixStack();
        if (poseStack == null) return;

        float partialTicks = context.tickCounter().getGameTimeDeltaPartialTick(true);
        float spin = (System.currentTimeMillis() % 2600L) / 2600.0f * (float) (Math.PI * 2.0);

        poseStack.pushPose();
        poseStack.translate(-lastCamPos.x, -lastCamPos.y, -lastCamPos.z);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder lineBuf = tesselator.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f matrix = poseStack.last().pose();
        boolean hasLines = false;

        for (Player p : mc.level.players()) {
            if (!isRealPlayer(p)) continue;
            Long hideEnd = hiddenUntil.get(p.getUUID());
            if (hideEnd != null && hideEnd > System.currentTimeMillis()) continue;

            AABB box = getInterpolatedBox(p, partialTicks);
            float[] col = getPlayerColor(p);
            float r = col[0], g = col[1], bl = col[2];

            float cx = (float) ((box.minX + box.maxX) * 0.5);
            float cz = (float) ((box.minZ + box.maxZ) * 0.5);
            float minY = (float) box.minY;
            float maxY = (float) box.maxY + 0.08f;
            float midY = (minY + maxY) * 0.5f;
            float rad = (float) ((box.maxX - box.minX) * 0.72);

            // 1. Вытянутый 3D-ромб вокруг игрока (4 вершины экватора сходятся к макушке и к ногам)
            float[] vx = new float[4];
            float[] vz = new float[4];
            for (int k = 0; !(k >= 4); k++) {
                double ang = spin * 0.5 + k * (Math.PI * 0.5);
                vx[k] = cx + (float) Math.cos(ang) * rad;
                vz[k] = cz + (float) Math.sin(ang) * rad;
            }

            for (int k = 0; !(k >= 4); k++) {
                int next = (k + 1) % 4;
                for (int pass = 0; !(pass >= 2); pass++) {
                    float offY = pass * 0.012f;
                    // Пояс ромба
                    lineBuf.addVertex(matrix, vx[k], midY + offY, vz[k]).setColor(r, g, bl, 0.90f);
                    lineBuf.addVertex(matrix, vx[next], midY + offY, vz[next]).setColor(1.0f, 1.0f, 1.0f, 0.90f);

                    // Верхние рёбра ромба (к макушке)
                    lineBuf.addVertex(matrix, vx[k], midY + offY, vz[k]).setColor(r, g, bl, 0.95f);
                    lineBuf.addVertex(matrix, cx, maxY + offY, cz).setColor(1.0f, 1.0f, 1.0f, 0.95f);

                    // Нижние рёбра ромба (к ногам)
                    lineBuf.addVertex(matrix, vx[k], midY + offY, vz[k]).setColor(r, g, bl, 0.95f);
                    lineBuf.addVertex(matrix, cx, minY + offY, cz).setColor(r, g, bl, 0.75f);
                }
            }

            // 2. Две симметричные вращающиеся неоновые дуги вокруг ромба
            float arcRad = rad * 1.22f;
            int arcSegs = 16;
            double arcSpan = Math.toRadians(115.0);

            for (int arm = 0; !(arm >= 2); arm++) {
                double baseAng = -spin + arm * Math.PI;
                for (int i = 0; !(i >= arcSegs); i++) {
                    double t1 = (double) i / arcSegs;
                    double t2 = (double) (i + 1) / arcSegs;
                    double a1 = baseAng + (t1 - 0.5) * arcSpan;
                    double a2 = baseAng + (t2 - 0.5) * arcSpan;

                    // Плавный изгиб дуги по высоте (волна)
                    float y1 = midY + (float) Math.sin(t1 * Math.PI) * 0.28f;
                    float y2 = midY + (float) Math.sin(t2 * Math.PI) * 0.28f;

                    float alpha = (float) Math.sin(t1 * Math.PI) * 0.95f;
                    if (alpha > 0.05f) {
                        for (int pass = 0; !(pass >= 2); pass++) {
                            float offY = pass * 0.014f;
                            lineBuf.addVertex(matrix, cx + (float) Math.cos(a1) * arcRad, y1 + offY, cz + (float) Math.sin(a1) * arcRad)
                                    .setColor(r, g, bl, alpha);
                            lineBuf.addVertex(matrix, cx + (float) Math.cos(a2) * arcRad, y2 + offY, cz + (float) Math.sin(a2) * arcRad)
                                    .setColor(1.0f, 1.0f, 1.0f, alpha);
                        }
                    }
                }
            }

            hasLines = true;
        }

        if (hasLines) {
            MeshData ml = lineBuf.build();
            if (ml != null) BufferUploader.drawWithShader(ml);
        }

        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private boolean isRealPlayer(Player p) {
        if (p == null || p == mc.player || !p.isAlive() || p.isSpectator()) return false;
        if (p.getUUID().version() == 2) return false;
        return mc.getConnection() != null && mc.getConnection().getPlayerInfo(p.getUUID()) != null;
    }

    private float[] getPlayerColor(Player p) {
        if (p.hurtTime > 0) {
            return new float[]{1.0f, 0.18f, 0.25f}; // Красная вспышка при ударе
        }
        if (highlightInvis.getValue() && p.isInvisible()) {
            return new float[]{0.88f, 0.25f, 1.0f}; // Неоново-фиолетовый для невидимок
        }
        if (p.isAlliedTo(mc.player)) {
            return new float[]{0.20f, 1.0f, 0.45f}; // Зелёный для союзников
        }
        return new float[]{0.15f, 0.90f, 1.0f}; // Неоново-голубой для врагов
    }

    private AABB getInterpolatedBox(Player p, float partialTicks) {
        double ix = Mth.lerp(partialTicks, p.xOld, p.getX());
        double iy = Mth.lerp(partialTicks, p.yOld, p.getY());
        double iz = Mth.lerp(partialTicks, p.zOld, p.getZ());
        float hw = p.getBbWidth() * 0.5f;
        return new AABB(ix - hw, iy, iz - hw, ix + hw, iy + p.getBbHeight(), iz + hw);
    }

    private void drawFilledBox(BufferBuilder b, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float bl, float a) {
        b.addVertex(m, x1, y1, z1).setColor(r, g, bl, a); b.addVertex(m, x2, y1, z1).setColor(r, g, bl, a);
        b.addVertex(m, x2, y1, z2).setColor(r, g, bl, a); b.addVertex(m, x1, y1, z2).setColor(r, g, bl, a);

        b.addVertex(m, x1, y2, z1).setColor(r, g, bl, a); b.addVertex(m, x1, y2, z2).setColor(r, g, bl, a);
        b.addVertex(m, x2, y2, z2).setColor(r, g, bl, a); b.addVertex(m, x2, y2, z1).setColor(r, g, bl, a);

        b.addVertex(m, x1, y1, z1).setColor(r, g, bl, a); b.addVertex(m, x1, y2, z1).setColor(r, g, bl, a);
        b.addVertex(m, x2, y2, z1).setColor(r, g, bl, a); b.addVertex(m, x2, y1, z1).setColor(r, g, bl, a);

        b.addVertex(m, x1, y1, z2).setColor(r, g, bl, a); b.addVertex(m, x2, y1, z2).setColor(r, g, bl, a);
        b.addVertex(m, x2, y2, z2).setColor(r, g, bl, a); b.addVertex(m, x1, y2, z2).setColor(r, g, bl, a);

        b.addVertex(m, x1, y1, z1).setColor(r, g, bl, a); b.addVertex(m, x1, y1, z2).setColor(r, g, bl, a);
        b.addVertex(m, x1, y2, z2).setColor(r, g, bl, a); b.addVertex(m, x1, y2, z1).setColor(r, g, bl, a);

        b.addVertex(m, x2, y1, z1).setColor(r, g, bl, a); b.addVertex(m, x2, y2, z1).setColor(r, g, bl, a);
        b.addVertex(m, x2, y2, z2).setColor(r, g, bl, a); b.addVertex(m, x2, y1, z2).setColor(r, g, bl, a);
    }

    private void drawCornerBox(BufferBuilder b, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float bl, float a) {


        float lx = (x2 - x1) * 0.28f;
        float ly = (y2 - y1) * 0.22f;
        float lz = (z2 - z1) * 0.28f;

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
