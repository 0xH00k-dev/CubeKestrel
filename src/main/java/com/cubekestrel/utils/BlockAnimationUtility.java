package com.cubekestrel.utils;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Iterator;
import java.util.concurrent.ConcurrentLinkedQueue;

public class BlockAnimationUtility {

    private static final ConcurrentLinkedQueue<AnimBox> boxes = new ConcurrentLinkedQueue<>();
    private static final ConcurrentLinkedQueue<HitRing> rings = new ConcurrentLinkedQueue<>();

    public static void addBlockAnim(BlockPos pos) {
        long now = System.currentTimeMillis();
        // Анимация только на самом поставленном блоке (без соседних)
        boxes.add(new AnimBox(new AABB(pos), now, 580L,
                0.15f, 0.95f, 1.00f,
                0.90f, 0.25f, 1.00f,
                0.48, false, true));
    }

    public static void addAttackAnim(AABB targetBox) {
        long now = System.currentTimeMillis();
        boxes.add(new AnimBox(targetBox, now, 950L,
                1.00f, 0.60f, 0.15f,
                1.00f, 0.10f, 0.35f,
                0.22, false, true));

        Vec3 bottomCenter = new Vec3(
                (targetBox.minX + targetBox.maxX) * 0.5,
                targetBox.minY + 0.05,
                (targetBox.minZ + targetBox.maxZ) * 0.5
        );
        rings.add(new HitRing(bottomCenter, now, 950L, 1.0f, 0.30f, 0.35f));
    }

