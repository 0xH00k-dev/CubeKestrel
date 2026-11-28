package com.cubekestrel.cheats.render;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import java.util.*;

public class BedRadar extends CheatModule {

    private final NumberSetting scanRadius = addSetting(new NumberSetting("Scan Radius", 20.0, 140.0, 110.0, 10.0));
    private final NumberSetting pathDistance = addSetting(new NumberSetting("Path Distance", 8.0, 35.0, 20.0, 1.0));
    private final BooleanSetting showLayers = addSetting(new BooleanSetting("Defense Layer Icons", true));
    private final BooleanSetting showBreakPath = addSetting(new BooleanSetting("Shortest Break Path", true));
    private final BooleanSetting drawBox = addSetting(new BooleanSetting("3D Bed Box", true));

    private static boolean eventRegistered = false;
    private final List<BedInfo> cachedBeds = new ArrayList<>();
    private int scanTimer = 0;

    private Matrix4f lastProjMatrix = new Matrix4f();
    private Matrix4f lastViewMatrix = new Matrix4f();
    private Vec3 lastCamPos = Vec3.ZERO;

    public BedRadar() {
        super("BedRadar", "Locate beds, block icons and shortest break path", "Bed ESP with block icons and shortest break path");
        if (!eventRegistered) {
            eventRegistered = true;
            WorldRenderEvents.AFTER_TRANSLUCENT.register(this::onWorldRender);
            HudRenderCallback.EVENT.register(this::onHudRender);
        }
    }

