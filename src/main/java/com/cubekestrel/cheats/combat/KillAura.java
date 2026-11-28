package com.cubekestrel.cheats.combat;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import com.cubekestrel.utils.Angle;
import com.cubekestrel.utils.FriendManager;
import com.cubekestrel.utils.RotationManager;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.stream.StreamSupport;

public class KillAura extends CheatModule {

    private final NumberSetting attackRange = addSetting(
            new NumberSetting("Attack Range", 2.5, 4.0, 3.05, 0.05)
    );
    private final BooleanSetting targetPlayers = addSetting(
            new BooleanSetting("Players", true)
    );
    private final BooleanSetting ignoreInvisibles = addSetting(
            new BooleanSetting("Ignore Invisibles", true)
    );
    private final BooleanSetting targetMobs = addSetting(
            new BooleanSetting("Hostile Mobs", true)
    );
    private final BooleanSetting targetAnimals = addSetting(
            new BooleanSetting("Animals", false)
    );
    private final BooleanSetting onlyCriticals = addSetting(
            new BooleanSetting("Only Criticals", true)
    );
    private final BooleanSetting enableStrafe = addSetting(
            new BooleanSetting("Smart Strafe (PvP)", true)
    );
    private final NumberSetting strafeDistance = addSetting(
            new NumberSetting("Combat Distance", 1.8, 3.2, 2.9, 0.05)
    );
    private final BooleanSetting strafeJump = addSetting(
            new BooleanSetting("Jump for Crits", true)
    );
    private final BooleanSetting antiFall = addSetting(
            new BooleanSetting("Anti-Fall", true)
    );

    public static boolean STRAFE_ACTIVE = false;
    public static float STRAFE_FORWARD = 0.0f;
    public static float STRAFE_LEFT = 0.0f;
    public static boolean STRAFE_JUMP = false;

    private LivingEntity lockedTarget = null;
    private int strafeDirection = 1;
    private int switchCooldown = 0;
    private int wTapTicks = 0;
    private boolean keysPressedByAura = false;

    private static KillAura INSTANCE;
    private static boolean renderEventRegistered = false;
    private boolean hasAimTarget = false;
    private float goalYaw = 0.0f;
    private float goalPitch = 0.0f;
    private long lastFrameTime = 0L;

    public KillAura() {
        super("KillAura", "Combat aura with prediction and W-Tap", "Combat aura with hitbox prediction and W-Tap");
                setKey(87);
INSTANCE = this;
        if (!renderEventRegistered) {
            renderEventRegistered = true;
            WorldRenderEvents.START.register(context -> onRenderFrame());
        }
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.getConnection() == null) return;
        if (!mc.player.isAlive()) {
            lockedTarget = null;
            hasAimTarget = false;
            releaseStrafeKeys();
            return;
        }

        if (switchCooldown > 0) switchCooldown--;
        if (wTapTicks > 0) wTapTicks--;

        double maxSearchDist = enableStrafe.getValue()
                ? Math.max(attackRange.getValue(), strafeDistance.getValue() + 2.0)
                : attackRange.getValue() + 0.5;

        if (lockedTarget != null && !isValidTarget(lockedTarget, maxSearchDist + 1.0)) {
            lockedTarget = null;
        }

        if (lockedTarget == null) {
            lockedTarget = StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
                    .filter(e -> e instanceof LivingEntity)
                    .map(e -> (LivingEntity) e)
                    .filter(e -> isValidTarget(e, maxSearchDist))
                    .min(Comparator.comparingDouble(e -> getDistanceToHitbox(mc.player.getEyePosition(), e)))
                    .orElse(null);
        }

        if (lockedTarget == null) {
            hasAimTarget = false;
            releaseStrafeKeys();
            return;
        }

        // Упреждение по движению врага + наводка в ближайшую точку хитбокса на уровне груди
        Vec3 eyePos = mc.player.getEyePosition();
        Vec3 aimPoint = getBestAimPointOnHitbox(eyePos, lockedTarget);

