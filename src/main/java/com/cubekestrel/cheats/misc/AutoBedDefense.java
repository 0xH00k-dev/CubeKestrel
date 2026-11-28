package com.cubekestrel.cheats.misc;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import com.cubekestrel.utils.RotationManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AutoBedDefense extends CheatModule {

    private final NumberSetting placeDelay = addSetting(
            new NumberSetting("Задержка (тики)", 1.0, 5.0, 1.0, 1.0)
    );
    private final BooleanSetting autoWalk = addSetting(
            new BooleanSetting("Авто-обход кровати", true)
    );
    private final BooleanSetting silentRotation = addSetting(
            new BooleanSetting("Скрытая наводка", true)
    );

    private final List<BlockPos> targetPositions = new ArrayList<>();
    private Vec3 bedCenter = null;
    private int currentLayerNum = 1;
    private int timer = 0;
    private int placedCount = 0;
    private int stuckTicks = 0;
    private boolean walkingByMod = false;

    private boolean awaitingConfirm = false;
    private int pendingLayer = 0;
    private int pendingNeeded = 0;
    private Item pendingItem = null;
    private long confirmExpireTime = 0L;

    public AutoBedDefense() {
        super("AutoBedDefense", "Авто-застройка кровати", "Auto-build bed defense");
    }

    @Override
    public void onEnable() {
        timer = 0;
        placedCount = 0;
        stuckTicks = 0;

        if (mc.player == null || mc.level == null) {
            resetConfirm();
            setEnabled(false);
            return;
        }

        ItemStack handStack = mc.player.getMainHandItem();
        if (!isValidDefenseBlock(handStack)) {
            sendChat("§c[CubeKestrel] §fВозьмите в руку строительные блоки!");
            resetConfirm();
            setEnabled(false);
            return;
        }

        boolean isSecondPress = awaitingConfirm
                && System.currentTimeMillis() <= confirmExpireTime
                && handStack.getItem() == pendingItem;

        if (!isSecondPress) {
            int nextLayer = findNextLayerToBuild();
            if (nextLayer == -1) {
                sendChat("§e[CubeKestrel] §fКровать не найдена рядом.");
                resetConfirm();
                setEnabled(false);
                return;
            }

            int needed = countEmptyTargets();
            int available = countItemInHotbar(handStack.getItem());
            String blockName = handStack.getHoverName().getString();

            if (available < needed) {
                int missing = needed - available;
                sendChat("§c[CubeKestrel] §fСлой §e#" + nextLayer + "§f (§e" + blockName + "§f): нужно §e"
                        + needed + " шт.§f, в руке §c" + available + " шт. §c(не хватает " + missing + ")");
                resetConfirm();
                setEnabled(false);
                return;
            }

            awaitingConfirm = true;
            pendingLayer = nextLayer;
            pendingNeeded = needed;
            pendingItem = handStack.getItem();
            confirmExpireTime = System.currentTimeMillis() + 10000L;

            sendChat("§e[CubeKestrel] §fСлой §a#" + nextLayer + "§f: будет потрачено §e" + needed
                    + " шт. §f(в руке: §a" + available + " шт.§f). §bНажмите кнопку ещё раз для подтверждения!");

            super.setEnabled(false);
            return;
        }

        int available = countItemInHotbar(handStack.getItem());
        if (available < pendingNeeded) {
            sendChat("§c[CubeKestrel] §fНедостаточно блоков для слоя #" + pendingLayer + "!");
            resetConfirm();
            setEnabled(false);
            return;
        }

        currentLayerNum = pendingLayer;
        awaitingConfirm = false;
        sendChat("§a[CubeKestrel] §fСтрою слой §e#" + pendingLayer + "§f...");
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.getConnection() == null) return;

        if (timer > 0) {
            timer--;
            return;
        }

        ItemStack handStack = mc.player.getMainHandItem();
        if (!isValidDefenseBlock(handStack) || (pendingItem != null && handStack.getItem() != pendingItem)) {
            int nextSlot = findItemInHotbar(pendingItem);
            if (nextSlot != -1) {
                mc.player.getInventory().selected = nextSlot;
                mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(nextSlot));
            } else {
                releaseMovement();
                sendChat("§c[CubeKestrel] §fБлоки закончились! Поставлено: §e" + placedCount + " шт.");
                setEnabled(false);
                return;
            }
        }

        // 1. Сначала пробуем поставить ЛЮБОЙ доступный блок из текущего слоя с текущей позиции!
        BlockPos placeableNow = findPlaceableBlockNow();
        if (placeableNow != null) {
            if (tryPlaceAt(placeableNow)) {
                releaseMovement();
                placedCount++;
                stuckTicks = 0;
                timer = (int) Math.round(placeDelay.getValue());
                return;
            }
        }

        // 2. Если с текущей позиции ничего не ставится — проверяем, остались ли вообще пустые блоки
        BlockPos nextPos = findBestNextBlock();
        if (nextPos == null) {
            releaseMovement();
            sendChat("§a[CubeKestrel] §fСлой #" + currentLayerNum + " построен! Потрачено: §e" + placedCount + " шт.");
            setEnabled(false);
            return;
        }

        // 3. Если игрок стоит внутри целевого блока — отходим от центра кровати
        if (mc.player.getBoundingBox().intersects(new AABB(nextPos))) {
            if (autoWalk.getValue() && bedCenter != null) {
                Vec3 away = mc.player.position().subtract(bedCenter);
                if (away.horizontalDistanceSqr() < 0.01) away = new Vec3(1, 0, 0);
                moveDirectlyTo(mc.player.position().add(away.normalize().scale(1.5)), false);
            }
            stuckTicks++;
            if (stuckTicks > 60) {
                releaseMovement();
                setEnabled(false);
            }
            return;
        }

        // 4. Если блок высоко на крыше (4+ слой) — забираемся на саму пирамиду; иначе обходим по орбите
        if (autoWalk.getValue() && bedCenter != null) {
            if (nextPos.getY() >= bedCenter.y + 2.5) {
                moveDirectlyTo(Vec3.atCenterOf(nextPos), true);
            } else {
                orbitAroundBedTowards(Vec3.atCenterOf(nextPos));
            }
            stuckTicks++;
            if (stuckTicks > 90) {
                releaseMovement();
                sendChat("§e[CubeKestrel] §fНе удалось обойти препятствие. Построено: §e" + placedCount + " шт.");
                setEnabled(false);
            }
        }
    }

    // Ищет блок из списка, который можно поставить прямо сейчас без ходьбы
    private BlockPos findPlaceableBlockNow() {
        BlockPos best = null;
        int lowestY = Integer.MAX_VALUE;

        for (BlockPos pos : targetPositions) {
            if (!mc.level.getBlockState(pos).canBeReplaced()) continue;
            if (mc.player.getBoundingBox().intersects(new AABB(pos))) continue;

            if (canPlaceAt(pos) && pos.getY() < lowestY) {
                lowestY = pos.getY();
                best = pos;
            }
        }
        return best;
    }

    private BlockPos findBestNextBlock() {
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        Vec3 eyePos = mc.player.getEyePosition();

        for (BlockPos pos : targetPositions) {
            if (!mc.level.getBlockState(pos).canBeReplaced()) continue;
            double dist = eyePos.distanceTo(Vec3.atCenterOf(pos));
            double score = pos.getY() * 20.0 + dist;
            if (score < bestScore) {
                bestScore = score;
                best = pos;
            }
        }
        return best;
    }

    // Движение по касательной (орбите) вокруг центра кровати, чтобы не врезаться в купол
    private void orbitAroundBedTowards(Vec3 targetBlock) {
        Vec3 pPos = mc.player.position();
        Vec3 toPlayer = new Vec3(pPos.x - bedCenter.x, 0, pPos.z - bedCenter.z);
        Vec3 toTarget = new Vec3(targetBlock.x - bedCenter.x, 0, targetBlock.z - bedCenter.z);

        double desiredRadius = currentLayerNum + 1.65;
        double currentRadius = toPlayer.length();

        if (currentRadius < 0.1) {
            moveDirectlyTo(pPos.add(desiredRadius, 0, 0), false);
            return;
        }

        Vec3 radialDir = toPlayer.normalize();
        // Касательный вектор (по часовой стрелке)
        Vec3 tangentCW = new Vec3(-radialDir.z, 0, radialDir.x);

        // Выбираем направление обхода (по или против часовой), которое ближе к цели
        double side = tangentCW.dot(toTarget);
        Vec3 orbitDir = side >= 0 ? tangentCW : tangentCW.scale(-1.0);

        // Корректируем дистанцию до орбиты desiredRadius
        double radiusError = desiredRadius - currentRadius;
        Vec3 moveVec = orbitDir.add(radialDir.scale(Mth.clamp(radiusError, -0.8, 0.8))).normalize();

        moveDirectlyTo(pPos.add(moveVec.scale(1.5)), targetBlock.y > bedCenter.y + 1.5);
    }

    private void moveDirectlyTo(Vec3 point, boolean allowJumpForHighBlock) {
        Vec3 playerPos = mc.player.position();
        double dx = point.x - playerPos.x;
        double dz = point.z - playerPos.z;

        float moveYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
        mc.player.setYRot(moveYaw);
        mc.options.keyUp.setDown(true);


if ((mc.player.horizontalCollision || allowJumpForHighBlock) && mc.player.onGround()) {
mc.player.jumpFromGround();
}
walkingByMod = true;
}
private void releaseMovement() {
if (walkingByMod && mc.options != null) {
mc.options.keyUp.setDown(false);
walkingByMod = false;
}
}
private int findNextLayerToBuild() {
targetPositions.clear();
bedCenter = null;
BlockPos playerPos = mc.player.blockPosition();
List<BlockPos> bedParts = new ArrayList<>();
for (int x = -10; x <= 10; x++) {
for (int y = -5; y <= 5; y++) {
for (int z = -10; z <= 10; z++) {
BlockPos p = playerPos.offset(x, y, z);
if (mc.level.getBlockState(p).getBlock() instanceof BedBlock) {
bedParts.add(p);
}
}
}
}
if (bedParts.isEmpty()) return -1;
double cx = 0, cy = 0, cz = 0;
int minBedY = Integer.MAX_VALUE;
for (BlockPos bp : bedParts) {
cx += bp.getX() + 0.5;
cy += bp.getY();
cz += bp.getZ() + 0.5;
if (bp.getY() < minBedY) minBedY = bp.getY();
}
bedCenter = new Vec3(cx / bedParts.size(), cy / bedParts.size(), cz / bedParts.size());
Set<BlockPos> visited = new HashSet<>(bedParts);
List<BlockPos> currentShell = new ArrayList<>(bedParts);
for (int layer = 1; layer <= 10; layer++) {
Set<BlockPos> nextShellSet = new HashSet<>();
for (BlockPos pos : currentShell) {
for (Direction dir : Direction.values()) {
BlockPos adj = pos.relative(dir);
if (adj.getY() < minBedY) continue;
if (!visited.contains(adj)) {
visited.add(adj);
nextShellSet.add(adj);
}
}
}
List<BlockPos> sortedLayer = new ArrayList<BlockPos>(nextShellSet);
sortedLayer.sort((BlockPos a, BlockPos b) -> Integer.compare(a.getY(), b.getY()));
boolean hasEmpty = false;
for (BlockPos p : sortedLayer) {
if (mc.level.getBlockState(p).canBeReplaced()) {
hasEmpty = true;
break;
}
}
if (hasEmpty) {
targetPositions.addAll(sortedLayer);
return layer;
}
currentShell = sortedLayer;
}
return -1;
}
private int countEmptyTargets() {
int count = 0;
for (BlockPos pos : targetPositions) {
if (mc.level.getBlockState(pos).canBeReplaced()) {
count++;
}
}
return count;
}
private boolean canPlaceAt(BlockPos placePos) {
return findSupportDir(placePos) != null;
}
private Direction findSupportDir(BlockPos placePos) {
Direction[] dirs = {Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP};
Direction bestDir = null;
for (Direction dir : dirs) {
BlockPos neighbor = placePos.relative(dir);
BlockState nState = mc.level.getBlockState(neighbor);
if (!nState.isAir() && !nState.canBeReplaced()) {
Direction placeFace = dir.getOpposite();
Vec3 hitVec = Vec3.atCenterOf(neighbor).add(
placeFace.getStepX() * 0.5,
placeFace.getStepY() * 0.5,
placeFace.getStepZ() * 0.5
);
if (mc.player.getEyePosition().distanceTo(hitVec) <= 4.3) {
if (!(nState.getBlock() instanceof BedBlock)) {
return dir;
} else if (bestDir == null) {
bestDir = dir;
}
}
}
}
return bestDir;
}
private boolean tryPlaceAt(BlockPos placePos) {
if (mc.player.getBoundingBox().intersects(new AABB(placePos))) {
return false;
}
Direction bestDir = findSupportDir(placePos);
if (bestDir != null) {
BlockPos neighbor = placePos.relative(bestDir);
Direction placeFace = bestDir.getOpposite();
Vec3 hitVec = Vec3.atCenterOf(neighbor).add(
placeFace.getStepX() * 0.5,
placeFace.getStepY() * 0.5,
placeFace.getStepZ() * 0.5
);
performPlaceWithAim(hitVec, neighbor, placeFace);
return true;
}
return false;
}
private void performPlaceWithAim(Vec3 target, BlockPos neighbor, Direction face) {
Vec3 eyePos = mc.player.getEyePosition();
double dx = target.x - eyePos.x;
double dy = target.y - eyePos.y;
double dz = target.z - eyePos.z;
double distXZ = Math.sqrt(dx * dx + dz * dz);
float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
float targetPitch = (float) -(Mth.atan2(dy, distXZ) * Mth.RAD_TO_DEG);
RotationManager.setRotation(targetYaw, targetPitch, 2);
if (!silentRotation.getValue()) {
mc.player.setYRot(targetYaw);
mc.player.setXRot(targetPitch);
}
boolean isBed = mc.level.getBlockState(neighbor).getBlock() instanceof BedBlock;
boolean wasSneaking = mc.player.isShiftKeyDown();
if (isBed && !wasSneaking) {
mc.player.setShiftKeyDown(true);
mc.getConnection().send(new ServerboundPlayerCommandPacket(mc.player, ServerboundPlayerCommandPacket.Action.PRESS_SHIFT_KEY));
}
BlockHitResult hitResult = new BlockHitResult(target, face, neighbor, false);
mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hitResult);
mc.player.swing(InteractionHand.MAIN_HAND);
if (isBed && !wasSneaking) {
mc.player.setShiftKeyDown(false);
mc.getConnection().send(new ServerboundPlayerCommandPacket(mc.player, ServerboundPlayerCommandPacket.Action.RELEASE_SHIFT_KEY));
}
}
private boolean isValidDefenseBlock(ItemStack stack) {
if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) return false;
Block b = blockItem.getBlock();
return b != Blocks.TNT && b != Blocks.COBWEB && b != Blocks.SAND && b != Blocks.GRAVEL;
}
private void sendChat(String msg) {
if (mc.player != null) {
mc.player.displayClientMessage(Component.literal(msg), false);
}
}
private void resetConfirm() {
awaitingConfirm = false;
pendingLayer = 0;
pendingNeeded = 0;
pendingItem = null;
confirmExpireTime = 0L;
}
@Override
public void onDisable() {
releaseMovement();
if (!awaitingConfirm) {
targetPositions.clear();
}
timer = 0;
placedCount = 0;
stuckTicks = 0;
}
    private int countItemInHotbar(Item item) {
        if (item == null || mc.player == null) return 0;
        int total = 0;
        for (int i = 0; i < 9; i++) {
            ItemStack st = mc.player.getInventory().getItem(i);
            if (st.getItem() == item) total += st.getCount();
        }
        return total;
    }

    private int findItemInHotbar(Item item) {
        if (item == null || mc.player == null) return -1;
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).getItem() == item) return i;
        }
        return -1;
    }
}
