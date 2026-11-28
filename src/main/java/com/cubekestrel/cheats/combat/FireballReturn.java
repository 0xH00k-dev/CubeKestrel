package com.cubekestrel.cheats.combat;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import com.cubekestrel.mixin.IMinecraft;
import com.cubekestrel.utils.Angle;
import com.cubekestrel.utils.FriendManager;
import com.cubekestrel.utils.RotationManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Fireball;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class FireballReturn extends CheatModule {

    private static FireballReturn INSTANCE;

    private final NumberSetting hitRange = addSetting(new NumberSetting("Радиус удара", 3.0, 5.5, 4.5, 0.1));
    private final NumberSetting detectRange = addSetting(new NumberSetting("Радиус наводки (заранее)", 5.0, 14.0, 9.5, 0.5));
    private final BooleanSetting deflectBackwards = addSetting(new BooleanSetting("Отбивать задом (360°)", true));
    private final BooleanSetting deflectFriendIfDanger = addSetting(new BooleanSetting("Отбивать шар друга (в сторону)", true));
    private final BooleanSetting antiFallSafe = addSetting(new BooleanSetting("Сейв от падения (тихо)", true));
    private final BooleanSetting aimAtEnemy = addSetting(new BooleanSetting("Наводить обратно во врага", true));
    private final BooleanSetting ignoreOwn = addSetting(new BooleanSetting("Не бить свои шары", true));

    private int hitCooldown = 0;
    private Fireball pendingFireball = null;
    private Vec3 pendingAimPoint = null;
    private int antiFallTicks = 0;
    private boolean shiftHeldByMod = false;

    public FireballReturn() {
        super("FireballReturn", "Невидимое авто-отбивание фаерболов самой игрой (360°)", "Invisible native fireball deflector");
        INSTANCE = this;
    }

    public static void onPreTick() {
        if (INSTANCE != null && INSTANCE.isEnabled()) {
            INSTANCE.handlePreTick();
        }
    }

    public static void onNativeUseTick() {
        if (INSTANCE != null && INSTANCE.isEnabled()) {
            INSTANCE.handleNativeUseTick();
        }
    }

    @Override
    public void onEnable() {
        hitCooldown = 0;
        pendingFireball = null;
        pendingAimPoint = null;
        antiFallTicks = 0;
        releaseShift();
    }

    @Override
    public void onDisable() {
        hitCooldown = 0;
        pendingFireball = null;
        pendingAimPoint = null;
        antiFallTicks = 0;
        releaseShift();
        RotationManager.reset();
    }

    @Override
    public void onTick() {
        handlePreTick();
        handleNativeUseTick();
    }

    private void handlePreTick() {
        pendingFireball = null;
        pendingAimPoint = null;

        if (mc.player == null || mc.level == null || mc.gameMode == null) return;

        if (hitCooldown > 0) {
            hitCooldown--;
        }

        // Тихая серверная стабилизация взгляда к опоре и Shift на краю после взрыва (визуальная камера не трогается)
        if (antiFallTicks > 0) {
            antiFallTicks--;
            if (antiFallSafe.getValue()) {
                submitSilentSafeGroundAim();
                if (mc.options != null && isNearLedgeOrAir()) {
                    mc.options.keyShift.setDown(true);
                    shiftHeldByMod = true;
                }
            }
            if (antiFallTicks == 0) {
                releaseShift();
            }
        }

        double maxDetect = Math.max(detectRange.getValue(), hitRange.getValue());
        double maxDetectSq = maxDetect * maxDetect;
        Vec3 eye = mc.player.getEyePosition();

        Fireball bestBall = null;
        boolean bestFromFriend = false;
        double bestScore = Double.MAX_VALUE;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Fireball fb) || !fb.isAlive()) continue;

            Entity owner = fb.getOwner();
            if (ignoreOwn.getValue() && owner == mc.player) continue;

            boolean isFriendOwner = false;
            if (owner instanceof Player ownerPlayer) {
                isFriendOwner = FriendManager.isFriend(ownerPlayer.getName().getString());
            }

            if (isFriendOwner && !deflectFriendIfDanger.getValue()) {
                continue;
            }

            Vec3 center = fb.getBoundingBox().getCenter();
            double distSq = eye.distanceToSqr(center);
            if (distSq > maxDetectSq) continue;

            if (!deflectBackwards.getValue() && !isInFrontOfPlayer(center)) {
                continue;
            }

            if (isFriendOwner) {
                if (!isDirectThreatToPlayer(fb)) continue;
            } else {
                if (!isFireballThreatening(fb)) continue;
            }

            if (distSq < bestScore) {
                bestScore = distSq;
                bestBall = fb;
                bestFromFriend = isFriendOwner;
            }
        }

        if (bestBall == null) {
            return;
        }

        Vec3 aimPoint = bestFromFriend
                ? computeSafeDeflectFromFriend(bestBall)
                : computePredictiveAimPoint(bestBall);

        Angle targetAngle = RotationManager.getAngleToVec(aimPoint);

        // Передаём угол ТОЛЬКО в RotationManager — камера игрока от 1-го лица остаётся полностью неподвижной
        RotationManager.submit(
                new RotationManager.AimRequest(
                        targetAngle.getYaw(),
                        targetAngle.getPitch(),
                        180.0f,
                        180.0f,
                        2.5f,
                        false,
                        true,
                        false,
                        null
                ),
                RotationManager.Priority.CRITICAL,
                3
        );

        double hitDistSq = eye.distanceToSqr(aimPoint);
        double maxHit = hitRange.getValue();
        if (hitCooldown == 0 && hitDistSq <= maxHit * maxHit) {
            pendingFireball = bestBall;
            pendingAimPoint = aimPoint;
        }
    }

    private void handleNativeUseTick() {
        if (pendingFireball == null || pendingAimPoint == null || mc.player == null) {
            return;
        }

        if (!pendingFireball.isAlive()) {
            pendingFireball = null;
            pendingAimPoint = null;
            return;
        }

        Angle aimAngle = RotationManager.getAngleToVec(pendingAimPoint);

        // Ждём, пока тихий серверный угол довернётся до фаербола (включая разворот задом на 180°)
        if (!RotationManager.isServerAngleCloseTo(aimAngle.getYaw(), aimAngle.getPitch(), 14.0f)) {
            return;
        }

        // Подставляем цель в hitResult и вызываем нативный startAttack() самой игры — игра сама бьёт и машет рукой
        HitResult prevHit = mc.hitResult;
        mc.hitResult = new EntityHitResult(pendingFireball, pendingAimPoint);
        try {
            ((IMinecraft) mc).invokeStartAttack();
        } finally {
            mc.hitResult = prevHit;
        }

        hitCooldown = 3;
        pendingFireball = null;
        pendingAimPoint = null;

        if (antiFallSafe.getValue()) {
            antiFallTicks = 8;
            submitSilentSafeGroundAim();
            if (mc.options != null && isNearLedgeOrAir()) {
                mc.options.keyShift.setDown(true);
                shiftHeldByMod = true;
            }
        }
    }

    /**
     * Тихо (без поворота твоей камеры) направляет серверный взгляд к ближайшей твёрдой опоре после взрыва.
     */
    private void submitSilentSafeGroundAim() {
        if (mc.player == null || mc.level == null) return;

        BlockPos playerPos = mc.player.blockPosition();
        BlockPos bestSafeBlock = null;
        double bestDistSq = Double.MAX_VALUE;

        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -3; dy <= 1; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    BlockPos pos = playerPos.offset(dx, dy, dz);
                    BlockState state = mc.level.getBlockState(pos);
                    if (state.isAir() || state.getCollisionShape(mc.level, pos).isEmpty()) continue;
                    if (!mc.level.getBlockState(pos.above()).canBeReplaced()) continue;

                    double distSq = mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
                    if (distSq < bestDistSq) {
                        bestDistSq = distSq;
                        bestSafeBlock = pos;
                    }
                }
            }
        }

        if (bestSafeBlock != null) {
            Vec3 targetVec = new Vec3(bestSafeBlock.getX() + 0.5, bestSafeBlock.getY() + 1.0, bestSafeBlock.getZ() + 0.5);
            Angle safeAngle = RotationManager.getAngleToVec(targetVec);
            RotationManager.submit(
                    new RotationManager.AimRequest(
                            safeAngle.getYaw(),
                            safeAngle.getPitch(),
                            140.0f,
                            120.0f,
                            2.5f,
                            false,
                            true,
                            false,
                            null
                    ),
                    RotationManager.Priority.HIGH,
                    2
            );
        }
    }

    private boolean isNearLedgeOrAir() {
        if (mc.player == null || mc.level == null) return false;
        if (!mc.player.onGround()) return true;
        AABB shrunkBox = mc.player.getBoundingBox().inflate(-0.14, 0.0, -0.14).move(0.0, -0.35, 0.0);

return !mc.level.getBlockCollisions(mc.player, shrunkBox).iterator().hasNext();
}
private boolean isDirectThreatToPlayer(Fireball fb) {
Vec3 pos = fb.getBoundingBox().getCenter();
Vec3 vel = fb.getDeltaMovement();
if (vel.lengthSqr() < 0.002) {
return mc.player.getEyePosition().distanceToSqr(pos) <= 12.0;
}
AABB strictBox = mc.player.getBoundingBox().inflate(0.85);
Vec3 playerVel = mc.player.getDeltaMovement();
Vec3 offset = Vec3.ZERO;
for (int t = 0; t < 10; t++) {
Vec3 nextPos = pos.add(vel);
AABB shifted = strictBox.move(offset);
if (shifted.clip(pos, nextPos).isPresent() || shifted.contains(nextPos)) {
return true;
}
pos = nextPos;
offset = offset.add(playerVel);
}
return false;
}
private boolean isFireballThreatening(Fireball fb) {
Vec3 pos = fb.getBoundingBox().getCenter();
Vec3 vel = fb.getDeltaMovement();
Vec3 toPlayer = mc.player.getEyePosition().subtract(pos);
if (vel.lengthSqr() < 0.002) {
return toPlayer.lengthSqr() <= 25.0;
}
if (toPlayer.normalize().dot(vel.normalize()) > 0.1) {
return true;
}
AABB dangerBox = mc.player.getBoundingBox().inflate(1.6);
Vec3 playerVel = mc.player.getDeltaMovement();
Vec3 simPlayerOffset = Vec3.ZERO;
for (int t = 0; t < 8; t++) {
Vec3 nextPos = pos.add(vel);
AABB shiftedBox = dangerBox.move(simPlayerOffset);
if (shiftedBox.clip(pos, nextPos).isPresent() || shiftedBox.contains(nextPos)) {
return true;
}
pos = nextPos;
simPlayerOffset = simPlayerOffset.add(playerVel);
}
return false;
}
private Vec3 computeSafeDeflectFromFriend(Fireball fb) {
Vec3 fbCenter = fb.getBoundingBox().getCenter();
Vec3 fbVel = fb.getDeltaMovement();
Vec3 predictedBallPos = fbCenter.add(fbVel.scale(1.1));
Vec3 side = new Vec3(-fbVel.z, 0.0, fbVel.x);
if (side.lengthSqr() > 1.0E-4) {
side = side.normalize().scale(0.22);
}
return predictedBallPos.add(side.x, -0.20, side.z);
}
private Vec3 computePredictiveAimPoint(Fireball fb) {
Vec3 fbCenter = fb.getBoundingBox().getCenter();
Vec3 fbVel = fb.getDeltaMovement();
Vec3 playerVel = mc.player.getDeltaMovement();
Vec3 predictedBallPos = fbCenter.add(fbVel.scale(1.2)).subtract(playerVel.scale(0.8));
if (!aimAtEnemy.getValue()) {
return predictedBallPos;
}
Player targetEnemy = findReturnTarget(fb);
if (targetEnemy != null) {
Vec3 toEnemy = targetEnemy.getEyePosition().subtract(predictedBallPos);
if (toEnemy.lengthSqr() > 0.01) {
Vec3 desiredDir = toEnemy.normalize();
return predictedBallPos.subtract(desiredDir.scale(0.18));
}
}
return predictedBallPos;
}
private Player findReturnTarget(Fireball fb) {
if (fb.getOwner() instanceof Player ownerPlayer && ownerPlayer != mc.player && ownerPlayer.isAlive()) {
if (!FriendManager.isFriend(ownerPlayer.getName().getString())) {
if (mc.player.distanceToSqr(ownerPlayer) <= 3600.0) {
return ownerPlayer;
}
}
}
Player closest = null;
double bestDistSq = 2500.0;
for (Player p : mc.level.players()) {
if (p == mc.player || !p.isAlive() || p.isSpectator()) continue;
if (FriendManager.isFriend(p.getName().getString())) continue;
double dSq = mc.player.distanceToSqr(p);
if (dSq < bestDistSq) {
bestDistSq = dSq;
closest = p;
}
}
return closest;
}
private boolean isInFrontOfPlayer(Vec3 targetPos) {
Vec3 look = mc.player.getViewVector(1.0f);
Vec3 toTarget = targetPos.subtract(mc.player.getEyePosition()).normalize();
return look.dot(toTarget) > 0.0;
}
private void releaseShift() {
if (shiftHeldByMod && mc.options != null) {
mc.options.keyShift.setDown(false);
shiftHeldByMod = false;
}
}
}
