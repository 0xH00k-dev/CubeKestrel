package com.cubekestrel.cheats.movement;

import com.cubekestrel.mixin.IMinecraft;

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
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class Scaffold extends CheatModule {

    private static Scaffold INSTANCE;

    private final NumberSetting placeDelay = addSetting(new NumberSetting("Place Delay", 0.0, 4.0, 2.0, 1.0));
    private final NumberSetting turnSpeed = addSetting(new NumberSetting("Turn Speed", 60.0, 180.0, 110.0, 5.0));
    private final NumberSetting edgeMargin = addSetting(new NumberSetting("Edge Sneak Margin", 0.10, 0.25, 0.23, 0.01));
    private final BooleanSetting ledgeSafety = addSetting(new BooleanSetting("Ledge Safety", true));

    private static final Direction[] HORIZONTAL_DIRS = {
            Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    };

    private static class PlacementTarget {
        final BlockPos supportPos;
        final BlockPos placedPos;
        final Direction face;
        final Vec3 hitPoint;

        PlacementTarget(BlockPos supportPos, BlockPos placedPos, Direction face, Vec3 hitPoint) {
            this.supportPos = supportPos;
            this.placedPos = placedPos;
            this.face = face;
            this.hitPoint = hitPoint;
        }
    }

    private int delayCounter = 0;
    private double lockedY = Double.NaN;
    private int forceSneakTicks = 0;
    private boolean jumpHeldByScaffold = false;
    private PlacementTarget pendingTarget = null;

    public Scaffold() {
        super("Scaffold", "Legit automatic bridge building", "Legit automatic bridge building");
                setKey(82);
INSTANCE = this;
    }

    public static boolean isScaffoldActive() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }

    public static boolean shouldSneakOnLedge() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.ledgeSafety.getValue() && INSTANCE.forceSneakTicks > 0;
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
        delayCounter = 0;
        forceSneakTicks = 0;
        pendingTarget = null;
        if (jumpHeldByScaffold && mc.options != null) { mc.options.keyJump.setDown(false); jumpHeldByScaffold = false; }
        if (mc.player != null) {
            lockedY = Math.floor(mc.player.getY() - 0.01);
        } else {
            lockedY = Double.NaN;
        }
    }

    @Override
    public void onDisable() {
        forceSneakTicks = 0;
        pendingTarget = null;
        if (jumpHeldByScaffold && mc.options != null) { mc.options.keyJump.setDown(false); jumpHeldByScaffold = false; }
        lockedY = Double.NaN;
        RotationManager.reset();
    }

    @Override
    public void onTick() {
        // Работает в фазах handlePreTick и handleNativeUseTick
    }

    private void handlePreTick() {
        pendingTarget = null;

        if (forceSneakTicks > 0) {
            forceSneakTicks--;
        }

        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.getConnection() == null) {
            return;
        }

        if (!mc.player.isAlive() || mc.player.isSpectator() || mc.player.getAbilities().flying) {
            return;
        }

        boolean telly = true;
        boolean hasValidBlocks = isGoodScaffoldBlock(mc.player.getMainHandItem());
        boolean closeToEdge = isPlayerCloseToEdge();
        boolean movingForward = mc.options != null && mc.options.keyUp.isDown();
        if (telly && hasValidBlocks && movingForward) {
            mc.options.keySprint.setDown(true);
            if (closeToEdge && mc.player.onGround() && !canReplaceBlock(BlockPos.containing(mc.player.getX(), mc.player.getY() - 0.5, mc.player.getZ()))) {
                mc.options.keyJump.setDown(true);
                jumpHeldByScaffold = true;
            } else if (jumpHeldByScaffold) {
                mc.options.keyJump.setDown(false);
                jumpHeldByScaffold = false;
            }
        } else {
            if (jumpHeldByScaffold && mc.options != null) {
                mc.options.keyJump.setDown(false);
                jumpHeldByScaffold = false;
            }
            if (true) {
                if (mc.options != null) {
                    mc.options.keySprint.setDown(false);
                }
                if (mc.player.isSprinting()) {
                    mc.player.setSprinting(false);
                }
            }
        }


        // Удерживаем Shift у края, пока ротация плавно доводится до грани
        if (closeToEdge && !telly) {
            forceSneakTicks = Math.max(forceSneakTicks, 4);
        }

        if (!hasValidBlocks) {
            return;
        }

        boolean movingInput = mc.options.keyUp.isDown() || mc.options.keyDown.isDown()
                || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown();

        boolean jumpingUp = mc.options.keyJump.isDown() && !telly;
        if (mc.player.onGround() && !jumpingUp) {
            lockedY = Math.floor(mc.player.getY() - 0.01);
        } else if ((!false && !telly) || (jumpingUp && !movingInput)) {
            lockedY = Math.floor(mc.player.getY() - 0.01);
        }

        double targetY = ((false || telly) && movingInput && !Double.isNaN(lockedY))
                ? lockedY
                : Math.floor(mc.player.getY() - 0.01);

        Vec3 moveDir = getDesiredMoveDirection();
        Vec3 vel = mc.player.getDeltaMovement();
        double stepAhead = movingInput ? (telly ? 0.45 : 0.20) : 0.0;

        double predX = mc.player.getX() + vel.x + moveDir.x * stepAhead;
        double predZ = mc.player.getZ() + vel.z + moveDir.z * stepAhead;

        BlockPos underCurrent = BlockPos.containing(mc.player.getX(), targetY, mc.player.getZ());
        BlockPos underPredicted = BlockPos.containing(predX, targetY, predZ);
        BlockPos underFar = BlockPos.containing(mc.player.getX() + moveDir.x * 1.25, targetY, mc.player.getZ() + moveDir.z * 1.25);

        BlockPos goalAirPos = null;
        if (canReplaceBlock(underCurrent)) {
            goalAirPos = underCurrent;
        } else if (canReplaceBlock(underPredicted)) {
            goalAirPos = underPredicted;
        } else if (telly && movingInput && canReplaceBlock(underFar)) {
            goalAirPos = underFar;
        }

        float speed = telly ? 180.0f : (float) turnSpeed.getValue();

        // Плавное удержание взгляда по направлению строительства без резких рывков
        if (goalAirPos == null) {
            if (delayCounter > 0) delayCounter--;
            if (movingInput) {
                float moveYaw = (float) (Mth.atan2(moveDir.z, moveDir.x) * Mth.RAD_TO_DEG) - 90.0f;
                float backYaw = Mth.wrapDegrees(moveYaw + 180.0f);
                RotationManager.submitScaffoldRotation(backYaw, 81.5f, telly);
            }
            return;
        }

        PlacementTarget target = findBestPlacement(goalAirPos);
        if (target == null) {
            return;
        }

        Angle aimAngle = RotationManager.getAngleToVec(target.hitPoint);

        // Только плавный запрос через RotationManager (никаких syncServerRotationNow)
        RotationManager.submitScaffoldRotation(aimAngle.getYaw(), aimAngle.getPitch(), true);

        pendingTarget = target;
    }

    private void handleNativeUseTick() {
        PlacementTarget target = pendingTarget;
        if (target == null || mc.player == null || mc.level == null || mc.gameMode == null) {
            return;
        }

        if (!isGoodScaffoldBlock(mc.player.getMainHandItem())) {
            return;
        }

        if (delayCounter > 0) {
            delayCounter--;
            if (isPlayerCloseToEdge()) {
                forceSneakTicks = Math.max(forceSneakTicks, 4);
            }
            return;
        }

        // Строгий серверный рейкаст: ставим блок ТОЛЬКО если реальный луч с текущими серверными углами попал в нужную грань
        BlockHitResult serverRay = RotationManager.raycastServer(4.5);
        boolean rayMatches = serverRay != null
                && serverRay.getType() == HitResult.Type.BLOCK
                && serverRay.getBlockPos().equals(target.supportPos)
                && serverRay.getDirection() == target.face;

        if (!rayMatches) {
            // Пока луч ещё доворачивается до грани — держим Shift у края, не отправляя фейковых пакетов
            if (isPlayerCloseToEdge()) {
                forceSneakTicks = Math.max(forceSneakTicks, 4);
            }
            return;
        }

        // Отправляем исключительно честный результат рейкаста (serverRay), совпадающий с серверным углом
        InteractionResult res = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, serverRay);
        if (res.consumesAction()) {
            mc.player.swing(InteractionHand.MAIN_HAND);
            delayCounter = (int) placeDelay.getValue();
            pendingTarget = null;
            // Никакой подмены deltaMovement — ванильный прыжок работает без флагов Simulation/Motion
        }
    }

    private boolean isPlayerCloseToEdge() {
        if (mc.player == null || mc.level == null || !mc.player.onGround()) return false;
        double inset = edgeMargin.getValue();
        AABB shrunkBox = mc.player.getBoundingBox().inflate(-inset, 0.0, -inset).move(0.0, -0.35, 0.0);
        return !mc.level.getBlockCollisions(mc.player, shrunkBox).iterator().hasNext();
    }

    private Vec3 getDesiredMoveDirection() {
        if (mc.player == null) return Vec3.ZERO;
        float forward = mc.options.keyUp.isDown() ? 1.0f : (mc.options.keyDown.isDown() ? -1.0f : 0.0f);


        float strafe = mc.options.keyLeft.isDown() ? 1.0f : (mc.options.keyRight.isDown() ? -1.0f : 0.0f);
        if (forward == 0.0f && strafe == 0.0f) return Vec3.ZERO;

        float yawRad = mc.player.getYRot() * Mth.DEG_TO_RAD;
        double sin = Math.sin(yawRad);
        double cos = Math.cos(yawRad);
        double dx = strafe * cos - forward * sin;
        double dz = forward * cos + strafe * sin;
        double len = Math.sqrt(dx * dx + dz * dz);
        return len > 0.0001 ? new Vec3(dx / len, 0.0, dz / len) : Vec3.ZERO;
    }

    private PlacementTarget findBestPlacement(BlockPos goalAirPos) {
        PlacementTarget direct = findBestTargetPlan(goalAirPos);
        if (direct != null) return direct;

        PlacementTarget bestBridge = null;
        double bestDistSq = Double.MAX_VALUE;
        Vec3 eye = mc.player.getEyePosition();

        Vec3 moveDir = getDesiredMoveDirection();
        for (Direction dir : HORIZONTAL_DIRS) {
            BlockPos sideAir = goalAirPos.relative(dir);
            if (!canReplaceBlock(sideAir)) {
                continue;
            }
            PlacementTarget candidate = findBestTargetPlan(sideAir);
            if (candidate != null) {
                double alignBonus = (moveDir.lengthSqr() > 0.01)
                        ? -(dir.getStepX() * moveDir.x + dir.getStepZ() * moveDir.z) * 1.5
                        : 0.0;
                double score = eye.distanceToSqr(candidate.hitPoint) + alignBonus;
                if (score < bestDistSq) {
                    bestDistSq = score;
                    bestBridge = candidate;
                }
            }
        }
        return bestBridge;
    }

    private PlacementTarget findBestTargetPlan(BlockPos posToInvestigate) {
        if (!canReplaceBlock(posToInvestigate)) return null;

        AABB targetBox = new AABB(posToInvestigate);
        if (mc.player.getBoundingBox().intersects(targetBox) && posToInvestigate.getY() >= Mth.floor(mc.player.getY() + 0.1)) {
            return null;
        }

        Vec3 eye = mc.player.getEyePosition();
        PlacementTarget bestPlan = null;
        double bestFacing = Double.NEGATIVE_INFINITY;

        for (Direction direction : Direction.values()) {
            BlockPos support = posToInvestigate.relative(direction.getOpposite());
            BlockState supportState = mc.level.getBlockState(support);
            if (supportState.isAir() || supportState.getCollisionShape(mc.level, support).isEmpty()) {
                continue;
            }

            Vec3 hitPoint = findNearestVisiblePointOnTrimmedFace(support, direction, eye);
            if (hitPoint == null) continue;

            Vec3 toEye = eye.subtract(hitPoint);
            double distance = toEye.length();
            if (distance > 4.45 || distance < 1.0E-5) continue;

            double facing = (toEye.x * direction.getStepX()
                    + toEye.y * direction.getStepY()
                    + toEye.z * direction.getStepZ()) / distance;

            if (facing <= 0.01) continue;

            if (facing > bestFacing) {
                bestFacing = facing;
                bestPlan = new PlacementTarget(support, posToInvestigate, direction, hitPoint);
            }
        }

        return bestPlan;
    }

    private Vec3 findNearestVisiblePointOnTrimmedFace(BlockPos support, Direction face, Vec3 eye) {
        double minX = support.getX() + (face == Direction.WEST ? 0.0 : (face == Direction.EAST ? 1.0 : 0.15));
        double maxX = support.getX() + (face == Direction.WEST ? 0.0 : (face == Direction.EAST ? 1.0 : 0.85));

        double minY = support.getY() + (face == Direction.DOWN ? 0.0 : (face == Direction.UP ? 1.0 : 0.15));
        double maxY = support.getY() + (face == Direction.DOWN ? 0.0 : (face == Direction.UP ? 1.0 : 0.85));

        double minZ = support.getZ() + (face == Direction.NORTH ? 0.0 : (face == Direction.SOUTH ? 1.0 : 0.15));
        double maxZ = support.getZ() + (face == Direction.NORTH ? 0.0 : (face == Direction.SOUTH ? 1.0 : 0.85));

        Vec3 safeCenter = new Vec3(
                (minX + maxX) * 0.5,
                face.getAxis().isHorizontal() ? support.getY() + 0.50 : (minY + maxY) * 0.5,
                (minZ + maxZ) * 0.5
        );

        if (isLineOfSightClear(support, face, safeCenter)) {
            return safeCenter;
        }

        Vec3 bestVisible = null;
        double bestDistSq = Double.MAX_VALUE;

        double[] steps = {0.20, 0.35, 0.50, 0.65, 0.80};
        for (double u : steps) {
            for (double v : steps) {
                double px = (face.getAxis() == Direction.Axis.X) ? minX : support.getX() + u;
                double py = (face.getAxis() == Direction.Axis.Y) ? minY : support.getY() + v;
                double pz = (face.getAxis() == Direction.Axis.Z) ? minZ : (face.getAxis() == Direction.Axis.X ? support.getZ() + u : support.getZ() + v);

                Vec3 candidate = new Vec3(px, py, pz);
                if (isLineOfSightClear(support, face, candidate)) {
                    double dSq = candidate.distanceToSqr(safeCenter);
                    if (dSq < bestDistSq) {
                        bestDistSq = dSq;
                        bestVisible = candidate;
                    }
                }
            }
        }

        return bestVisible;
    }

    private boolean isLineOfSightClear(BlockPos expectedSupport, Direction expectedFace, Vec3 hitPoint) {
        Vec3 eye = mc.player.getEyePosition();
        Vec3 dir = hitPoint.subtract(eye).normalize();
        Vec3 end = hitPoint.add(dir.scale(0.015));

        HitResult hit = mc.level.clip(new ClipContext(
                eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player
        ));
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        BlockHitResult bhr = (BlockHitResult) hit;
        return bhr.getBlockPos().equals(expectedSupport) && bhr.getDirection() == expectedFace;
    }

    private boolean canReplaceBlock(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        return state.canBeReplaced() && !(state.getBlock() instanceof LiquidBlock && state.getFluidState().isSource());
    }

    private boolean isGoodScaffoldBlock(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) return false;
        Block block = blockItem.getBlock();
        if (block instanceof FallingBlock) return false;
        if (block instanceof TntBlock || block instanceof WebBlock || block instanceof BedBlock) return false;
        if (block instanceof BaseEntityBlock || block instanceof DoorBlock || block instanceof TrapDoorBlock) return false;
        if (block instanceof FenceBlock || block instanceof WallBlock || block instanceof SlabBlock || block instanceof StairBlock) return false;
        return block.defaultBlockState().isCollisionShapeFullBlock(mc.level, BlockPos.ZERO);
    }
}
