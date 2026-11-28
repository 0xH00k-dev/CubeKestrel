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

public class BlockClutch extends CheatModule {

    private static BlockClutch INSTANCE;

    private final NumberSetting voidCheckDepth = addSetting(new NumberSetting("Глубина проверки пола", 2.0, 8.0, 3.0, 1.0));
    private final NumberSetting searchRadius = addSetting(new NumberSetting("Радиус поиска опоры", 2.0, 4.5, 4.2, 0.1));
    private final BooleanSetting checkJumpLanding = addSetting(new BooleanSetting("Не включать, если допрыгну", true));
    private final NumberSetting placeDelay = addSetting(new NumberSetting("Задержка (тики)", 0.0, 3.0, 0.0, 1.0));
    private final BooleanSetting onlyWhenFalling = addSetting(new BooleanSetting("Только при падении", false));

    private static class ClutchTarget {
        final BlockPos supportPos;
        final BlockPos placedPos;
        final Direction face;
        final Vec3 hitPoint;

        ClutchTarget(BlockPos supportPos, BlockPos placedPos, Direction face, Vec3 hitPoint) {
            this.supportPos = supportPos;
            this.placedPos = placedPos;
            this.face = face;
            this.hitPoint = hitPoint;
        }
    }

    private int delayCounter = 0;
    private ClutchTarget pendingTarget = null;

    public BlockClutch() {
        super("BlockClutch", "Авто-сейв блоками от опоры при падении в пустоту", "Automatic block clutch from nearby support");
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
        delayCounter = 0;
        pendingTarget = null;
    }

    @Override
    public void onDisable() {
        delayCounter = 0;
        pendingTarget = null;
        RotationManager.reset();
    }

    @Override
    public void onTick() {
        // Работает в нативных фазах тика (handlePreTick + handleNativeUseTick)
    }

    private void handlePreTick() {
        pendingTarget = null;

        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.getConnection() == null) {
            return;
        }

        if (!mc.player.isAlive() || mc.player.isSpectator() || mc.player.getAbilities().flying) {
            return;
        }

        // Если игрок стоит на земле — сейв не нужен
        if (mc.player.onGround() || Scaffold.isScaffoldActive()) {
            delayCounter = 0;
            return;
        }

        if (onlyWhenFalling.getValue() && mc.player.getDeltaMovement().y >= -0.05) {
            return;
        }

        if (!isGoodClutchBlock(mc.player.getMainHandItem())) {
            return;
        }

        // Проверяем, есть ли пол снизу под игроком. Если пол есть — не вмешиваемся!
        if (hasFloorBelow((int) voidCheckDepth.getValue())) {
            return;
        }

        // Ищем ближайший воздушный блок на пути от ближайшей опоры к ногам игрока
        if (checkJumpLanding.getValue() && willLandSafelyOnBlock()) {
            return;
        }

        ClutchTarget target = findBestClutchStep();
        if (target == null) {
            return;
        }

        Angle aimAngle = RotationManager.getAngleToVec(target.hitPoint);

        RotationManager.submit(
                new RotationManager.AimRequest(
                        aimAngle.getYaw(),
                        aimAngle.getPitch(),
                        180.0f,
                        180.0f,
                        2.0f,
                        false,
                        true,
                        false,
                        null
                ),
                RotationManager.Priority.CRITICAL,
                3
        );