        double dx = aimPoint.x - eyePos.x;
        double dy = aimPoint.y - eyePos.y;
        double dz = aimPoint.z - eyePos.z;
        double distXZ = Math.sqrt(dx * dx + dz * dz);

        float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
        float targetPitch = (float) -(Mth.atan2(dy, distXZ) * Mth.RAD_TO_DEG);

        float curYaw = mc.player.getYRot();
        float curPitch = mc.player.getXRot();

        // Быстрая и точная доводка с GCD
        float stepYaw = curYaw + Mth.wrapDegrees(targetYaw - curYaw) * 0.92f;
        float stepPitch = curPitch + (targetPitch - curPitch) * 0.92f;

        goalYaw = RotationManager.applyGCD(stepYaw, curYaw);
        goalPitch = Mth.clamp(RotationManager.applyGCD(stepPitch, curPitch), -90.0f, 90.0f);
        hasAimTarget = true;

        RotationManager.submit(
                new RotationManager.AimRequest(goalYaw, goalPitch, 180.0f, 180.0f, 2.5f, false, true, false, null),
                RotationManager.Priority.CRITICAL,
                2
        );

        double hitboxDist = getDistanceToHitbox(eyePos, lockedTarget);

        if (enableStrafe.getValue()) {
            performSmartPvpMovement(lockedTarget, hitboxDist);
        } else {
            releaseStrafeKeys();
        }