    @Override
    public void onTick() {
        if (!isEnabled() || mc.player == null || mc.level == null) return;

        if (scanTimer > 0) {
            scanTimer--;
            return;
        }
        scanTimer = 10;

        cachedBeds.clear();
        int r = (int) Math.round(scanRadius.getValue());
        BlockPos center = mc.player.blockPosition();
        Set<BlockPos> visited = new HashSet<>();
        double maxPathDistSq = pathDistance.getValue() * pathDistance.getValue();

        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -25; dy <= 25; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos pos = center.offset(dx, dy, dz);
                    if (visited.contains(pos)) continue;

                    BlockState state = mc.level.getBlockState(pos);
                    if (state.getBlock() instanceof BedBlock) {
                        Direction facing = state.getValue(BedBlock.FACING);
                        BedPart part = state.getValue(BedBlock.PART);
                        BlockPos otherPos = (part == BedPart.FOOT) ? pos.relative(facing) : pos.relative(facing.getOpposite());

                        visited.add(pos);
                        visited.add(otherPos);

                        Vec3 mid = new Vec3(
                                (pos.getX() + otherPos.getX()) * 0.5 + 0.5,
                                pos.getY() + 0.56,
                                (pos.getZ() + otherPos.getZ()) * 0.5 + 0.5
                        );

                        // Всегда собираем иконки слоёв защиты (на любой дистанции сканера)
                        List<LayerIcon> layerIcons = analyzeDefenseIcons(pos, otherPos);
                        List<BlockPos> breakPath = Collections.emptyList();

                        // Минимальный путь прокопа строим ТОЛЬКО когда игрок в 20 блоках от кровати
                        if (showBreakPath.getValue() && mc.player.distanceToSqr(mid) <= maxPathDistSq) {
                            breakPath = findShortestBreakPath(pos, otherPos);
                        }

                        cachedBeds.add(new BedInfo(pos, otherPos, mid, layerIcons, breakPath));
                    }
                }
            }
        }
    }

    private List<LayerIcon> analyzeDefenseIcons(BlockPos p1, BlockPos p2) {
        List<LayerIcon> result = new ArrayList<>();
        Set<BlockPos> currentShell = new HashSet<>();
        currentShell.add(p1);
        currentShell.add(p2);
        Set<BlockPos> seen = new HashSet<>(currentShell);
        int baseY = p1.getY();

        for (int layer = 1; layer <= 4; layer++) {
            Set<BlockPos> nextShell = new HashSet<>();
            for (BlockPos cell : currentShell) {
                for (Direction dir : Direction.values()) {
                    if (dir == Direction.DOWN && cell.getY() <= baseY) continue;
                    BlockPos neighbor = cell.relative(dir);
                    if (!seen.contains(neighbor)) {
                        seen.add(neighbor);
                        nextShell.add(neighbor);
                    }
                }
            }
            if (nextShell.isEmpty()) break;

            int solidCount = 0;
            Map<Item, Integer> itemCounts = new HashMap<>();
            for (BlockPos shellPos : nextShell) {
                BlockState st = mc.level.getBlockState(shellPos);
                Item item = classifyDefenseItem(st);
                if (item != null && item != Items.AIR) {
                    solidCount++;
                    itemCounts.put(item, itemCounts.getOrDefault(item, 0) + 1);
                }
            }
            if (solidCount == 0) break;

            Item dominant = Items.WHITE_WOOL;
            int maxCnt = -1;
            for (Map.Entry<Item, Integer> e : itemCounts.entrySet()) {
                if (e.getValue() > maxCnt) {
                    maxCnt = e.getValue();
                    dominant = e.getKey();
                }
            }

            boolean isPartial = solidCount < nextShell.size();
            result.add(new LayerIcon(dominant, new ItemStack(dominant), isPartial));
            currentShell = nextShell;
        }
        return result;
    }

    private Item getSlabForItem(Item item) {
        if (item == Items.WATER_BUCKET) return Items.WATER_BUCKET;
        if (item == Items.OBSIDIAN) return Items.BLACKSTONE_SLAB;
        if (item == Items.END_STONE) return Items.END_STONE_BRICK_SLAB;
        if (item == Items.OAK_PLANKS) return Items.OAK_SLAB;
        if (item == Items.TERRACOTTA) return Items.SMOOTH_RED_SANDSTONE_SLAB;
        if (item == Items.WHITE_WOOL) return Items.SMOOTH_QUARTZ_SLAB;
        if (item == Items.GLASS) return Items.DAYLIGHT_DETECTOR;
        return Items.STONE_SLAB;
    }

    private Item classifyDefenseItem(BlockState st) {
        if (st.isAir()) return null;
        Block b = st.getBlock();

        if (b == Blocks.WATER) return Items.WATER_BUCKET;
        if (st.canBeReplaced()) return null;
        if (b == Blocks.OBSIDIAN || b == Blocks.CRYING_OBSIDIAN) return Items.OBSIDIAN;
        if (b == Blocks.END_STONE) return Items.END_STONE;
        if (st.is(BlockTags.PLANKS) || st.is(BlockTags.LOGS)) return Items.OAK_PLANKS;
        if (b == Blocks.GLASS || b instanceof StainedGlassBlock || b == Blocks.TINTED_GLASS) return Items.GLASS;
        return b.asItem();
    }

    private List<BlockPos> findShortestBreakPath(BlockPos bed1, BlockPos bed2) {
        if (mc.player == null || mc.level == null) return Collections.emptyList();

        int minX = Math.min(bed1.getX(), bed2.getX()) - 5;
        int maxX = Math.max(bed1.getX(), bed2.getX()) + 5;
        int minY = bed1.getY();
        int maxY = bed1.getY() + 6;
        int minZ = Math.min(bed1.getZ(), bed2.getZ()) - 5;
        int maxZ = Math.max(bed1.getZ(), bed2.getZ()) + 5;

        Map<BlockPos, Double> dist = new HashMap<>();
        Map<BlockPos, BlockPos> parent = new HashMap<>();
        PriorityQueue<PathNode> pq = new PriorityQueue<>(Comparator.comparingDouble(n -> n.cost));

        dist.put(bed1, 0.0);
        dist.put(bed2, 0.0);
        pq.add(new PathNode(bed1, 0.0));
        pq.add(new PathNode(bed2, 0.0));

        Vec3 playerEye = mc.player.getEyePosition();
        BlockPos bestExitAir = null;
        double bestTotalCost = Double.MAX_VALUE;

        while (!pq.isEmpty()) {
            PathNode cur = pq.poll();
            if (cur.cost > dist.getOrDefault(cur.pos, Double.MAX_VALUE)) continue;

            BlockState curState = mc.level.getBlockState(cur.pos);
            boolean isBed = cur.pos.equals(bed1) || cur.pos.equals(bed2);

            if (!isBed && (curState.isAir() || curState.canBeReplaced())) {
                double distToPlayer = Math.sqrt(playerEye.distanceToSqr(cur.pos.getX() + 0.5, cur.pos.getY() + 0.5, cur.pos.getZ() + 0.5));
                double totalScore = cur.cost + distToPlayer * 0.65;
                if (totalScore < bestTotalCost) {
                    bestTotalCost = totalScore;
                    bestExitAir = cur.pos;
                }
                continue;
            }

            for (Direction dir : Direction.values()) {
                BlockPos next = cur.pos.relative(dir);
                if (next.getX() < minX || next.getX() > maxX
                        || next.getY() < minY || next.getY() > maxY
                        || next.getZ() < minZ || next.getZ() > maxZ) {
                    continue;
                }

                double stepCost = getBlockBreakCost(next, bed1, bed2);
                if (stepCost >= 9999.0) continue;

                double newCost = cur.cost + stepCost;
                if (newCost < dist.getOrDefault(next, Double.MAX_VALUE)) {
                    dist.put(next, newCost);
                    parent.put(next, cur.pos);
                    pq.add(new PathNode(next, newCost));
                }
            }
        }

        if (bestExitAir == null) return Collections.emptyList();

        List<BlockPos> pathBlocks = new ArrayList<>();
        BlockPos step = parent.get(bestExitAir);
        while (step != null && !step.equals(bed1) && !step.equals(bed2)) {
            BlockState st = mc.level.getBlockState(step);
            if (!st.isAir() && !st.canBeReplaced()) {
                pathBlocks.add(step);
            }
            step = parent.get(step);
        }

        return pathBlocks;
    }

    private double getBlockBreakCost(BlockPos pos, BlockPos bed1, BlockPos bed2) {
        if (pos.equals(bed1) || pos.equals(bed2)) return 0.0;
        BlockState state = mc.level.getBlockState(pos);
        if (state.isAir() || state.canBeReplaced()) return 0.1;


float hardness = state.getDestroySpeed(mc.level, pos);
if (hardness < 0.0f) return 9999.0;
float bestSpeed = 1.0f;
if (mc.player != null) {
for (int slot = 0; slot < 9; slot++) {
ItemStack stack = mc.player.getInventory().getItem(slot);
if (!stack.isEmpty()) {
float s = stack.getDestroySpeed(state);
if (s > bestSpeed) {
bestSpeed = s;
}
}
}
}
return (hardness / bestSpeed) * 1.5 + 0.4;
}
private void onWorldRender(WorldRenderContext context) {
if (!isEnabled() || mc.player == null || mc.level == null) return;
Camera camera = context.camera();
lastCamPos = camera.getPosition();
lastProjMatrix = new Matrix4f(context.projectionMatrix());
Quaternionf invRot = new Quaternionf(camera.rotation()).conjugate();
lastViewMatrix = new Matrix4f().rotation(invRot);
if (cachedBeds.isEmpty()) return;
PoseStack poseStack = context.matrixStack();
if (poseStack == null) return;
poseStack.pushPose();
poseStack.translate(-lastCamPos.x, -lastCamPos.y, -lastCamPos.z);
RenderSystem.enableBlend();
RenderSystem.defaultBlendFunc();
RenderSystem.disableDepthTest();
RenderSystem.disableCull();
RenderSystem.setShader(GameRenderer::getPositionColorShader);
Tesselator tesselator = Tesselator.getInstance();
BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
Matrix4f matrix = poseStack.last().pose();
for (BedInfo bed : cachedBeds) {
if (drawBox.getValue()) {
double minX = Math.min(bed.p1.getX(), bed.p2.getX());
double minY = bed.p1.getY();
double minZ = Math.min(bed.p1.getZ(), bed.p2.getZ());
double maxX = Math.max(bed.p1.getX(), bed.p2.getX()) + 1.0;
double maxY = minY + 0.5625;
double maxZ = Math.max(bed.p1.getZ(), bed.p2.getZ()) + 1.0;
drawWireBox(buffer, matrix, (float) minX, (float) minY, (float) minZ, (float) maxX, (float) maxY, (float) maxZ, 1.0f, 0.25f, 0.30f, 1.0f);
}
if (showBreakPath.getValue() && !bed.breakPath.isEmpty()) {
int total = bed.breakPath.size();
for (int i = 0; i < total; i++) {
BlockPos bp = (BlockPos) bed.breakPath.get(i);
float progress = (float) i / Math.max(1, total - 1);
float r = 0.1f;
float g = 0.85f + 0.15f * progress;
float b = 1.0f - 0.65f * progress;
drawWireBox(
buffer, matrix,
bp.getX() + 0.04f, bp.getY() + 0.04f, bp.getZ() + 0.04f,
bp.getX() + 0.96f, bp.getY() + 0.96f, bp.getZ() + 0.96f,
r, g, b, 0.95f
);
}
}
}
MeshData mesh = buffer.build();
if (mesh != null) {
BufferUploader.drawWithShader(mesh);
}
RenderSystem.enableDepthTest();
RenderSystem.enableCull();
RenderSystem.disableBlend();
poseStack.popPose();
}
private void onHudRender(GuiGraphics graphics, DeltaTracker deltaTracker) {
if (!isEnabled() || !showLayers.getValue() || mc.player == null || mc.level == null || cachedBeds.isEmpty()) return;
int screenW = mc.getWindow().getGuiScaledWidth();
int screenH = mc.getWindow().getGuiScaledHeight();
for (BedInfo bed : cachedBeds) {
Vec3 labelPos = bed.center.add(0.0, 1.15, 0.0);
float relX = (float) (labelPos.x - lastCamPos.x);
float relY = (float) (labelPos.y - lastCamPos.y);
float relZ = (float) (labelPos.z - lastCamPos.z);
Vector4f pos4 = new Vector4f(relX, relY, relZ, 1.0f);
pos4.mul(lastViewMatrix);
pos4.mul(lastProjMatrix);
if (pos4.w <= 0.05f) continue;
float ndcX = pos4.x / pos4.w;
float ndcY = pos4.y / pos4.w;
if (Math.abs(ndcX) > 1.2f || Math.abs(ndcY) > 1.2f) continue;
int sx = (int) ((ndcX * 0.5f + 0.5f) * screenW);
int sy = (int) ((0.5f - ndcY * 0.5f) * screenH);
int distMeters = (int) Math.round(Math.sqrt(mc.player.distanceToSqr(bed.center)));
String distText = distMeters + "m";
int textW = mc.font.width(distText);
if (bed.layers.isEmpty()) {
int totalW = 18 + textW + 8;
int startX = sx - totalW / 2;
int startY = sy - 10;
graphics.fill(startX - 2, startY - 2, startX + totalW + 2, startY + 18, 0x90101218);
graphics.renderItem(new ItemStack(Items.RED_BED), startX, startY);
graphics.drawString(mc.font, distText, startX + 20, startY + 4, 0xFF55FF55, true);
} else {
int iconStep = 18;
int iconsWidth = bed.layers.size() * iconStep;
int totalW = iconsWidth + textW + 6;
int startX = sx - totalW / 2;
int startY = sy - 10;
graphics.fill(startX - 3, startY - 2, startX + totalW + 3, startY + 18, 0x95101218);
for (int i = 0; i < bed.layers.size(); i++) {
LayerIcon li = (LayerIcon) bed.layers.get(i);
int ix = startX + i * iconStep;
graphics.renderItem(li.stack, ix, startY);
if (li.partial) {
graphics.pose().pushPose(); graphics.pose().translate(0.0f, 0.0f, 300.0f); graphics.drawString(mc.font, "!", ix + 11, startY - 2, 0xFFFF3333, true); graphics.pose().popPose();
}
}
graphics.drawString(mc.font, distText, startX + iconsWidth + 3, startY + 4, 0xFFCCCCCC, true);
}
}
}
private void drawWireBox(BufferBuilder buffer, Matrix4f matrix, float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float r, float g, float b, float a) {
line(buffer, matrix, minX, minY, minZ, maxX, minY, minZ, r, g, b, a);
line(buffer, matrix, maxX, minY, minZ, maxX, minY, maxZ, r, g, b, a);
line(buffer, matrix, maxX, minY, maxZ, minX, minY, maxZ, r, g, b, a);
line(buffer, matrix, minX, minY, maxZ, minX, minY, minZ, r, g, b, a);
line(buffer, matrix, minX, maxY, minZ, maxX, maxY, minZ, r, g, b, a);
line(buffer, matrix, maxX, maxY, minZ, maxX, maxY, maxZ, r, g, b, a);
line(buffer, matrix, maxX, maxY, maxZ, minX, maxY, maxZ, r, g, b, a);
line(buffer, matrix, minX, maxY, maxZ, minX, maxY, minZ, r, g, b, a);
line(buffer, matrix, minX, minY, minZ, minX, maxY, minZ, r, g, b, a);
line(buffer, matrix, maxX, minY, minZ, maxX, maxY, minZ, r, g, b, a);
line(buffer, matrix, maxX, minY, maxZ, maxX, maxY, maxZ, r, g, b, a);
line(buffer, matrix, minX, minY, maxZ, minX, maxY, maxZ, r, g, b, a);
}
private void line(BufferBuilder buffer, Matrix4f matrix, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float b, float a) {
buffer.addVertex(matrix, x1, y1, z1).setColor(r, g, b, a);
buffer.addVertex(matrix, x2, y2, z2).setColor(r, g, b, a);
}
    private static class LayerIcon {
        final Item item;
        final ItemStack stack;
        final boolean partial;

        LayerIcon(Item item, ItemStack stack, boolean partial) {
            this.item = item;
            this.stack = stack;
            this.partial = partial;
        }
    }

    private static class PathNode {
        final BlockPos pos;
        final double cost;

        PathNode(BlockPos pos, double cost) {
            this.pos = pos;
            this.cost = cost;
        }
    }

    private static class BedInfo {
        final BlockPos p1;
        final BlockPos p2;
        final Vec3 center;
        final List layers;
        final List breakPath;

        BedInfo(BlockPos p1, BlockPos p2, Vec3 center, List layers, List breakPath) {
            this.p1 = p1;
            this.p2 = p2;
            this.center = center;
            this.layers = layers;
            this.breakPath = breakPath;
        }
    }
}
