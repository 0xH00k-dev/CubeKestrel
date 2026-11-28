package com.cubekestrel.utils;

import com.cubekestrel.mixin.ILocalPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Оригинальный ротационный движок CubeKestrel.
 * Реализует гибридное сглаживание (Безье + Сигмоида + Инерция),
 * квантование по шагу мыши (GCD), естественные микро-паузы,
 * плавный возврат камеры, приоритеты модулей, MoveFix и серверный raycast для Scaffold.
 */
public class RotationManager {

    public enum Priority {
        LOW(10),
        NORMAL(20),
        HIGH(30),
        CRITICAL(40);

        public final int weight;

        Priority(int weight) {
            this.weight = weight;
        }
    }

    public static class AimRequest {
        public final float targetYaw;
        public final float targetPitch;
        public final float maxHorizontalSpeed;
        public final float maxVerticalSpeed;
        public final float resetThreshold;
        public final boolean moveFix;
        public final boolean pauseInContainers;
        public final boolean humanize;
        public final Runnable onTargetReached;

        public AimRequest(float targetYaw, float targetPitch,
                          float maxHorizontalSpeed, float maxVerticalSpeed,
                          float resetThreshold, boolean moveFix,
                          boolean pauseInContainers, boolean humanize,
                          Runnable onTargetReached) {
            this.targetYaw = Mth.wrapDegrees(targetYaw);
            this.targetPitch = Mth.clamp(targetPitch, -90.0f, 90.0f);
            this.maxHorizontalSpeed = Mth.clamp(maxHorizontalSpeed, 8.0f, 180.0f);
            this.maxVerticalSpeed = Mth.clamp(maxVerticalSpeed, 6.0f, 180.0f);
            this.resetThreshold = Math.max(0.8f, resetThreshold);
            this.moveFix = moveFix;
            this.pauseInContainers = pauseInContainers;
            this.humanize = humanize;
            this.onTargetReached = onTargetReached;
        }
    }

    private static final Minecraft mc = Minecraft.getInstance();

    private static AimRequest activeRequest = null;
    private static AimRequest fallbackRequest = null;
    private static int currentPriority = 0;
    private static int holdTicks = 0;

    private static Angle serverAngle = null;
    private static Angle prevServerAngle = null;
    private static Angle modelPrevAngle = null;
    private static Angle confirmedServerAngle = new Angle(0.0f, 0.0f);

    private static float lastStepYaw = 0.0f;
    private static float lastStepPitch = 0.0f;
    private static int microPauseTicks = 0;
    private static float microShiftYaw = 0.0f;
    private static float microShiftPitch = 0.0f;
    private static int microShiftTicks = 0;

    public static float fixRotation = Float.NaN;

    private static float backupClientYaw = 0.0f;
    private static float backupClientPitch = 0.0f;

    // --- Обратная совместимость со всеми модулями CubeKestrel ---

    public static void setRotation(Angle angle, boolean movefix) {
        if (angle == null) return;
        submit(new AimRequest(angle.getYaw(), angle.getPitch(), 78.0f, 44.0f, 2.0f, movefix, true, true, null), Priority.NORMAL, 1);
    }

    public static void setRotation(float targetYaw, float targetPitch, boolean movefix) {
        submit(new AimRequest(targetYaw, targetPitch, 78.0f, 44.0f, 2.0f, movefix, true, true, null), Priority.NORMAL, 1);
    }

    public static void setRotation(float targetYaw, float targetPitch, int ticks) {
        submit(new AimRequest(targetYaw, targetPitch, 78.0f, 44.0f, 2.0f, true, true, true, null), Priority.NORMAL, Math.max(1, ticks));
    }

    public static void submitScaffoldRotation(float targetYaw, float targetPitch, boolean fastTurn) {
        float hSpeed = fastTurn ? 140.0f : 92.0f;
        float vSpeed = fastTurn ? 115.0f : 75.0f;
        submit(new AimRequest(targetYaw, targetPitch, hSpeed, vSpeed, 2.5f, true, true, false, null), Priority.HIGH, 3);
    }

    public static void syncServerRotationNow(float targetYaw, float targetPitch) {
        if (mc.player == null || mc.getConnection() == null) return;
        float prevY = getServerYaw();
        float prevP = getServerPitch();
        float gcdYaw = applyGCD(Mth.wrapDegrees(targetYaw), prevY);
        float gcdPitch = Mth.clamp(applyGCD(targetPitch, prevP), -90.0f, 90.0f);

        Angle synced = new Angle(gcdYaw, gcdPitch);
        serverAngle = synced;
        prevServerAngle = synced;
        confirmedServerAngle = synced;
        fixRotation = gcdYaw;

        mc.getConnection().send(new ServerboundMovePlayerPacket.Rot(
                gcdYaw, gcdPitch, mc.player.onGround()
        ));
    }

