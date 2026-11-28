package com.cubekestrel.cheats.visual;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.cubekestrel.utils.BlockAnimationUtility;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Iterator;
import java.util.concurrent.ConcurrentLinkedQueue;

public class VisualEffects extends CheatModule {

    private static VisualEffects INSTANCE;

    private final BooleanSetting blockAnim = addSetting(new BooleanSetting("Анимация блоков", true));
    private final BooleanSetting hitAnim = addSetting(new BooleanSetting("Анимация ударов", true));
    private final BooleanSetting jumpCircles = addSetting(new BooleanSetting("Круги при прыжке", true));
    private final BooleanSetting playerTrail = addSetting(new BooleanSetting("Шлейф бега (Trail)", true));

    private static boolean eventRegistered = false;
    private final ConcurrentLinkedQueue<JumpCircle> circles = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<TrailPoint> trailPoints = new ConcurrentLinkedQueue<>();
    private boolean wasOnGround = true;
    private Vec3 lastSamplePos = null;

    public VisualEffects() {
        super("VisualEffects", "3D-эффекты ударов и движения", "3D combat & movement effects");
        INSTANCE = this;
        if (!eventRegistered) {
            eventRegistered = true;
            WorldRenderEvents.AFTER_TRANSLUCENT.register(this::onWorldRender);
        }
    }

