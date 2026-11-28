package com.cubekestrel.cheats.combat;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import com.cubekestrel.cheats.render.Trajectories;
import com.cubekestrel.utils.FriendManager;
import com.cubekestrel.utils.RotationManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Comparator;
import java.util.stream.StreamSupport;

public class BowAimbot extends CheatModule {

    private final NumberSetting range = addSetting(new NumberSetting("Дистанция", 10.0, 150.0, 60.0, 5.0));
    private final NumberSetting fov = addSetting(new NumberSetting("Зона захвата (FOV)", 1.0, 360.0, 181.0, 5.0));
    private final NumberSetting smoothness = addSetting(new NumberSetting("Плавность", 0.05, 1.0, 0.35, 0.05));
    private final BooleanSetting targetPlayers = addSetting(new BooleanSetting("Игроки", true));
    private final BooleanSetting targetMobs = addSetting(new BooleanSetting("Мобы", true));
    private final BooleanSetting targetAnimals = addSetting(new BooleanSetting("Животные", false));
    private final BooleanSetting predictMovement = addSetting(new BooleanSetting("Упреждение", true));

    private static boolean eventsRegistered = false;

    private LivingEntity target = null;
    private Vec3 predictedAimPos = null;
    private float goalYaw = 0.0f;
    private float goalPitch = 0.0f;
    private boolean isAiming = false;
    private long lastFrameNs = 0L;

    public BowAimbot() {
        super("BowAimbot", "Умный аим для лука и арбалета", "Smart bow & crossbow aimbot");
        if (!eventsRegistered) {
            eventsRegistered = true;
            WorldRenderEvents.START.register(ctx -> onRenderFrame());
            WorldRenderEvents.AFTER_TRANSLUCENT.register(this::onWorldRender);
        }
    }

    @Override
    public void onTick() {
        if (!isEnabled() || mc.player == null || mc.level == null) {
            resetState();
            return;
        }

        ItemStack useStack = mc.player.getUseItem();
        Item useItem = useStack.getItem();
        boolean usingBow = mc.player.isUsingItem() && useItem instanceof BowItem;
        boolean usingCrossbow = mc.player.isUsingItem() && useItem instanceof CrossbowItem;

        // Также поддерживаем заряженный арбалет в руке перед выстрелом
        ItemStack mainHand = mc.player.getMainHandItem();
        boolean holdingChargedCrossbow = mainHand.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(mainHand);

        if (!usingBow && !usingCrossbow && !holdingChargedCrossbow) {
            resetState();
            return;
        }

        float power = 1.0f;
        if (usingBow) {
            int useDuration = useStack.getUseDuration(mc.player) - mc.player.getUseItemRemainingTicks();
            power = Math.max(0.35f, BowItem.getPowerForTime(useDuration));
        }

        target = StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
                .filter(e -> e instanceof LivingEntity)
                .map(e -> (LivingEntity) e)
                .filter(e -> e != mc.player && e.isAlive() && !e.isSpectator())
                .filter(e -> !(mc.player.distanceTo(e) > range.getValue()))
                .filter(e -> !FriendManager.isFriend(e))
                .filter(e -> {
                    if (e instanceof Player) return targetPlayers.getValue();
                    if (e instanceof Monster) return targetMobs.getValue();
                    if (e instanceof Animal) return targetAnimals.getValue();
                    return false;
                })
                .filter(e -> isInFov(e, (float) fov.getValue()))
                .min(Comparator.comparingDouble(e -> mc.player.distanceToSqr(e)))
                .orElse(null);

        if (target == null) {
            resetState();
            return;
        }

        Vec3 eyePos = mc.player.getEyePosition();
        Vec3 targetPos = target.getBoundingBox().getCenter();

        if (predictMovement.getValue()) {
            double dist = eyePos.distanceTo(targetPos);
            double flightTicks = dist / Math.max(power * 3.0, 0.5);
            Vec3 vel = target.getDeltaMovement();
            targetPos = targetPos.add(vel.x * flightTicks, target.onGround() ? 0.0 : vel.y * flightTicks, vel.z * flightTicks);
        }
        predictedAimPos = targetPos;

        double dx = targetPos.x - eyePos.x;
        double dy = targetPos.y - eyePos.y;
        double dz = targetPos.z - eyePos.z;
        double horizDist = Math.sqrt(dx * dx + dz * dz);

        double v2 = (power * 3.0) * (power * 3.0);
        double v4 = v2 * v2;
        double gravity = 0.05;
        double discriminant = v4 - gravity * (gravity * horizDist * horizDist + 2.0 * dy * v2);

        if (discriminant >= 0.0) {
            double root = Math.sqrt(discriminant);
            double angleRad = Math.atan((v2 - root) / (gravity * horizDist));
            goalPitch = (float) -Math.toDegrees(angleRad);
        } else {
            goalPitch = (float) -Math.toDegrees(Math.atan2(dy, horizDist));
        }
        goalYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);

