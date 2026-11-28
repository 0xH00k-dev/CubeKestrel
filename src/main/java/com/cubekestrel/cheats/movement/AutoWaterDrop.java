package com.cubekestrel.cheats.movement;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class AutoWaterDrop extends CheatModule {

    private final NumberSetting fallDistance = addSetting(
            new NumberSetting("Дистанция падения", 3.0, 15.0, 3.0, 0.2)
    );
    private final NumberSetting pickupDelay = addSetting(
            new NumberSetting("Задержка забора", 2.0, 15.0, 4.0, 1.0)
    );

    private final BooleanSetting useWater = addSetting(
            new BooleanSetting("Ведро воды", true)
    );
    private final BooleanSetting useSnow = addSetting(
            new BooleanSetting("Рыхлый снег", true)
    );
    private final BooleanSetting useBoats = addSetting(
            new BooleanSetting("Лодки", true)
    );
    private final BooleanSetting useCobweb = addSetting(
            new BooleanSetting("Паутина", true)
    );

    private final BooleanSetting autoPickup = addSetting(
            new BooleanSetting("Забирать воду/снег", true)
    );
    private final BooleanSetting useInventory = addSetting(
            new BooleanSetting("Брать из инвентаря", true)
    );
    private final BooleanSetting silentRotation = addSetting(
            new BooleanSetting("Скрытая наводка", true)
    );

    private boolean clutchPlaced = false;
    private Item usedClutchItem = null;
    private boolean usedBoat = false;
    private BlockPos placedBlockPos = null;
    private Vec3 pendingBoatTarget = null;
    private int previousSlot = -1;
    private int swappedInvSlot = -1;
    private int ticksSincePlaced = 0;

    public AutoWaterDrop() {
        super("AutoWaterDrop", "Ведро воды при падении", "Auto water bucket clutch");
    }

    @Override
    public void onEnable() {
        resetState();
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.getConnection() == null) return;



        if (clutchPlaced) {
            handlePostClutch();
            return;
        }

        if (mc.player.isInWater() || mc.player.getAbilities().flying) return;

        if (mc.player.fallDistance > 2.0 && swappedInvSlot == -1 && findClutchInRange(0, 9) == -1) {
            prepareClutchSlot();
        }

        if (mc.player.fallDistance >= fallDistance.getValue()) {
            int slot = findClutchInRange(0, 9);
            if (slot == -1 && useInventory.getValue()) {
                slot = prepareClutchSlot();
            }
            if (slot == -1) return;

            ItemStack stack = mc.player.getInventory().getItem(slot);
            boolean isBoatItem = stack.is(ItemTags.BOATS);
            boolean isBlockItem = stack.is(Items.POWDER_SNOW_BUCKET) || stack.is(Items.COBWEB);

            if (isBoatItem) {
                Vec3 boatSpot = findBoatSpot(5.0);
                if (boatSpot != null) {
                    if (previousSlot == -1) previousSlot = mc.player.getInventory().selected;
                    switchSlot(slot);
                    usedClutchItem = stack.getItem();
                    usedBoat = true;

                    performActionWithAim(boatSpot, () -> {
                        mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                        mc.player.swing(InteractionHand.MAIN_HAND);
                    });

                    tryEnterNearestBoat();
                    clutchPlaced = true;
                    ticksSincePlaced = 0;
                }
                return;
            }

            BlockPos targetBlock = findBestLandingBlock(4.5, isBlockItem);
            if (targetBlock != null) {
                BlockPos placePos = targetBlock.above();

                if (previousSlot == -1) {
                    previousSlot = mc.player.getInventory().selected;
                }
                switchSlot(slot);

                usedClutchItem = stack.getItem();
                usedBoat = false;
                placedBlockPos = placePos;

                Vec3 hitVec = new Vec3(
                        targetBlock.getX() + 0.5,
                        targetBlock.getY() + 1.0,
                        targetBlock.getZ() + 0.5
                );

                performActionWithAim(hitVec, () -> {
                    if (usedClutchItem == Items.WATER_BUCKET) {
                        mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                    } else {
                        BlockHitResult placeHit = new BlockHitResult(hitVec, Direction.UP, targetBlock, false);
                        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, placeHit);
                    }
                    mc.player.swing(InteractionHand.MAIN_HAND);
                });

                clutchPlaced = true;
                ticksSincePlaced = 0;
            }
        }
    }

    private void handlePostClutch() {
        ticksSincePlaced++;

        if (usedBoat) {
            if (!mc.player.isPassenger()) {
                tryEnterNearestBoat();
            }
            if (mc.player.isPassenger()) {
                mc.player.resetFallDistance();
                restoreInventoryAndSlot();
                resetState();
                return;
            }
            if (ticksSincePlaced >= 12) {
                restoreInventoryAndSlot();
                resetState();
            }
            return;
        }

        boolean isLiquidOrSnow = (usedClutchItem == Items.WATER_BUCKET || usedClutchItem == Items.POWDER_SNOW_BUCKET);
        if (!autoPickup.getValue() || !isLiquidOrSnow) {
            if (ticksSincePlaced >= 2) {
                restoreInventoryAndSlot();
                resetState();
            }
            return;
        }

        if (ticksSincePlaced > 45) {
            restoreInventoryAndSlot();
            resetState();
            return;
        }

        ItemStack handItem = mc.player.getMainHandItem();

        if (ticksSincePlaced >= 2 && (handItem.is(Items.WATER_BUCKET) || handItem.is(Items.POWDER_SNOW_BUCKET))) {
            restoreInventoryAndSlot();
            resetState();
            return;
        }

        int delay = (int) pickupDelay.getValue();
        if (ticksSincePlaced >= delay && (mc.player.onGround() || mc.player.isInWater() || mc.player.isInPowderSnow)) {
            if (handItem.is(Items.BUCKET) && placedBlockPos != null && ticksSincePlaced % 2 == 0) {
                Vec3 targetVec = new Vec3(
                        placedBlockPos.getX() + 0.5,
                        placedBlockPos.getY() + 1.0,
                        placedBlockPos.getZ() + 0.5
                );
                if (mc.player.getEyePosition().distanceTo(targetVec) <= 4.5) {
                    performActionWithAim(targetVec, () -> {
                        if (usedClutchItem == Items.WATER_BUCKET) {
                            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                        } else if (usedClutchItem == Items.POWDER_SNOW_BUCKET
                                && mc.level.getBlockState(placedBlockPos).is(Blocks.POWDER_SNOW)) {
                            BlockHitResult pickupHit = new BlockHitResult(targetVec, Direction.UP, placedBlockPos, false);
                            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, pickupHit);
                        }
                        mc.player.swing(InteractionHand.MAIN_HAND);
                    });
                }
            }
        }
    }

    private BlockPos findBestLandingBlock(double maxEyeReach, boolean requireEmptySpaceAbove) {
        Vec3 eyePos = mc.player.getEyePosition();
        Vec3 feetPos = mc.player.position();
        AABB playerBox = mc.player.getBoundingBox();

        int minX = Mth.floor(feetPos.x - 0.45);
        int maxX = Mth.floor(feetPos.x + 0.45);
        int minZ = Mth.floor(feetPos.z - 0.45);
        int maxZ = Mth.floor(feetPos.z + 0.45);

        int maxY = Mth.floor(feetPos.y);
        int minY = Mth.floor(feetPos.y - 3.6);

        BlockPos bestPos = null;
        double bestScore = Double.MAX_VALUE;

        for (int y = maxY; y >= minY; y--) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = mc.level.getBlockState(pos);

                    if (state.getCollisionShape(mc.level, pos).isEmpty()) continue;

if (state.is(Blocks.WATER) || state.is(Blocks.COBWEB)
|| state.is(Blocks.HAY_BLOCK) || state.is(Blocks.SLIME_BLOCK)
|| state.is(Blocks.POWDER_SNOW)) {
return null;
}
BlockPos abovePos = pos.above();
BlockState aboveState = mc.level.getBlockState(abovePos);
if (!aboveState.canBeReplaced()) continue;
if (requireEmptySpaceAbove && playerBox.intersects(new AABB(abovePos))) continue;
Vec3 topCenter = new Vec3(x + 0.5, y + 1.0, z + 0.5);
if (eyePos.distanceTo(topCenter) > maxEyeReach) continue;
BlockHitResult ray = mc.level.clip(new ClipContext(
eyePos,
topCenter.add(0, -0.02, 0),
ClipContext.Block.COLLIDER,
ClipContext.Fluid.NONE,
mc.player
));
if (ray.getType() == HitResult.Type.BLOCK && !ray.getBlockPos().equals(pos)) {
continue;
}
double verticalDist = Math.max(0.0, feetPos.y - (y + 1.0));
double horizDistSq = Math.pow(topCenter.x - feetPos.x, 2) + Math.pow(topCenter.z - feetPos.z, 2);
double score = verticalDist * 10.0 + horizDistSq;
if (score < bestScore) {
bestScore = score;
bestPos = pos;
}
}
}
}
return bestPos;
}
private void tryEnterNearestBoat() {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        AABB searchBox = mc.player.getBoundingBox().inflate(5.0);
        List<Entity> boats = mc.level.getEntities(mc.player, searchBox, e -> e instanceof Boat && e.isAlive());
        if (boats.isEmpty()) return;

        Entity nearest = boats.get(0);
        double bestDistSq = mc.player.distanceToSqr(nearest);
        for (int i = 1; i < boats.size(); i++) {
            double dSq = mc.player.distanceToSqr(boats.get(i));
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                nearest = boats.get(i);
            }
        }

        mc.gameMode.interact(mc.player, nearest, InteractionHand.MAIN_HAND);
        if (mc.player.isPassenger()) {
            mc.player.resetFallDistance();
        }
    }

    private Vec3 findBoatSpot(double maxEyeReach) {
        Vec3 eyePos = mc.player.getEyePosition();
        Vec3 feetPos = mc.player.position();
        double fallSpeed = Math.max(0.0, -mc.player.getDeltaMovement().y);
        double scanDown = Mth.clamp(3.6 + fallSpeed * 1.35, 3.6, 5.2);

        float yawRad = mc.player.getYRot() * Mth.DEG_TO_RAD;
        double[] radii = {0.55, 0.95, 1.35, 1.75};
        for (double dist : radii) {
            for (int i = 0; i < 8; i++) {
                double angle = yawRad + i * (Math.PI / 4.0);
                double ox = -Math.sin(angle) * dist;
                double oz = Math.cos(angle) * dist;
                Vec3 pt = feetPos.add(ox, 0, oz);
                BlockHitResult downHit = mc.level.clip(new ClipContext(
                        pt.add(0, 1.0, 0),
                        pt.subtract(0, scanDown, 0),
                        ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.ANY,
                        mc.player
                ));
                if (downHit.getType() == HitResult.Type.BLOCK) {
                    Vec3 hitLoc = downHit.getLocation();
                    if (eyePos.distanceTo(hitLoc) > maxEyeReach) continue;
                    BlockHitResult eyeRay = mc.level.clip(new ClipContext(
                            eyePos,
                            hitLoc.add(0, -0.02, 0),
                            ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.ANY,
                            mc.player
                    ));
                    if (eyeRay.getType() == HitResult.Type.BLOCK && eyePos.distanceTo(eyeRay.getLocation()) <= maxEyeReach) {
                        AABB boatBox = new AABB(
                                hitLoc.x - 0.65, hitLoc.y + 0.05, hitLoc.z - 0.65,
                                hitLoc.x + 0.65, hitLoc.y + 0.55, hitLoc.z + 0.65
                        );
                        if (mc.level.noCollision(mc.player, boatBox)) {
                            return eyeRay.getLocation();
                        }
                    }
                }
            }
        }
        return null;
    }

    private void performActionWithAim(Vec3 target, Runnable action) {
Vec3 eyePos = mc.player.getEyePosition();
double dx = target.x - eyePos.x;
double dy = target.y - eyePos.y;
double dz = target.z - eyePos.z;
double distXZ = Math.sqrt(dx * dx + dz * dz);
float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
float targetPitch = (float) -(Mth.atan2(dy, distXZ) * Mth.RAD_TO_DEG);
float oldYaw = mc.player.getYRot();
float oldPitch = mc.player.getXRot();
mc.player.setYRot(targetYaw);
mc.player.setXRot(targetPitch);
mc.getConnection().send(new ServerboundMovePlayerPacket.Rot(targetYaw, targetPitch, mc.player.onGround()));
action.run();
if (silentRotation.getValue()) {
mc.player.setYRot(oldYaw);
mc.player.setXRot(oldPitch);
}
}
private int prepareClutchSlot() {
int hotbarSlot = findClutchInRange(0, 9);
if (hotbarSlot != -1) return hotbarSlot;
if (useInventory.getValue() && mc.player.containerMenu != null) {
int invSlot = findClutchInRange(9, 36);
if (invSlot != -1) {
int targetHotbar = mc.player.getInventory().selected;
mc.gameMode.handleInventoryMouseClick(
mc.player.containerMenu.containerId,
invSlot,
targetHotbar,
ClickType.SWAP,
mc.player
);
swappedInvSlot = invSlot;
return targetHotbar;
}
}
return -1;
}
private int findClutchInRange(int start, int end) {
if (useWater.getValue()) {
for (int i = start; i < end; i++) {
if (mc.player.getInventory().getItem(i).is(Items.WATER_BUCKET)) return i;
}
}
if (useSnow.getValue()) {
for (int i = start; i < end; i++) {
if (mc.player.getInventory().getItem(i).is(Items.POWDER_SNOW_BUCKET)) return i;
}
}
if (useBoats.getValue()) {
for (int i = start; i < end; i++) {
if (mc.player.getInventory().getItem(i).is(ItemTags.BOATS)) return i;
}
}
if (useCobweb.getValue()) {
for (int i = start; i < end; i++) {
if (mc.player.getInventory().getItem(i).is(Items.COBWEB)) return i;
}
}
return -1;
}
private void restoreInventoryAndSlot() {
if (swappedInvSlot != -1 && mc.player != null && mc.player.containerMenu != null) {
int currentHotbar = mc.player.getInventory().selected;
mc.gameMode.handleInventoryMouseClick(
mc.player.containerMenu.containerId,
swappedInvSlot,
currentHotbar,
ClickType.SWAP,
mc.player
);
}
if (previousSlot != -1) {
switchSlot(previousSlot);
}
}
private void switchSlot(int slot) {
if (mc.player.getInventory().selected != slot) {
mc.player.getInventory().selected = slot;
mc.getConnection().send(new ServerboundSetCarriedItemPacket(slot));
}
}
private void resetState() {
clutchPlaced = false;
usedClutchItem = null;
usedBoat = false;
placedBlockPos = null;
pendingBoatTarget = null;
previousSlot = -1;
swappedInvSlot = -1;
ticksSincePlaced = 0;
}
@Override
public void onDisable() {
resetState();
}
}
