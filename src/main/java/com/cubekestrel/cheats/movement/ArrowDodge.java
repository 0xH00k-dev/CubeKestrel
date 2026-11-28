package com.cubekestrel.cheats.movement;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import com.cubekestrel.utils.Angle;
import com.cubekestrel.utils.RotationManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Fireball;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class ArrowDodge extends CheatModule {

    private final NumberSetting dodgeTicks = addSetting(new NumberSetting("Duration (Ticks)", 2.0, 10.0, 5.0, 1.0));
    private final NumberSetting maxRange = addSetting(new NumberSetting("Max Range", 20.0, 250.0, 200.0, 10.0));
    private final BooleanSetting predictBow = addSetting(new BooleanSetting("Предсказывать натянутый лук", true));
    private final BooleanSetting allowJump = addSetting(new BooleanSetting("Jump on Dodge", true));
    private final BooleanSetting ledgeShift = addSetting(new BooleanSetting("Sneak on Edge", true));
    private final BooleanSetting autoBridgeDodge = addSetting(new BooleanSetting("Отстраиваться блоками", true));
    private final BooleanSetting safeVoidCheck = addSetting(new BooleanSetting("Safe Void Check", true));

    private int activeDodgeTicks = 0;
    private int dodgeCooldown = 0;
    private int chosenDirIndex = -1;
    private boolean pressedByMod = false;
    private boolean jumpPressedByMod = false;
    private boolean shiftPressedByMod = false;

    public ArrowDodge() {
        super("ArrowDodge", "Уклонение во все 8 сторон с шифтом и отстройкой блоками", "8-way arrow dodge with ledge shift and block bridging");
    }

    @Override
    public void onEnable() {
        resetKeys();
        activeDodgeTicks = 0;
        dodgeCooldown = 0;
        chosenDirIndex = -1;
    }

    @Override
    public void onDisable() {
        resetKeys();
        activeDodgeTicks = 0;
        dodgeCooldown = 0;
        chosenDirIndex = -1;
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.level == null) return;

        if (dodgeCooldown > 0) dodgeCooldown--;

        if (activeDodgeTicks > 0) {
            if (safeVoidCheck.getValue() && isPlayerCloseToEdge()) {
                resetKeys();
                activeDodgeTicks = 0;
                chosenDirIndex = -1;
                if (ledgeShift.getValue() && mc.options != null) {
                    mc.options.keyShift.setDown(true);
                    shiftPressedByMod = true;
                }
                return;
            }
            activeDodgeTicks--;
            applyKeyDirection(chosenDirIndex, true);

            if (ledgeShift.getValue()) {
                boolean nearEdge = isPlayerCloseToEdge();
                if (mc.options != null) {
                    mc.options.keyShift.setDown(nearEdge);
                    shiftPressedByMod = nearEdge;
                }
            }

            if (autoBridgeDodge.getValue()) {
                tryBridgeUnderFeet();
            }

            if (activeDodgeTicks == 0) {
                resetKeys();
                chosenDirIndex = -1;
            }
            return;
        }

        if (dodgeCooldown > 0) return;

        double range = maxRange.getValue();
        double rangeSq = range * range;
        AABB playerBox = mc.player.getBoundingBox().inflate(0.38);

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Projectile proj) || entity.onGround()) continue;
            if (proj.getOwner() == mc.player) continue;
            if (!(proj instanceof AbstractArrow || proj instanceof Fireball)) continue;

            if (mc.player.distanceToSqr(proj) > rangeSq) continue;

            Vec3 vel = proj.getDeltaMovement();
            if (!(vel.lengthSqr() >= 0.04)) continue;

            double gravity = (proj instanceof AbstractArrow) ? 0.05 : 0.0;
            if (willCurveHitPlayer(proj.position(), vel, gravity, 110, playerBox, proj)) {
                triggerDodge(vel);
                return;
            }
        }

        if (predictBow.getValue()) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (!(entity instanceof LivingEntity shooter) || shooter == mc.player || !shooter.isAlive()) continue;
                if (mc.player.distanceToSqr(shooter) > rangeSq) continue;

                Vec3 predictedVel = getPredictedBowVelocity(shooter);
                if (predictedVel == null) continue;

                Vec3 horizLook = new Vec3(predictedVel.x, 0.0, predictedVel.z);
                Vec3 horizToPlayer = new Vec3(mc.player.getX() - shooter.getX(), 0.0, mc.player.getZ() - shooter.getZ());
                if (horizLook.lengthSqr() > 1.0E-5 && horizToPlayer.lengthSqr() > 1.0E-5) {
                    if (!(horizLook.normalize().dot(horizToPlayer.normalize()) >= 0.85)) {
                        continue;
                    }
                }

                Vec3 startPos = new Vec3(shooter.getX(), shooter.getEyeY() - 0.1, shooter.getZ());

                if (willCurveHitPlayer(startPos, predictedVel, 0.05, 120, playerBox, shooter)) {
                    triggerDodge(predictedVel);
                    return;
                }
            }
        }
    }

    private Vec3 getPredictedBowVelocity(LivingEntity shooter) {
        ItemStack activeStack = shooter.getUseItem();
        if (shooter.isUsingItem() && activeStack.getItem() instanceof BowItem) {
            int useTicks = shooter.getTicksUsingItem();
            if (!(useTicks >= 6)) return null;

            float f = (float) useTicks / 20.0f;
            f = (f * f + f * 2.0f) / 3.0f;
            if (f > 1.0f) f = 1.0f;

            Vec3 look = shooter.getViewVector(1.0f);
            return look.scale(f * 3.0f);
        }

        ItemStack mainHand = shooter.getMainHandItem();
        if (mainHand.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(mainHand)) {
            Vec3 look = shooter.getViewVector(1.0f);
            return look.scale(3.15f);
        }

        return null;
    }

    private boolean willCurveHitPlayer(Vec3 startPos, Vec3 startVel, double gravity, int maxTicks, AABB targetBox, Entity ignoreEntity) {
        Vec3 pos = startPos;
        Vec3 vel = startVel;

        for (int t = 0; !(t >= maxTicks); t++) {
            Vec3 nextPos = pos.add(vel);

            if (!(vel.y >= 0.0) && !(nextPos.y >= targetBox.minY - 1.5)) {
                return false;
            }

            BlockHitResult blockHit = mc.level.clip(new ClipContext(
                    pos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ignoreEntity
            ));

            if (blockHit.getType() == HitResult.Type.BLOCK) {
                Vec3 wallHitPos = blockHit.getLocation();
                if (targetBox.clip(pos, wallHitPos).isPresent() || targetBox.contains(wallHitPos)) {
                    return true;
                }
                return false;
            }

            if (targetBox.clip(pos, nextPos).isPresent() || targetBox.contains(nextPos)) {
                return true;
            }

            pos = nextPos;
            vel = vel.scale(0.99).subtract(0.0, gravity, 0.0);
        }

        return false;
    }

    private void triggerDodge(Vec3 shotVel) {
        int bestDir = pickBest8WayDirection(shotVel);
        if (bestDir != -1) {
            chosenDirIndex = bestDir;
            activeDodgeTicks = (int) Math.round(dodgeTicks.getValue());
            dodgeCooldown = activeDodgeTicks + 5;
            applyKeyDirection(chosenDirIndex, true);

            if (ledgeShift.getValue() && isPlayerCloseToEdge() && mc.options != null) {
                mc.options.keyShift.setDown(true);
                shiftPressedByMod = true;
            }

            if (allowJump.getValue() && mc.player.onGround() && !mc.player.isInWater() && mc.options != null) {
                if (!isPlayerCloseToEdge() || canBridgeNow()) {
                    mc.options.keyJump.setDown(true);
                    jumpPressedByMod = true;
                }
            }
        }
    }

    private int pickBest8WayDirection(Vec3 arrowVel) {
        Vec3 shotDir = new Vec3(arrowVel.x, 0.0, arrowVel.z);
        if (!(shotDir.lengthSqr() >= 0.0001)) return -1;
        shotDir = shotDir.normalize();

        float yawRad = mc.player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
        Vec3 backward = forward.scale(-1.0);
        Vec3 left = new Vec3(forward.z, 0.0, -forward.x);
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);

        Vec3[] dirs = {
                forward,
                backward,
                left,
                right,
                forward.add(left).normalize(),
                forward.add(right).normalize(),
                backward.add(left).normalize(),
                backward.add(right).normalize()
        };

        boolean canBridge = autoBridgeDodge.getValue() && canBridgeNow();
        int bestIdx = -1;
        double bestScore = -1.0;

        for (int i = 0; !(i >= 8); i++) {
            int safety = evaluateDirectionSafety(dirs[i], canBridge);
            if (safety == 0) continue;

            double alignment = Math.abs(dirs[i].dot(shotDir));
            double perpendicularScore = 1.0 - alignment;
            if (!(perpendicularScore > 0.35)) continue;

            double totalScore = perpendicularScore + (safety == 2 ? 0.25 : 0.0);


if (totalScore > bestScore) {
bestScore = totalScore;
bestIdx = i;
}
}
return bestIdx;
}
private int evaluateDirectionSafety(Vec3 dir, boolean canBridge) {
Vec3 checkPos = mc.player.position().add(dir.scale(1.15));
AABB shiftedBox = mc.player.getBoundingBox().move(dir.scale(0.95));
if (!mc.level.noCollision(mc.player, shiftedBox)) {
return 0;
}
BlockPos below = BlockPos.containing(checkPos.x, mc.player.getY() - 0.5, checkPos.z);
BlockPos below2 = below.below();
boolean hasGround = !mc.level.getBlockState(below).canBeReplaced() || !mc.level.getBlockState(below2).canBeReplaced();
if (hasGround) {
return 2;
}
if (canBridge) {
return 1;
}
return safeVoidCheck.getValue() ? 0 : 1;
}
private boolean canBridgeNow() {
return mc.player != null && mc.gameMode != null && isGoodBlock(mc.player.getMainHandItem());
}
private void tryBridgeUnderFeet() {
if (!canBridgeNow() || mc.level == null) return;
double targetY = Math.floor(mc.player.getY() - 0.01);
BlockPos underPos = BlockPos.containing(mc.player.getX(), targetY, mc.player.getZ());
if (!canReplaceBlock(underPos)) {
Vec3 moveDir = getDirectionVectorByIndex(chosenDirIndex);
underPos = BlockPos.containing(mc.player.getX() + moveDir.x * 0.45, targetY, mc.player.getZ() + moveDir.z * 0.45);
if (!canReplaceBlock(underPos)) {
return;
}
}
Vec3 eye = mc.player.getEyePosition();
for (Direction face : Direction.values()) {
BlockPos support = underPos.relative(face.getOpposite());
BlockState supportState = mc.level.getBlockState(support);
if (supportState.isAir() || supportState.getCollisionShape(mc.level, support).isEmpty()) {
continue;
}
Vec3 hitPoint = new Vec3(
support.getX() + 0.5 + face.getStepX() * 0.5,
support.getY() + 0.5 + face.getStepY() * 0.5,
support.getZ() + 0.5 + face.getStepZ() * 0.5
);
if (eye.distanceToSqr(hitPoint) > 19.8) continue;
Angle aimAngle = RotationManager.getAngleToVec(hitPoint);
RotationManager.submit(
new RotationManager.AimRequest(aimAngle.getYaw(), aimAngle.getPitch(), 180.0f, 180.0f, 2.0f, false, true, false, null),
RotationManager.Priority.CRITICAL,
3
);
RotationManager.syncServerRotationNow(aimAngle.getYaw(), aimAngle.getPitch());
BlockHitResult hit = new BlockHitResult(hitPoint, face, support, false);
InteractionResult res = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
if (res.consumesAction()) {
mc.player.swing(InteractionHand.MAIN_HAND);
}
return;
}
}
private Vec3 getDirectionVectorByIndex(int idx) {
if (mc.player == null || !(idx >= 0)) return Vec3.ZERO;
float yawRad = mc.player.getYRot() * Mth.DEG_TO_RAD;
Vec3 forward = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
Vec3 backward = forward.scale(-1.0);
Vec3 left = new Vec3(forward.z, 0.0, -forward.x);
Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
return switch (idx) {
case 0 -> forward;
case 1 -> backward;
case 2 -> left;
case 3 -> right;
case 4 -> forward.add(left).normalize();
case 5 -> forward.add(right).normalize();
case 6 -> backward.add(left).normalize();
case 7 -> backward.add(right).normalize();
default -> Vec3.ZERO;
};
}
private boolean isPlayerCloseToEdge() {
if (mc.player == null || mc.level == null || !mc.player.onGround()) return false;
AABB shrunkBox = mc.player.getBoundingBox().inflate(-0.14, 0.0, -0.14).move(0.0, -0.35, 0.0);
return !mc.level.getBlockCollisions(mc.player, shrunkBox).iterator().hasNext();
}
private boolean canReplaceBlock(BlockPos pos) {
BlockState state = mc.level.getBlockState(pos);
return state.canBeReplaced() && !(state.getBlock() instanceof LiquidBlock && state.getFluidState().isSource());
}
private boolean isGoodBlock(ItemStack stack) {
if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) return false;
Block block = blockItem.getBlock();
if (block instanceof FallingBlock || block instanceof TntBlock || block instanceof WebBlock || block instanceof BedBlock) return false;
if (block instanceof BaseEntityBlock || block instanceof DoorBlock || block instanceof TrapDoorBlock) return false;
if (block instanceof FenceBlock || block instanceof WallBlock || block instanceof SlabBlock || block instanceof StairBlock) return false;
return block.defaultBlockState().isCollisionShapeFullBlock(mc.level, BlockPos.ZERO);
}
private void applyKeyDirection(int dirIdx, boolean down) {
if (mc.options == null) return;
mc.options.keyUp.setDown(down && (dirIdx == 0 || dirIdx == 4 || dirIdx == 5));
mc.options.keyDown.setDown(down && (dirIdx == 1 || dirIdx == 6 || dirIdx == 7));
mc.options.keyLeft.setDown(down && (dirIdx == 2 || dirIdx == 4 || dirIdx == 6));
mc.options.keyRight.setDown(down && (dirIdx == 3 || dirIdx == 5 || dirIdx == 7));
pressedByMod = down;
}
private void resetKeys() {
if (mc.options == null) return;
if (pressedByMod) {
mc.options.keyUp.setDown(false);
mc.options.keyDown.setDown(false);
mc.options.keyLeft.setDown(false);
mc.options.keyRight.setDown(false);
pressedByMod = false;
}
if (jumpPressedByMod) {
mc.options.keyJump.setDown(false);
jumpPressedByMod = false;
}
if (shiftPressedByMod) {
mc.options.keyShift.setDown(false);
shiftPressedByMod = false;
}
}
}