        float remainingYaw = Math.abs(Mth.wrapDegrees(targetYaw - goalYaw));
        if (hitboxDist <= attackRange.getValue() && remainingYaw <= 18.0f) {
            performAttack(lockedTarget);
        }
    }

    private Vec3 getBestAimPointOnHitbox(Vec3 eye, LivingEntity target) {
        Vec3 targetVel = target.getDeltaMovement();
        // Смещаем хитбокс на 0.65 тика вперёд по движению цели (компенсация пинга и движения)
        AABB box = target.getBoundingBox().move(targetVel.x * 0.65, 0.0, targetVel.z * 0.65);

        double cx = Mth.clamp(eye.x, box.minX + 0.08, box.maxX - 0.08);
        double cy = Mth.clamp(eye.y, box.minY + target.getBbHeight() * 0.35, box.maxY - 0.12);
        double cz = Mth.clamp(eye.z, box.minZ + 0.08, box.maxZ - 0.08);
        return new Vec3(cx, cy, cz);
    }

    private double getDistanceToHitbox(Vec3 eye, LivingEntity target) {
        AABB box = target.getBoundingBox();
        double cx = Mth.clamp(eye.x, box.minX, box.maxX);
        double cy = Mth.clamp(eye.y, box.minY, box.maxY);
        double cz = Mth.clamp(eye.z, box.minZ, box.maxZ);
        return eye.distanceTo(new Vec3(cx, cy, cz));
    }

    private void performSmartPvpMovement(LivingEntity target, double hitboxDist) {
        if (mc.options == null) return;

        if (antiFall.getValue() && isOnNarrowBridge()) {
            // На узком мосту не крутимся в стороны и не прыгаем — только прижимаем Shift на краю и бьём по центру
            boolean atEdge = isAtLedgeOverVoid();
            mc.options.keyShift.setDown(atEdge);
            mc.options.keyLeft.setDown(false);
            mc.options.keyRight.setDown(false);
            mc.options.keyJump.setDown(false);
            mc.options.keyUp.setDown(!atEdge && hitboxDist > 1.8);
            mc.options.keyDown.setDown(false);
            mc.options.keySprint.setDown(false);
            keysPressedByAura = true;
            return;
        }

        if (antiFall.getValue() && isAtLedgeOverVoid()) {
            releaseStrafeKeys();
            mc.options.keyShift.setDown(true);
            keysPressedByAura = true;
            return;
        }
        if (keysPressedByAura) {
            mc.options.keyShift.setDown(false);
        }

        if (mc.player.horizontalCollision && switchCooldown == 0) {
            strafeDirection = -strafeDirection;
            switchCooldown = 10;
        }

        double toTargetX = target.getX() - mc.player.getX();
        double toTargetZ = target.getZ() - mc.player.getZ();
        double centerDist = Math.sqrt(toTargetX * toTargetX + toTargetZ * toTargetZ);
        if (centerDist < 0.05) {
            releaseStrafeKeys();
            return;
        }

        float yawToTarget = (float) (Mth.atan2(toTargetZ, toTargetX) * Mth.RAD_TO_DEG) - 90.0f;
        float cooldown = mc.player.getAttackStrengthScale(0.5f);

        // Контроль дистанции:
        // 1. Если мы слишком близко (< 1.6 бл.) или удар на перезарядке (< 0.65) — чуть отходим, чтобы враг не перебил
        // 2. Если далеко (> strafeDistance) — поджимаем вперёд
        double desiredDist = (cooldown < 0.65f && hitboxDist < 2.3) ? 2.75 : strafeDistance.getValue();
        double distError = centerDist - desiredDist;
        float radialAngleOffset = (float) Mth.clamp(distError * 42.0, -75.0, 75.0);

        float desiredMoveYaw = yawToTarget + (90.0f - radialAngleOffset) * strafeDirection;

        if (antiFall.getValue() && isVoidAhead(desiredMoveYaw, 2.8) && switchCooldown == 0) {
            strafeDirection = -strafeDirection;
            switchCooldown = 10;
            desiredMoveYaw = yawToTarget + (90.0f - radialAngleOffset) * strafeDirection;
            if (isVoidAhead(desiredMoveYaw, 3.0)) {
                if (!isVoidAhead(yawToTarget, 2.6) && hitboxDist > 2.2) {
                    desiredMoveYaw = yawToTarget;
                } else {
                    releaseStrafeKeys();
                    mc.options.keyShift.setDown(true);
                    keysPressedByAura = true;
                    return;
                }
            }
        }

        float relAngle = Mth.wrapDegrees(desiredMoveYaw - mc.player.getYRot());
        float rad = relAngle * Mth.DEG_TO_RAD;

        float forward = Mth.cos(rad);
        float left = Mth.sin(rad);

        // W-Tap: на 1 тик после удара отпускаем W и спринт, чтобы следующий удар снова дал максимальный нокбэк
        boolean pressForward = forward > 0.30f && wTapTicks == 0;
        boolean fallingForCrit = !mc.player.onGround() && mc.player.fallDistance > 0.04f;

        mc.options.keyUp.setDown(pressForward);
        mc.options.keyDown.setDown(forward < -0.35f);
        mc.options.keyLeft.setDown(left > 0.30f);
        mc.options.keyRight.setDown(left < -0.30f);
        mc.options.keySprint.setDown(pressForward && !fallingForCrit);

        if (fallingForCrit && mc.player.isSprinting()) {
            mc.player.setSprinting(false);
        }

        // Прыгаем только когда заряд меча почти готов (>= 0.72), чтобы приземляться критом ровно к моменту удара


        boolean safeJump = !antiFall.getValue() || (
                !isVoidAhead(desiredMoveYaw, 3.6)
                && !isVoidAhead(yawToTarget, 3.4)
                && !isVoidAhead(mc.player.getYRot(), 3.2)
                && willJumpLandSafely(desiredMoveYaw)
        );
        boolean shouldJump = safeJump && strafeJump.getValue() && cooldown >= 0.72f
                && mc.player.onGround() && !mc.player.isInWater() && !(hitboxDist > attackRange.getValue() + 0.5);
        mc.options.keyJump.setDown(shouldJump);

        STRAFE_ACTIVE = true;
        keysPressedByAura = true;
    }

    private void performAttack(LivingEntity target) {
        if (mc.player == null || mc.gameMode == null) return;
        if (mc.player.isUsingItem()) return;

        if (!(mc.player.getAttackStrengthScale(0.5f) >= 0.90f)) {
            return;
        }

        boolean inAir = !mc.player.onGround() && !mc.player.isInWater() && !mc.player.onClimbable();
        if (onlyCriticals.getValue()) {
            if (!inAir || !(mc.player.fallDistance > 0.06f)) {
                return;
            }
        }

        if (inAir && mc.player.isSprinting()) {
            mc.player.setSprinting(false);
            if (mc.options != null) {
                mc.options.keySprint.setDown(false);
            mc.options.keyShift.setDown(false);
            }
        }

        mc.gameMode.attack(mc.player, target);
        mc.player.swing(InteractionHand.MAIN_HAND);

        wTapTicks = 1;
    }

        private boolean isOnNarrowBridge() {
        if (mc.player == null || mc.level == null) return false;
        float yawRad = mc.player.getYRot() * Mth.DEG_TO_RAD;
        double leftX = Mth.cos(yawRad) * 1.15;
        double leftZ = Mth.sin(yawRad) * 1.15;
        int startY = Mth.floor(mc.player.getY() - 0.1);

        boolean leftVoid = true;
        boolean rightVoid = true;

        for (int dy = 0; !(dy > 3); dy++) {
            BlockPos posL = BlockPos.containing(mc.player.getX() + leftX, startY - dy, mc.player.getZ() + leftZ);
            BlockState stL = mc.level.getBlockState(posL);
            if (!stL.isAir() && !stL.getCollisionShape(mc.level, posL).isEmpty()) {
                leftVoid = false;
            }

            BlockPos posR = BlockPos.containing(mc.player.getX() - leftX, startY - dy, mc.player.getZ() - leftZ);
            BlockState stR = mc.level.getBlockState(posR);
            if (!stR.isAir() && !stR.getCollisionShape(mc.level, posR).isEmpty()) {
                rightVoid = false;
            }
        }
        return leftVoid && rightVoid;
    }

    private boolean isAtLedgeOverVoid() {
        if (mc.player == null || mc.level == null || !mc.player.onGround()) return false;
        var shrunk = mc.player.getBoundingBox().inflate(-0.12, 0.0, -0.12).move(0.0, -0.35, 0.0);
        if (mc.level.getBlockCollisions(mc.player, shrunk).iterator().hasNext()) {
            return false;
        }
        int startY = Mth.floor(mc.player.getY() - 0.1);
        for (int dy = 1; !(dy > 3); dy++) {
            BlockPos pos = BlockPos.containing(mc.player.getX(), startY - dy, mc.player.getZ());
            BlockState st = mc.level.getBlockState(pos);
            if (!st.isAir() && !st.getCollisionShape(mc.level, pos).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private boolean willJumpLandSafely(float moveYaw) {
        if (mc.player == null || mc.level == null) return false;
        float rad = moveYaw * Mth.DEG_TO_RAD;
        double vx = mc.player.getDeltaMovement().x - Mth.sin(rad) * 0.22;
        double vz = mc.player.getDeltaMovement().z + Mth.cos(rad) * 0.22;
        double vy = 0.42;
        double x = mc.player.getX();
        double y = mc.player.getY();
        double z = mc.player.getZ();
        int minSafeY = Mth.floor(y) - 2;

        for (int t = 0; !(t > 20); t++) {
            x += vx;
            y += vy;
            z += vz;
            vx *= 0.91;
            vz *= 0.91;
            vy = (vy - 0.08) * 0.98;

            if (!(vy > 0.0)) {
                for (int checkY = Mth.floor(y); !(checkY < minSafeY); checkY--) {
                    BlockPos pos = BlockPos.containing(x, checkY, z);
                    BlockState st = mc.level.getBlockState(pos);
                    if (!st.isAir() && !st.getCollisionShape(mc.level, pos).isEmpty()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean isVoidAhead(float moveYaw, double maxDist) {
        if (mc.player == null || mc.level == null) return false;
        float rad = moveYaw * Mth.DEG_TO_RAD;
        double dirX = -Mth.sin(rad);
        double dirZ = Mth.cos(rad);
        int startY = Mth.floor(mc.player.getY() - 0.1);

        double[] steps = {1.0, Math.min(1.8, maxDist), maxDist};
        for (double dist : steps) {
            double checkX = mc.player.getX() + dirX * dist;
            double checkZ = mc.player.getZ() + dirZ * dist;
            boolean hasGround = false;

            for (int dy = 0; !(dy > 4); dy++) {
                BlockPos pos = BlockPos.containing(checkX, startY - dy, checkZ);
                BlockState st = mc.level.getBlockState(pos);
                if (!st.isAir() && !st.getCollisionShape(mc.level, pos).isEmpty()) {
                    hasGround = true;
                    break;
                }
            }
            if (!hasGround) {
                return true;
            }
        }
        return false;
    }

    private void releaseStrafeKeys() {
        STRAFE_ACTIVE = false;
        STRAFE_JUMP = false;
        if (keysPressedByAura && mc.options != null) {
            mc.options.keyUp.setDown(false);
            mc.options.keyDown.setDown(false);
            mc.options.keyLeft.setDown(false);
            mc.options.keyRight.setDown(false);
            mc.options.keyJump.setDown(false);
            mc.options.keySprint.setDown(false);
            mc.options.keyShift.setDown(false);
            keysPressedByAura = false;
        }
    }

    private boolean canSeeThroughWalls(LivingEntity entity) {
        if (mc.player == null || mc.level == null) return false;
        Vec3 eye = mc.player.getEyePosition();
        AABB box = entity.getBoundingBox();
        Vec3[] points = {
                box.getCenter(),
                new Vec3(entity.getX(), box.minY + entity.getBbHeight() * 0.85, entity.getZ()),
                new Vec3(entity.getX(), box.minY + entity.getBbHeight() * 0.25, entity.getZ())
        };
        for (Vec3 pt : points) {
            HitResult hit = mc.level.clip(new ClipContext(eye, pt, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() == HitResult.Type.MISS) {
                return true;
            }
        }
        return false;
    }

    private boolean isValidTarget(LivingEntity entity, double maxDist) {
        if (entity == mc.player) return false;
        if (FriendManager.isFriend(entity)) return false;
        if (ignoreInvisibles.getValue() && entity.isInvisible()) return false;
        if (!entity.isAlive() || entity.isRemoved()) return false;
        if (getDistanceToHitbox(mc.player.getEyePosition(), entity) > maxDist) return false;
        if (!canSeeThroughWalls(entity)) return false;

        if (entity instanceof Player) return targetPlayers.getValue();
        if (entity instanceof Monster) return targetMobs.getValue();
        if (entity instanceof Animal) return targetAnimals.getValue();
        return false;
    }

    @Override
    public void onDisable() {
        lockedTarget = null;
        hasAimTarget = false;
        wTapTicks = 0;
        releaseStrafeKeys();
        RotationManager.reset();
    }

    public static boolean isLockingCamera() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.hasAimTarget && INSTANCE.lockedTarget != null && INSTANCE.lockedTarget.isAlive();
    }

    private void onRenderFrame() {
        if (!isEnabled() || !hasAimTarget || lockedTarget == null || mc.player == null) {
            lastFrameTime = System.nanoTime();
            return;
        }

        long now = System.nanoTime();
        if (lastFrameTime == 0L) lastFrameTime = now;
        float dt = (now - lastFrameTime) / 1_000_000_000.0f;
        lastFrameTime = now;

        float alpha = 1.0f - (float) Math.exp(-dt * 28.0f);
        alpha = Mth.clamp(alpha, 0.05f, 1.0f);

        float curYaw = mc.player.getYRot();
        float curPitch = mc.player.getXRot();

        float smoothYaw = curYaw + Mth.wrapDegrees(goalYaw - curYaw) * alpha;
        float smoothPitch = Mth.clamp(curPitch + (goalPitch - curPitch) * alpha, -90.0f, 90.0f);

        mc.player.setYRot(smoothYaw);
        mc.player.setXRot(smoothPitch);
        mc.player.yRotO = smoothYaw;
        mc.player.xRotO = smoothPitch;
    }
}