    public static void submit(AimRequest request, Priority priority, int durationTicks) {
        if (mc.player == null || request == null) return;
        if (request.pauseInContainers && mc.screen != null) return;

        int weight = (priority != null) ? priority.weight : Priority.NORMAL.weight;
        if (activeRequest != null && weight < currentPriority) {
            return;
        }

        activeRequest = request;
        fallbackRequest = request;
        currentPriority = weight;
        holdTicks = Math.max(1, durationTicks);
    }

    private static boolean canStepRotation(AimRequest req) {
        if (mc.player == null || req == null) return false;
        if (req.pauseInContainers && mc.screen != null) return false;
        return true;
    }

    // --- Основной шаг обновления ротации (LocalPlayerMixin -> HEAD tick) ---

    public static void playerTick() {
        if (mc.player == null) {
            reset();
            return;
        }

        modelPrevAngle = serverAngle;
        Angle clientView = new Angle(mc.player.getYRot(), mc.player.getXRot());
        AimRequest req = (activeRequest != null) ? activeRequest : fallbackRequest;

        if (req == null) {
            serverAngle = null;
            prevServerAngle = null;
            lastStepYaw = 0.0f;
            lastStepPitch = 0.0f;
            fixRotation = Float.NaN;
            return;
        }

        if (canStepRotation(req)) {
            boolean returningToCamera = (activeRequest == null);
            Angle from = (serverAngle != null) ? serverAngle : clientView;

            float goalYaw = returningToCamera ? clientView.getYaw() : req.targetYaw;
            float goalPitch = returningToCamera ? clientView.getPitch() : req.targetPitch;

            if (!returningToCamera && req.humanize) {
                updateHumanization(from, goalYaw, goalPitch);
                goalYaw = Mth.wrapDegrees(goalYaw + microShiftYaw);
                goalPitch = Mth.clamp(goalPitch + microShiftPitch, -90.0f, 90.0f);
            } else {
                microPauseTicks = 0;
                microShiftTicks = 0;
                microShiftYaw = 0.0f;
                microShiftPitch = 0.0f;
            }

            Angle next = computeNextAngle(from, goalYaw, goalPitch, req, returningToCamera);

            float remYaw = Math.abs(Mth.wrapDegrees(clientView.getYaw() - next.getYaw()));
            float remPitch = Math.abs(clientView.getPitch() - next.getPitch());
            float distSq = remYaw * remYaw + remPitch * remPitch;

            if (returningToCamera && distSq <= req.resetThreshold * req.resetThreshold) {
                float normalizedClientYaw = mc.player.getYRot() + Mth.wrapDegrees(next.getYaw() - mc.player.getYRot());
                mc.player.setYRot(normalizedClientYaw);
                mc.player.yRotO = normalizedClientYaw;

                serverAngle = null;
                prevServerAngle = null;
                fallbackRequest = null;
                lastStepYaw = 0.0f;
                lastStepPitch = 0.0f;
                fixRotation = Float.NaN;
            } else {
                prevServerAngle = from;
                serverAngle = next;
                lastStepYaw = Mth.wrapDegrees(next.getYaw() - from.getYaw());
                lastStepPitch = next.getPitch() - from.getPitch();
                fixRotation = req.moveFix ? next.getYaw() : Float.NaN;

                if (!returningToCamera && req.onTargetReached != null) {
                    float errYaw = Math.abs(Mth.wrapDegrees(req.targetYaw - next.getYaw()));
                    float errPitch = Math.abs(req.targetPitch - next.getPitch());
                    if (errYaw <= 1.6f && errPitch <= 1.6f) {
                        req.onTargetReached.run();
                    }
                }
            }
        } else {
            fixRotation = Float.NaN;
        }

        if (activeRequest != null) {
            holdTicks--;
            if (holdTicks <= 0) {
                activeRequest = null;
                currentPriority = 0;
            }
        }
    }

    private static void updateHumanization(Angle from, float goalYaw, float goalPitch) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        float totalDiff = Math.abs(Mth.wrapDegrees(goalYaw - from.getYaw())) + Math.abs(goalPitch - from.getPitch());

        if (microPauseTicks > 0) {
            microPauseTicks--;
        } else if (totalDiff > 4.0f && totalDiff < 45.0f && rng.nextInt(100) < 3) {
            microPauseTicks = rng.nextInt(1, 3);
        }