    public static boolean isBlockAnimEnabled() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.blockAnim.getValue();
    }

    public static boolean isHitAnimEnabled() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.hitAnim.getValue();
    }

    @Override
    public void onEnable() {
        circles.clear();
        trailPoints.clear();
        wasOnGround = true;
        lastSamplePos = null;
    }

    @Override
    public void onTick() {
        if (!isEnabled() || mc.player == null || mc.level == null) return;

        long now = System.currentTimeMillis();
        boolean onGround = mc.player.onGround();

        if (jumpCircles.getValue() && wasOnGround && !onGround) {
            circles.add(new JumpCircle(mc.player.position().add(0.0, 0.03, 0.0), now));
        }
        wasOnGround = onGround;
    }

    private void onWorldRender(WorldRenderContext context) {
        if (!isEnabled() || context.matrixStack() == null || mc.player == null) return;

        long now = System.currentTimeMillis();
        float pt = context.tickCounter().getGameTimeDeltaPartialTick(true);

        // Записываем плавные точки шлейфа прямо по интерполированной позиции игрока (без тиковых ступенек)
        if (playerTrail.getValue()) {
            Vec3 interpPos = mc.player.getPosition(pt).add(0.0, 0.06, 0.0);
            if (lastSamplePos == null || interpPos.distanceToSqr(lastSamplePos) > 0.0025) {
                trailPoints.add(new TrailPoint(interpPos, now));
                lastSamplePos = interpPos;
            }
        } else {
            trailPoints.clear();
            lastSamplePos = null;
        }

        Vec3 camPos = context.camera().getPosition();
        BlockAnimationUtility.render(context.matrixStack(), camPos);

        if (circles.isEmpty() && trailPoints.isEmpty()) return;

        PoseStack poseStack = context.matrixStack();
        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tesselator = Tesselator.getInstance();
        Matrix4f matrix = poseStack.last().pose();

        // 1. Круги при прыжке (оставляем эталонный рендер)
        if (!circles.isEmpty()) {
            BufferBuilder quadBuf = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            boolean hasQuads = false;

            Iterator<JumpCircle> itQ = circles.iterator();
            while (itQ.hasNext()) {
                JumpCircle jc = itQ.next();
                long elapsed = now - jc.startTime;
                if (elapsed > 850L) {
                    itQ.remove();
                    continue;
                }

                float rawT = elapsed / 850.0f;
                float easeT = 1.0f - (float) Math.pow(1.0f - rawT, 3.0);
                float alpha = (1.0f - rawT) * 0.65f;

                float cx = (float) jc.pos.x;
                float baseY = (float) jc.pos.y + easeT * 0.08f;
                float cz = (float) jc.pos.z;

                float outerRad = 0.28f + easeT * 1.40f;
                float innerRad = Math.max(0.05f, outerRad - 0.18f);
                int segs = 48;

                for (int i = 0; !(i >= segs); i++) {
                    double a1 = (i * Math.PI * 2.0) / segs;
                    double a2 = ((i + 1) * Math.PI * 2.0) / segs;

                    float wave = (float) (Math.sin(a1 * 2.0 + rawT * 5.0) * 0.5 + 0.5);
                    float r = Mth.lerp(wave, 0.05f, 0.85f);
                    float g = Mth.lerp(wave, 0.90f, 0.25f);
                    float b = Mth.lerp(wave, 1.00f, 1.00f);

                    float ox1 = cx + (float) Math.cos(a1) * outerRad;
                    float oz1 = cz + (float) Math.sin(a1) * outerRad;
                    float ox2 = cx + (float) Math.cos(a2) * outerRad;
                    float oz2 = cz + (float) Math.sin(a2) * outerRad;

                    float ix1 = cx + (float) Math.cos(a1) * innerRad;
                    float iz1 = cz + (float) Math.sin(a1) * innerRad;
                    float ix2 = cx + (float) Math.cos(a2) * innerRad;
                    float iz2 = cz + (float) Math.sin(a2) * innerRad;

                    quadBuf.addVertex(matrix, ix1, baseY, iz1).setColor(r, g, b, 0.05f);
                    quadBuf.addVertex(matrix, ox1, baseY, oz1).setColor(r, g, b, alpha);
                    quadBuf.addVertex(matrix, ox2, baseY, oz2).setColor(r, g, b, alpha);
                    quadBuf.addVertex(matrix, ix2, baseY, iz2).setColor(r, g, b, 0.05f);
                }
                hasQuads = true;
            }

            if (hasQuads) {
                MeshData mq = quadBuf.build();
                if (mq != null) BufferUploader.drawWithShader(mq);
            }

            RenderSystem.lineWidth(3.2f);
            BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
            boolean hasLines = false;
            for (JumpCircle jc : circles) {
                long elapsed = now - jc.startTime;
                if (elapsed > 850L) continue;
                float rawT = elapsed / 850.0f;
                float easeT = 1.0f - (float) Math.pow(1.0f - rawT, 3.0);
                float alpha = (1.0f - rawT) * 0.95f;
                float cx = (float) jc.pos.x;
                float baseY = (float) jc.pos.y + easeT * 0.08f + 0.005f;
                float cz = (float) jc.pos.z;
                float outerRad = 0.28f + easeT * 1.40f;
                int segs = 48;
                for (int i = 0; !(i >= segs); i++) {
                    double a1 = (i * Math.PI * 2.0) / segs;
                    double a2 = ((i + 1) * Math.PI * 2.0) / segs;
                    float wave = (float) (Math.sin(a1 * 2.0 + rawT * 5.0) * 0.5 + 0.5);
                    float r = Mth.lerp(wave, 0.05f, 0.85f);
                    float g = Mth.lerp(wave, 0.90f, 0.25f);
                    float b = Mth.lerp(wave, 1.00f, 1.00f);
                    buffer.addVertex(matrix, cx + (float) Math.cos(a1) * outerRad, baseY, cz + (float) Math.sin(a1) * outerRad).setColor(r, g, b, alpha);
                    buffer.addVertex(matrix, cx + (float) Math.cos(a2) * outerRad, baseY, cz + (float) Math.sin(a2) * outerRad).setColor(r, g, b, alpha);
                }
                hasLines = true;
            }
            if (hasLines) {
                MeshData ml = buffer.build();
                if (ml != null) BufferUploader.drawWithShader(ml);
            }
        }

        // 2. Широкая объёмная неоновая лента-шлейф (толстая дорожка под ногами + светящаяся волна вверх)
        trailPoints.removeIf(tp -> (now - tp.time) > 750L);
        if (trailPoints.size() > 1) {
            BufferBuilder trailQuads = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            TrailPoint prev = null;
            int idx = 0;

            float prevPx = 0.0f, prevPz = 0.0f;
            boolean hasPrevPerp = false;

            for (TrailPoint cur : trailPoints) {
                if (prev != null) {
                    float age1 = Mth.clamp((now - prev.time) / 750.0f, 0.0f, 1.0f);
                    float age2 = Mth.clamp((now - cur.time) / 750.0f, 0.0f, 1.0f);

                    float fade1 = (float) Math.pow(1.0f - age1, 1.35);
                    float fade2 = (float) Math.pow(1.0f - age2, 1.35);

                    float wave1 = (float) (Math.sin(idx * 0.20 - now * 0.008) * 0.5 + 0.5);
                    float wave2 = (float) (Math.sin((idx + 1) * 0.20 - now * 0.008) * 0.5 + 0.5);

                    float r1 = Mth.lerp(wave1, 0.05f, 0.85f), g1 = Mth.lerp(wave1, 0.90f, 0.25f), b1 = 1.0f;
                    float r2 = Mth.lerp(wave2, 0.05f, 0.85f), g2 = Mth.lerp(wave2, 0.90f, 0.25f), b2 = 1.0f;

                    double dx = cur.pos.x - prev.pos.x;
                    double dz = cur.pos.z - prev.pos.z;
                    double len = Math.sqrt(dx * dx + dz * dz);
                    float nx = len > 0.0001 ? (float) (-dz / len) : 1.0f;
                    float nz = len > 0.0001 ? (float) (dx / len) : 0.0f;

                    if (!hasPrevPerp) {
                        prevPx = nx;
                        prevPz = nz;
                        hasPrevPerp = true;
                    }

                    // Широкая дорожка по земле (полная ширина ~0.48 блока)
                    float w1 = 0.24f * (0.25f + 0.75f * fade1);
                    float w2 = 0.24f * (0.25f + 0.75f * fade2);

                    float x1 = (float) prev.pos.x, y1 = (float) prev.pos.y, z1 = (float) prev.pos.z;
                    float x2 = (float) cur.pos.x,  y2 = (float) cur.pos.y,  z2 = (float) cur.pos.z;

                    // Левая половина широкой ленты
                    trailQuads.addVertex(matrix, x1, y1, z1).setColor(r1, g1, b1, fade1 * 0.85f);
                    trailQuads.addVertex(matrix, x1 + prevPx * w1, y1, z1 + prevPz * w1).setColor(r1, g1, b1, 0.08f);
                    trailQuads.addVertex(matrix, x2 + nx * w2, y2, z2 + nz * w2).setColor(r2, g2, b2, 0.08f);
                    trailQuads.addVertex(matrix, x2, y2, z2).setColor(r2, g2, b2, fade2 * 0.85f);

                    // Правая половина широкой ленты
                    trailQuads.addVertex(matrix, x1 - prevPx * w1, y1, z1 - prevPz * w1).setColor(r1, g1, b1, 0.08f);
                    trailQuads.addVertex(matrix, x1, y1, z1).setColor(r1, g1, b1, fade1 * 0.85f);
                    trailQuads.addVertex(matrix, x2, y2, z2).setColor(r2, g2, b2, fade2 * 0.85f);
                    trailQuads.addVertex(matrix, x2 - nx * w2, y2, z2 - nz * w2).setColor(r2, g2, b2, 0.08f);

                    // Высокая полупрозрачная неоновая волна вверх (0.72 блока)
                    float h1 = 0.72f * (0.30f + 0.70f * fade1);
                    float h2 = 0.72f * (0.30f + 0.70f * fade2);
                    trailQuads.addVertex(matrix, x1, y1, z1).setColor(r1, g1, b1, fade1 * 0.65f);
                    trailQuads.addVertex(matrix, x1, y1 + h1, z1).setColor(r1, g1, b1, 0.0f);
                    trailQuads.addVertex(matrix, x2, y2 + h2, z2).setColor(r2, g2, b2, 0.0f);
                    trailQuads.addVertex(matrix, x2, y2, z2).setColor(r2, g2, b2, fade2 * 0.65f);

                    prevPx = nx;
                    prevPz = nz;
                }
                prev = cur;
                idx++;
            }

            MeshData tqMesh = trailQuads.build();
            if (tqMesh != null) BufferUploader.drawWithShader(tqMesh);
        }

        poseStack.popPose();
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static class JumpCircle {
        final Vec3 pos;
        final long startTime;

        JumpCircle(Vec3 pos, long startTime) {
            this.pos = pos;
            this.startTime = startTime;
        }
    }

    private static class TrailPoint {
        final Vec3 pos;
        final long time;

        TrailPoint(Vec3 pos, long time) {
            this.pos = pos;
            this.time = time;
        }
    }
}