        if (!isArrowTrajectoryClear(eyePos, target, targetPos, goalYaw, goalPitch, power)) {
            resetState();
            return;
        }
        isAiming = true;
    }

    private boolean isArrowTrajectoryClear(Vec3 startPos, LivingEntity targetEnt, Vec3 aimPos, float yawDeg, float pitchDeg, float power) {
        if (mc.level == null || mc.player == null) return false;

        float yawRad = (float) Math.toRadians(yawDeg);
        float pitchRad = (float) Math.toRadians(pitchDeg);

        double vx = -Math.sin(yawRad) * Math.cos(pitchRad);
        double vy = -Math.sin(pitchRad);
        double vz = Math.cos(yawRad) * Math.cos(pitchRad);

        double speed = power * 3.0;
        Vec3 vel = new Vec3(vx, vy, vz).normalize().scale(speed);
        Vec3 pos = startPos;

        Vec3 offset = aimPos.subtract(targetEnt.getBoundingBox().getCenter());
        AABB targetBox = targetEnt.getBoundingBox().move(offset).inflate(0.35);

        for (int tick = 0; tick < 95; tick++) {
            Vec3 nextPos = pos.add(vel);

            if (targetBox.contains(nextPos) || targetBox.clip(pos, nextPos).isPresent()) {
                return true;
            }

            HitResult blockHit = mc.level.clip(new ClipContext(
                    pos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player
            ));
            if (blockHit.getType() == HitResult.Type.BLOCK) {
                return false;
            }

            pos = nextPos;
            vel = vel.scale(0.99).add(0.0, -0.05, 0.0);
            if (pos.y < mc.level.getMinBuildHeight()) break;
        }
        return false;
    }

    private void onRenderFrame() {
        if (!isEnabled() || !isAiming || target == null || !target.isAlive() || mc.player == null) {
            lastFrameNs = System.nanoTime();
            return;
        }

        long now = System.nanoTime();
        if (lastFrameNs == 0L) lastFrameNs = now;
        float dt = Mth.clamp((now - lastFrameNs) / 1_000_000_000.0f, 0.001f, 0.05f);
        lastFrameNs = now;

        float speed = (float) Mth.clamp(smoothness.getValue() * 35.0, 3.0, 35.0);
        float alpha = 1.0f - (float) Math.exp(-dt * speed);

        float curYaw = mc.player.getYRot();
        float curPitch = mc.player.getXRot();

        float nextYaw = RotationManager.applyGCD(curYaw + Mth.wrapDegrees(goalYaw - curYaw) * alpha, curYaw);
        float nextPitch = Mth.clamp(RotationManager.applyGCD(curPitch + (goalPitch - curPitch) * alpha, curPitch), -90.0f, 90.0f);

        mc.player.setYRot(nextYaw);
        mc.player.setXRot(nextPitch);
        mc.player.yRotO = nextYaw;
        mc.player.xRotO = nextPitch;
    }

    private void onWorldRender(WorldRenderContext context) {
        if (!isEnabled() || !isAiming || target == null || predictedAimPos == null || mc.player == null) return;
        PoseStack poseStack = context.matrixStack();
        if (poseStack == null) return;

        Vec3 camPos = context.camera().getPosition();
        float pt = context.tickCounter().getGameTimeDeltaPartialTick(true);
        float spin = (System.currentTimeMillis() % 2000L) / 2000.0f * (float) (Math.PI * 2.0);

        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tesselator = Tesselator.getInstance();
        Matrix4f matrix = poseStack.last().pose();

        Vec3 entCenter = target.getPosition(pt).add(0.0, target.getBbHeight() * 0.5, 0.0);
        AABB box = target.getBoundingBox();
        float rad = (float) ((box.maxX - box.minX) * 0.85);

        float x1 = (float) entCenter.x, y1 = (float) entCenter.y, z1 = (float) entCenter.z;
        float x2 = (float) predictedAimPos.x, y2 = (float) predictedAimPos.y, z2 = (float) predictedAimPos.z;

        if (predictMovement.getValue() && !Trajectories.isTrajectoriesActive()) {
            BufferBuilder quadBuf = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            float halfH = 0.024f;

            quadBuf.addVertex(matrix, x1, y1 - halfH, z1).setColor(0.10f, 0.95f, 1.00f, 0.08f);
            quadBuf.addVertex(matrix, x1, y1 + halfH, z1).setColor(0.10f, 0.95f, 1.00f, 0.48f);
            quadBuf.addVertex(matrix, x2, y2 + halfH, z2).setColor(0.85f, 0.25f, 1.00f, 0.58f);
            quadBuf.addVertex(matrix, x2, y2 - halfH, z2).setColor(0.85f, 0.25f, 1.00f, 0.08f);

            float aimRad = 0.24f;
            for (int i = 0; !(i >= 24); i++) {
                double a1 = -spin + (i * Math.PI * 2.0) / 24.0;
                double a2 = -spin + ((i + 1) * Math.PI * 2.0) / 24.0;
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float c2 = (float) Math.cos(a2), s2 = (float) Math.sin(a2);

                quadBuf.addVertex(matrix, x2, y2, z2).setColor(0.85f, 0.25f, 1.00f, 0.65f);
                quadBuf.addVertex(matrix, x2 + c1 * aimRad, y2, z2 + s1 * aimRad).setColor(0.10f, 0.95f, 1.00f, 0.15f);
                quadBuf.addVertex(matrix, x2 + c2 * aimRad, y2, z2 + s2 * aimRad).setColor(0.10f, 0.95f, 1.00f, 0.15f);
                quadBuf.addVertex(matrix, x2, y2, z2).setColor(0.85f, 0.25f, 1.00f, 0.65f);
            }

            MeshData qMesh = quadBuf.build();
            if (qMesh != null) BufferUploader.drawWithShader(qMesh);
        }



BufferBuilder lineBuf = tesselator.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
for (int i = 0; !(i >= 32); i++) {
double a1 = spin + (i * Math.PI * 2.0) / 32.0;
double a2 = spin + ((i + 1) * Math.PI * 2.0) / 32.0;
for (int layer = 0; !(layer >= 2); layer++) {
float offY = (layer - 0.5f) * 0.02f;
float rL = rad + layer * 0.015f;
lineBuf.addVertex(matrix, (float) (entCenter.x + Math.cos(a1) * rL), (float) entCenter.y + offY, (float) (entCenter.z + Math.sin(a1) * rL))
.setColor(1.0f, 0.25f, 0.45f, 0.95f);
lineBuf.addVertex(matrix, (float) (entCenter.x + Math.cos(a2) * rL), (float) entCenter.y + offY, (float) (entCenter.z + Math.sin(a2) * rL))
.setColor(0.20f, 0.95f, 1.00f, 0.95f);
}
}
if (predictMovement.getValue() && !Trajectories.isTrajectoriesActive()) {
lineBuf.addVertex(matrix, x1, y1, z1).setColor(0.20f, 0.95f, 1.00f, 0.95f);
lineBuf.addVertex(matrix, x2, y2, z2).setColor(1.0f, 1.0f, 1.0f, 0.98f);
float aimRad = 0.24f;
for (int i = 0; !(i >= 24); i++) {
double a1 = -spin + (i * Math.PI * 2.0) / 24.0;
double a2 = -spin + ((i + 1) * Math.PI * 2.0) / 24.0;
lineBuf.addVertex(matrix, x2 + (float) Math.cos(a1) * aimRad, y2, z2 + (float) Math.sin(a1) * aimRad).setColor(1.0f, 1.0f, 1.0f, 0.95f);
lineBuf.addVertex(matrix, x2 + (float) Math.cos(a2) * aimRad, y2, z2 + (float) Math.sin(a2) * aimRad).setColor(1.0f, 1.0f, 1.0f, 0.95f);
}
}
MeshData mesh = lineBuf.build();
if (mesh != null) BufferUploader.drawWithShader(mesh);
RenderSystem.enableDepthTest();
RenderSystem.enableCull();
RenderSystem.disableBlend();
poseStack.popPose();
}
private boolean isInFov(LivingEntity entity, float fovDegrees) {
Vec3 eyePos = mc.player.getEyePosition();
Vec3 lookVec = mc.player.getViewVector(1.0f);
Vec3 vecToEntity = entity.getEyePosition().subtract(eyePos).normalize();
double dot = lookVec.x * vecToEntity.x + lookVec.y * vecToEntity.y + lookVec.z * vecToEntity.z;
dot = Math.max(-1.0, Math.min(1.0, dot));
double angleRad = Math.acos(dot);
return !(angleRad > Math.toRadians(fovDegrees / 2.0));
}
private void resetState() {
isAiming = false;
target = null;
predictedAimPos = null;
}
@Override
public void onDisable() {
resetState();
}
}