        pendingTarget = target;
    }

    private void handleNativeUseTick() {
        ClutchTarget target = pendingTarget;
        if (target == null || mc.player == null || mc.level == null || mc.gameMode == null) {
            return;
        }

        if (!isGoodClutchBlock(mc.player.getMainHandItem())) {
            return;
        }

        if (delayCounter > 0) {
            delayCounter--;
            return;
        }

        Angle aimAngle = RotationManager.getAngleToVec(target.hitPoint);
        BlockHitResult serverRay = RotationManager.raycastServer(4.5);

        boolean rayMatches = serverRay != null && serverRay.getType() == HitResult.Type.BLOCK
                && serverRay.getBlockPos().equals(target.supportPos)
                && serverRay.getDirection() == target.face;

        boolean angleClose = RotationManager.isServerAngleCloseTo(aimAngle.getYaw(), aimAngle.getPitch(), 6.5f)
                && isLineOfSightClear(target.supportPos, target.face, target.hitPoint);

        if (!rayMatches && !angleClose) {
            return;
        }

        BlockHitResult finalHit = rayMatches
                ? serverRay
                : new BlockHitResult(target.hitPoint, target.face, target.supportPos, false);

        HitResult prevHit = mc.hitResult;
        mc.hitResult = finalHit;
        try {
            ((IMinecraft) mc).invokeStartUseItem();
        } finally {
            mc.hitResult = prevHit;
        }
        delayCounter = (int) placeDelay.getValue();
        pendingTarget = null;
    }

    /**
     * Проверяет наличие твёрдого пола под ногами на глубину depth блоков.
     */
    private boolean willLandSafelyOnBlock() {
        AABB simBox = mc.player.getBoundingBox();
        Vec3 vel = mc.player.getDeltaMovement();
        double vx = vel.x;
        double vy = vel.y;
        double vz = vel.z;
        double startY = mc.player.getY();

        for (int t = 0; t < 25; t++) {
            AABB nextBox = simBox.move(vx, vy, vz);
            if (vy <= 0.0 && !mc.level.noCollision(mc.player, nextBox)) {
                AABB feetProbe = simBox.move(vx, vy - 0.05, vz);
                if (!mc.level.noCollision(mc.player, feetProbe) && simBox.minY >= startY - 2.8) {
                    return true;
                }
                return false;
            }
            simBox = nextBox;
            vx *= 0.91;
            vz *= 0.91;
            vy = (vy - 0.08) * 0.9800000190734863;
            if (simBox.minY < startY - 6.0) return false;
        }
        return false;
    }

    private boolean hasFloorBelow(int depth) {
        AABB box = mc.player.getBoundingBox();
        double[] xs = {box.minX + 0.05, box.maxX - 0.05};
        double[] zs = {box.minZ + 0.05, box.maxZ - 0.05};
        int startY = Mth.floor(mc.player.getY() - 0.01);

        for (int dy = 0; dy <= depth; dy++) {
            int checkY = startY - dy;
            for (double x : xs) {
                for (double z : zs) {
                    BlockPos pos = BlockPos.containing(x, checkY, z);
                    BlockState state = mc.level.getBlockState(pos);
                    if (!state.isAir() && !state.getCollisionShape(mc.level, pos).isEmpty()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Ищет лучший блок для установки: строит мостик от ближайшей твёрдой опоры по направлению к ногам игрока.
     */
    private ClutchTarget findBestClutchStep() {
        Vec3 eye = mc.player.getEyePosition();
        Vec3 vel = mc.player.getDeltaMovement();

        // Целевая точка прямо под ногами игрока с учётом его текущей траектории падения
        Vec3 desiredFootPos = new Vec3(
                mc.player.getX() + vel.x * 1.2,
                mc.player.getY() - 0.85 + Math.min(0.0, vel.y * 1.2),
                mc.player.getZ() + vel.z * 1.2
        );

        int r = Mth.ceil(searchRadius.getValue());
        BlockPos center = BlockPos.containing(mc.player.getX(), mc.player.getY() - 0.5, mc.player.getZ());

        ClutchTarget bestTarget = null;
        double bestScore = Double.MAX_VALUE;

        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= 1; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos airCandidate = center.offset(dx, dy, dz);
                    if (!canReplaceBlock(airCandidate)) {
                        continue;
                    }

                    // Не ставим блок внутрь тела самого игрока
                    AABB candidateBox = new AABB(airCandidate);
                    if (mc.player.getBoundingBox().intersects(candidateBox)) {
                        continue;
                    }

                    // Ищем твёрдую опору рядом с этой пустой клеткой
                    ClutchTarget plan = findSupportForAirBlock(airCandidate, eye);
                    if (plan == null) {
                        continue;
                    }

                    // Приоритет отдаём клеткам, которые ближе всего к ногам игрока (строим цепочку от опоры к себе)
                    double distToFeetSq = desiredFootPos.distanceToSqr(
                            airCandidate.getX() + 0.5,
                            airCandidate.getY() + 0.8,
                            airCandidate.getZ() + 0.5
                    );

                    // Небольшой штраф, если блок выше уровня ног (нам нужно поймать игрока снизу)
                    double heightPenalty = (airCandidate.getY() > Mth.floor(mc.player.getY())) ? 4.0 : 0.0;
                    double score = distToFeetSq + heightPenalty;

                    if (score < bestScore) {
                        bestScore = score;
                        bestTarget = plan;
                    }
                }
            }
        }

        return bestTarget;
    }

    private ClutchTarget findSupportForAirBlock(BlockPos airPos, Vec3 eye) {
        ClutchTarget bestPlan = null;
        double bestFacing = Double.NEGATIVE_INFINITY;

        for (Direction face : Direction.values()) {
            BlockPos support = airPos.relative(face.getOpposite());
            BlockState supportState = mc.level.getBlockState(support);
            if (supportState.isAir() || supportState.getCollisionShape(mc.level, support).isEmpty()) {
                continue;
            }



Vec3 hitPoint = findVisiblePointOnFace(support, face, eye);
if (hitPoint == null) {
continue;
}
Vec3 toEye = eye.subtract(hitPoint);
double dist = toEye.length();
if (dist > searchRadius.getValue() || dist < 1.0E-5) {
continue;
}
double facing = (toEye.x * face.getStepX()
+ toEye.y * face.getStepY()
+ toEye.z * face.getStepZ()) / dist;
if (facing <= 0.01) {
continue;
}
if (facing > bestFacing) {
bestFacing = facing;
bestPlan = new ClutchTarget(support, airPos, face, hitPoint);
}
}
return bestPlan;
}
private Vec3 findVisiblePointOnFace(BlockPos support, Direction face, Vec3 eye) {
double minX = support.getX() + (face == Direction.WEST ? 0.0 : (face == Direction.EAST ? 1.0 : 0.15));
double maxX = support.getX() + (face == Direction.WEST ? 0.0 : (face == Direction.EAST ? 1.0 : 0.85));
double minY = support.getY() + (face == Direction.DOWN ? 0.0 : (face == Direction.UP ? 1.0 : 0.15));
double maxY = support.getY() + (face == Direction.DOWN ? 0.0 : (face == Direction.UP ? 1.0 : 0.85));
double minZ = support.getZ() + (face == Direction.NORTH ? 0.0 : (face == Direction.SOUTH ? 1.0 : 0.15));
double maxZ = support.getZ() + (face == Direction.NORTH ? 0.0 : (face == Direction.SOUTH ? 1.0 : 0.85));
Vec3 center = new Vec3(
(minX + maxX) * 0.5,
(minY + maxY) * 0.5,
(minZ + maxZ) * 0.5
);
if (isLineOfSightClear(support, face, center)) {
return center;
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
double dSq = candidate.distanceToSqr(center);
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
private boolean isGoodClutchBlock(ItemStack stack) {
if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) return false;
Block block = blockItem.getBlock();
if (block instanceof FallingBlock) return false;
if (block instanceof TntBlock || block instanceof WebBlock || block instanceof BedBlock) return false;
if (block instanceof BaseEntityBlock || block instanceof DoorBlock || block instanceof TrapDoorBlock) return false;
if (block instanceof FenceBlock || block instanceof WallBlock || block instanceof SlabBlock || block instanceof StairBlock) return false;
return block.defaultBlockState().isCollisionShapeFullBlock(mc.level, BlockPos.ZERO);
}
}