    public static void render(PoseStack poseStack, Vec3 camPos) {
        if (boxes.isEmpty() && rings.isEmpty()) return;

        long now = System.currentTimeMillis();

        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tesselator = Tesselator.getInstance();
        Matrix4f matrix = poseStack.last().pose();

        // 1. Объёмные светящиеся грани (QUADS)
        if (!boxes.isEmpty()) {
            BufferBuilder quadBuffer = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            boolean hasQuads = false;

            Iterator<AnimBox> itQ = boxes.iterator();
            while (itQ.hasNext()) {
                AnimBox ab = itQ.next();
                long elapsed = now - ab.startTime;
                if (0 > elapsed) continue; // Ждём задержку волны
                if (elapsed > ab.duration) {
                    itQ.remove();
                    continue;
                }
                if (!ab.filled) continue;

                float rawT = (float) elapsed / (float) ab.duration;
                float easeT = 1.0f - (float) Math.pow(1.0f - rawT, 3.0);
                float alpha = (float) Math.sin(rawT * Math.PI) * 0.32f;
                if (0.18f > rawT) alpha = (rawT / 0.18f) * 0.32f;

                float r = Mth.lerp(easeT, ab.r1, ab.r2);
                float g = Mth.lerp(easeT, ab.g1, ab.g2);
                float b = Mth.lerp(easeT, ab.b1, ab.b2);

                AABB box = getAnimatedAABB(ab, rawT, easeT);
                drawFilledBox(quadBuffer, matrix,
                        (float) box.minX, (float) box.minY, (float) box.minZ,
                        (float) box.maxX, (float) box.maxY, (float) box.maxZ,
                        r, g, b, alpha);
                hasQuads = true;
            }

            if (hasQuads) {
                MeshData meshQ = quadBuffer.build();
                if (meshQ != null) BufferUploader.drawWithShader(meshQ);
            }
        }

        // 2. Неоновые контуры + голографическое внутреннее ядро + кольца ударов
        BufferBuilder lineBuffer = tesselator.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        boolean hasLines = false;

        for (AnimBox ab : boxes) {
            long elapsed = now - ab.startTime;
            if (0 > elapsed || elapsed > ab.duration) continue;

            float rawT = (float) elapsed / (float) ab.duration;
            float easeT = 1.0f - (float) Math.pow(1.0f - rawT, 3.0);
            float alpha = (1.0f - rawT);

            // В самом начале вспышка ярче (ближе к белому неону)
            float flash = Math.max(0.0f, 1.0f - rawT * 4.5f);
            float r = Mth.clamp(Mth.lerp(easeT, ab.r1, ab.r2) + flash * 0.5f, 0.0f, 1.0f);
            float g = Mth.clamp(Mth.lerp(easeT, ab.g1, ab.g2) + flash * 0.5f, 0.0f, 1.0f);
            float b = Mth.clamp(Mth.lerp(easeT, ab.b1, ab.b2) + flash * 0.5f, 0.0f, 1.0f);

            AABB box = getAnimatedAABB(ab, rawT, easeT);
            drawWireBox(lineBuffer, matrix,
                    (float) box.minX, (float) box.minY, (float) box.minZ,
                    (float) box.maxX, (float) box.maxY, (float) box.maxZ,
                    r, g, b, alpha);

            // Двойной голографический внутренний куб для главного блока и ударов
            if (ab.doubleCore) {
                AABB inner = box.deflate(0.14 * (1.0 - rawT * 0.5));
                if (inner.maxX > inner.minX) {
                    drawWireBox(lineBuffer, matrix,
                            (float) inner.minX, (float) inner.minY, (float) inner.minZ,
                            (float) inner.maxX, (float) inner.maxY, (float) inner.maxZ,
                            1.0f, 1.0f, 1.0f, alpha * 0.65f);
                }
            }
            hasLines = true;
        }

        Iterator<HitRing> itR = rings.iterator();
        while (itR.hasNext()) {
            HitRing ring = itR.next();
            long elapsed = now - ring.startTime;
            if (elapsed > ring.duration) {
                itR.remove();
                continue;
            }

            float rawT = (float) elapsed / (float) ring.duration;
            float easeT = 1.0f - (float) Math.pow(1.0f - rawT, 3.0);
            float radius = 0.25f + easeT * 1.25f;
            float alpha = (1.0f - rawT) * 0.95f;
            float yOffset = easeT * 0.75f;

            int segments = 36;
            for (int i = 0; !(i >= segments); i++) {
                double a1 = (i * Math.PI * 2.0) / segments;
                double a2 = ((i + 1) * Math.PI * 2.0) / segments;

                float x1 = (float) (ring.center.x + Math.cos(a1) * radius);
                float z1 = (float) (ring.center.z + Math.sin(a1) * radius);
                float x2 = (float) (ring.center.x + Math.cos(a2) * radius);
                float z2 = (float) (ring.center.z + Math.sin(a2) * radius);
                float y = (float) (ring.center.y + yOffset);

                lineBuffer.addVertex(matrix, x1, y, z1).setColor(ring.r, ring.g, ring.b, alpha);
                lineBuffer.addVertex(matrix, x2, y, z2).setColor(ring.r, ring.g, ring.b, alpha);
            }
            hasLines = true;
        }

        if (hasLines) {
            MeshData meshL = lineBuffer.build();
            if (meshL != null) BufferUploader.drawWithShader(meshL);
        }

        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private static AABB getAnimatedAABB(AnimBox ab, float rawT, float easeT) {
        if (ab.doubleCore) {
            // Эффект 3D-печати: крышка опускается сверху вниз + лёгкое сужение краёв
            double topY = ab.box.maxY - (easeT * 0.85);
            double sideShrink = easeT * 0.12;
            return new AABB(
                    ab.box.minX + sideShrink, ab.box.minY, ab.box.minZ + sideShrink,
                    ab.box.maxX - sideShrink, Math.max(ab.box.minY + 0.05, topY), ab.box.maxZ - sideShrink
            );
        } else {
            // Соседние блоки: световая рамка плавно всплывает вверх и тает
            double liftY = easeT * 0.22;
            double shrink = easeT * 0.08;
            return ab.box.deflate(shrink).move(0.0, liftY, 0.0);
        }
    }

    private static void drawFilledBox(BufferBuilder b, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float bl, float a) {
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
    private static void drawWireBox(BufferBuilder b, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float bl, float a) {
        float lenX = (x2 - x1) * 0.28f;
        float lenY = (y2 - y1) * 0.28f;
        float lenZ = (z2 - z1) * 0.28f;

        addCorner(b, m, x1, y1, z1,  lenX,  lenY,  lenZ, r, g, bl, a);
        addCorner(b, m, x2, y1, z1, -lenX,  lenY,  lenZ, r, g, bl, a);
        addCorner(b, m, x2, y1, z2, -lenX,  lenY, -lenZ, r, g, bl, a);
        addCorner(b, m, x1, y1, z2,  lenX,  lenY, -lenZ, r, g, bl, a);

        addCorner(b, m, x1, y2, z1,  lenX, -lenY,  lenZ, r, g, bl, a);
        addCorner(b, m, x2, y2, z1, -lenX, -lenY,  lenZ, r, g, bl, a);
        addCorner(b, m, x2, y2, z2, -lenX, -lenY, -lenZ, r, g, bl, a);
        addCorner(b, m, x1, y2, z2,  lenX, -lenY, -lenZ, r, g, bl, a);

        float cx = (x1 + x2) * 0.5f;
        float cz = (z1 + z2) * 0.5f;
        float baseRad = (x2 - x1) * 0.68f;
        float height = (y2 - y1) * 1.25f;
        float spinOffset = (System.currentTimeMillis() % 1200L) / 1200.0f * (float) (Math.PI * 2.0);

        int steps = 28;
        for (int arm = 0; !(arm >= 2); arm++) {
            float armPhase = arm * (float) Math.PI + spinOffset;
            for (int i = 0; !(i >= steps); i++) {
                float t1 = (float) i / steps;
                float t2 = (float) (i + 1) / steps;

                float ang1 = t1 * (float) (Math.PI * 3.0) + armPhase;
                float ang2 = t2 * (float) (Math.PI * 3.0) + armPhase;

                float rad1 = baseRad * (1.0f - t1 * 0.75f);
                float rad2 = baseRad * (1.0f - t2 * 0.75f);

                float sx1 = cx + (float) Math.cos(ang1) * rad1;
                float sz1 = cz + (float) Math.sin(ang1) * rad1;
                float sy1 = y1 + t1 * height;

                float sx2 = cx + (float) Math.cos(ang2) * rad2;
                float sz2 = cz + (float) Math.sin(ang2) * rad2;
                float sy2 = y1 + t2 * height;

                float segAlpha = a * (1.0f - Math.abs(t1 - 0.45f) * 1.4f);
                if (segAlpha > 0.02f) {
                    b.addVertex(m, sx1, sy1, sz1).setColor(r, g, bl, segAlpha);
                    b.addVertex(m, sx2, sy2, sz2).setColor(1.0f, 1.0f, 1.0f, segAlpha);
                }
            }
        }
    }

    private static void addCorner(BufferBuilder b, Matrix4f m, float x, float y, float z, float dx, float dy, float dz, float r, float g, float bl, float a) {
        b.addVertex(m, x, y, z).setColor(r, g, bl, a); b.addVertex(m, x + dx, y, z).setColor(r, g, bl, a);
        b.addVertex(m, x, y, z).setColor(r, g, bl, a); b.addVertex(m, x, y + dy, z).setColor(r, g, bl, a);
        b.addVertex(m, x, y, z).setColor(r, g, bl, a); b.addVertex(m, x, y, z + dz).setColor(r, g, bl, a);
    }

private record AnimBox(AABB box, long startTime, long duration, float r1, float g1, float b1, float r2, float g2, float b2, double maxShrink, boolean filled, boolean doubleCore) {}
private record HitRing(Vec3 center, long startTime, long duration, float r, float g, float b) {}
}