        if (microShiftTicks > 0) {
            microShiftTicks--;
            microShiftYaw *= 0.65f;
            microShiftPitch *= 0.65f;
        } else if (totalDiff > 6.0f && rng.nextInt(100) < 3) {
            microShiftTicks = rng.nextInt(1, 4);
            microShiftYaw = (float) rng.nextDouble(-2.4, 2.4);

microShiftPitch = (float) rng.nextDouble(-1.1, 1.1);
} else {
microShiftYaw = 0.0f;
microShiftPitch = 0.0f;
}
}
private static Angle computeNextAngle(Angle from, float goalYaw, float goalPitch, AimRequest req, boolean returning) {
ThreadLocalRandom rng = ThreadLocalRandom.current();
if (!returning && req.humanize && microPauseTicks > 0) {
float tinyYaw = applyGCD(from.getYaw() + (float) rng.nextDouble(-0.08, 0.08), from.getYaw());
float tinyPitch = Mth.clamp(applyGCD(from.getPitch() + (float) rng.nextDouble(-0.05, 0.05), from.getPitch()), -90.0f, 90.0f);
return new Angle(tinyYaw, tinyPitch);
}
float deltaYaw = Mth.wrapDegrees(goalYaw - from.getYaw());
float deltaPitch = goalPitch - from.getPitch();
float absYaw = Math.abs(deltaYaw);
float absPitch = Math.abs(deltaPitch);
float speedScale = returning ? 0.68f : 1.0f;
float maxYaw = req.maxHorizontalSpeed * speedScale;
float maxPitch = req.maxVerticalSpeed * speedScale;
float stepYaw = computeAxisStep(deltaYaw, absYaw, lastStepYaw, maxYaw, req.humanize && !returning);
float stepPitch = computeAxisStep(deltaPitch, absPitch, lastStepPitch, maxPitch, req.humanize && !returning);
float rawYaw = from.getYaw() + stepYaw;
float rawPitch = Mth.clamp(from.getPitch() + stepPitch, -90.0f, 90.0f);
float quantizedYaw = applyGCD(rawYaw, from.getYaw());
float quantizedPitch = Mth.clamp(applyGCD(rawPitch, from.getPitch()), -90.0f, 90.0f);
return new Angle(quantizedYaw, quantizedPitch);
}
private static float computeAxisStep(float signedDelta, float absDelta, float prevStep, float maxSpeed, boolean humanize) {
if (absDelta < 0.001f) return 0.0f;
float norm = Mth.clamp(absDelta / 180.0f, 0.0f, 1.0f);
float profileFactor;
if (norm > 0.35f) {
float u = 1.0f - norm;
profileFactor = (1.0f - u) * (1.0f - u) * 0.12f + 2.0f * (1.0f - u) * u * 1.0f + u * u * 0.92f;
} else {
double sig = 1.0 / (1.0 + Math.exp(-9.5 * (norm - 0.14)));
profileFactor = (float) Mth.clamp(sig, 0.16, 1.0);
}
float desiredStep = Math.copySign(Math.min(absDelta, maxSpeed * profileFactor), signedDelta);
float maxAccel = Math.max(12.0f, maxSpeed * 0.42f);
float accel = Mth.clamp(desiredStep - prevStep, -maxAccel, maxAccel);
float blendedStep = prevStep + accel;
if (Math.abs(blendedStep) > absDelta) {
blendedStep = signedDelta;
}
if (humanize && absDelta > 1.2f) {
float jitter = (float) ThreadLocalRandom.current().nextDouble(-0.09, 0.09);
blendedStep += jitter;
}
return blendedStep;
}
// --- Подмена углов при отправке пакета движения на сервер ---
public static void rotating() {
if (mc.player == null) return;
if (serverAngle != null) {
backupClientYaw = mc.player.getYRot();
backupClientPitch = mc.player.getXRot();
mc.player.setYRot(serverAngle.getYaw());
mc.player.setXRot(serverAngle.getPitch());
confirmedServerAngle = serverAngle;
} else {
confirmedServerAngle = new Angle(mc.player.getYRot(), mc.player.getXRot());
}
}
public static void post() {
if (serverAngle != null && mc.player != null) {
mc.player.setYRot(backupClientYaw);
mc.player.setXRot(backupClientPitch);
}
}
// --- Инструменты расчёта углов и серверного Raycast для Scaffold / AutoBedDefense ---
public static Angle getAngleToVec(Vec3 targetVec) {
if (mc.player == null || targetVec == null) return new Angle(0.0f, 0.0f);
Vec3 eye = mc.player.getEyePosition();
double dx = targetVec.x - eye.x;
double dy = targetVec.y - eye.y;
double dz = targetVec.z - eye.z;
double distXZ = Math.sqrt(dx * dx + dz * dz);
float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
float pitch = (float) -(Mth.atan2(dy, distXZ) * Mth.RAD_TO_DEG);
return new Angle(Mth.wrapDegrees(yaw), Mth.clamp(pitch, -90.0f, 90.0f));
}
public static Vec3 getBlockFaceCenter(BlockPos pos, Direction face) {
return new Vec3(
pos.getX() + 0.5 + face.getStepX() * 0.5,
pos.getY() + 0.5 + face.getStepY() * 0.5,
pos.getZ() + 0.5 + face.getStepZ() * 0.5
);
}
public static Angle getAngleToBlockFace(BlockPos pos, Direction face) {
return getAngleToVec(getBlockFaceCenter(pos, face));
}
public static Vec3 getServerLookVector() {
float yawRad = getServerYaw() * Mth.DEG_TO_RAD;
float pitchRad = getServerPitch() * Mth.DEG_TO_RAD;
float cosPitch = Mth.cos(pitchRad);
return new Vec3(
-Mth.sin(yawRad) * cosPitch,
-Mth.sin(pitchRad),
Mth.cos(yawRad) * cosPitch
);
}
public static BlockHitResult raycastServer(double reach) {
if (mc.player == null || mc.level == null) return null;
Vec3 eye = mc.player.getEyePosition();
Vec3 end = eye.add(getServerLookVector().scale(reach));
HitResult result = mc.level.clip(new ClipContext(
eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player
));
return (result instanceof BlockHitResult bhr) ? bhr : null;
}
public static boolean isLookingAtBlockFace(BlockPos expectedBlock, Direction expectedFace, double reach) {
BlockHitResult hit = raycastServer(reach);
if (hit == null || hit.getType() != HitResult.Type.BLOCK) return false;
return hit.getBlockPos().equals(expectedBlock) && hit.getDirection() == expectedFace;
}
public static boolean isServerAngleCloseTo(float targetYaw, float targetPitch, float toleranceDeg) {
float yawDiff = Math.abs(Mth.wrapDegrees(targetYaw - getServerYaw()));
float pitchDiff = Math.abs(targetPitch - getServerPitch());
return yawDiff <= toleranceDeg && pitchDiff <= toleranceDeg;
}
// --- Коррекция движения (MoveFix) ---
public static boolean hasMoveFix() {
return serverAngle != null && Float.isFinite(fixRotation);
}
public static float resolveMovementYaw(float vanillaYaw) {
return hasMoveFix() ? fixRotation : vanillaYaw;
}
// --- Углы для F5-модели и утилиты ---
public static float getModelYaw(float partialTicks, float vanillaYaw) {
if (serverAngle == null && modelPrevAngle == null) return vanillaYaw;
float from = (modelPrevAngle != null) ? modelPrevAngle.getYaw() : vanillaYaw;
float to = (serverAngle != null) ? serverAngle.getYaw() : vanillaYaw;
return Mth.rotLerp(partialTicks, from, to);
}
public static float getModelPitch(float partialTicks, float vanillaPitch) {
if (serverAngle == null && modelPrevAngle == null) return vanillaPitch;
float from = (modelPrevAngle != null) ? modelPrevAngle.getPitch() : vanillaPitch;
float to = (serverAngle != null) ? serverAngle.getPitch() : vanillaPitch;
return Mth.lerp(partialTicks, from, to);
}
public static Angle getCurrentRotation() {
if (serverAngle != null) return serverAngle;
if (mc.player == null) return new Angle(0.0f, 0.0f);
ILocalPlayer acc = (ILocalPlayer) mc.player;
return new Angle(acc.getLastYaw(), acc.getLastPitch());
}
public static Angle getConfirmedServerRotation() {
return confirmedServerAngle;
}
public static double getGCD() {
double sens = (mc.options != null ? mc.options.sensitivity().get() : 0.5) * 0.6 + 0.2;
return sens * sens * sens * 8.0 * 0.15;
}
public static float applyGCD(float current, float prev) {
double delta = Mth.wrapDegrees(current - prev);
double gcd = getGCD();
if (gcd <= 0.0) return current;
long steps = Math.round(delta / gcd);
return Mth.wrapDegrees((float) (prev + steps * gcd));
}
public static boolean isRotating() {
return serverAngle != null;
}
public static float getServerYaw() {
return serverAngle != null ? serverAngle.getYaw() : (mc.player != null ? mc.player.getYRot() : 0.0f);
}
public static float getServerPitch() {
return serverAngle != null ? serverAngle.getPitch() : (mc.player != null ? mc.player.getXRot() : 0.0f);
}
public static void reset() {
activeRequest = null;
fallbackRequest = null;
currentPriority = 0;
holdTicks = 0;
serverAngle = null;
prevServerAngle = null;
modelPrevAngle = null;
lastStepYaw = 0.0f;
lastStepPitch = 0.0f;
microPauseTicks = 0;
microShiftTicks = 0;
microShiftYaw = 0.0f;
microShiftPitch = 0.0f;
fixRotation = Float.NaN;
}
public static void onPreSendPosition(LocalPlayer player) {
rotating();
}
public static void onPostSendPosition(LocalPlayer player) {
post();
}
}

