package com.cubekestrel.cheats.render;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Quaternionf;
import org.joml.Vector4f;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public class Trajectories extends CheatModule {

    private final BooleanSetting showSelf = addSetting(new BooleanSetting("Свой прицел в руке", true));
    private final BooleanSetting showOthers = addSetting(new BooleanSetting("Чужие в полёте", true));
    private final BooleanSetting bows = addSetting(new BooleanSetting("Луки и стрелы", true));
    private final BooleanSetting crossbows = addSetting(new BooleanSetting("Арбалеты", true));
    private final BooleanSetting pearls = addSetting(new BooleanSetting("Эндер-жемчуг", true));
    private final BooleanSetting pearlLandings = addSetting(new BooleanSetting("Метка приземления перки", true));
    private final BooleanSetting snowballs = addSetting(new BooleanSetting("Снежки / яйца / зелья", true));

    private static Trajectories INSTANCE;
    private static boolean eventRegistered = false;
    private final Map<Integer, ActivePearl> activePearls = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<LandedPearl> landedPearls = new ConcurrentLinkedQueue<>();
    private Matrix4f lastProjMatrix = new Matrix4f();
    private Matrix4f lastViewMatrix = new Matrix4f();
    private Vec3 lastCamPos = Vec3.ZERO;

    public Trajectories() {
        super("Trajectories", "Траектория полёта снарядов", "Projectile landing trajectories");
        INSTANCE = this;
        if (!eventRegistered) {
            eventRegistered = true;
            WorldRenderEvents.AFTER_TRANSLUCENT.register(this::onWorldRender);
            HudRenderCallback.EVENT.register(this::onHudRender);
        }
    }

    public static boolean isTrajectoriesActive() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }

    private void onWorldRender(WorldRenderContext context) {
        if (!isEnabled() || mc.player == null || mc.level == null) return;

        Camera camera = context.camera();
        float partialTicks = context.tickCounter().getGameTimeDeltaPartialTick(true);
        Vec3 camPos = camera.getPosition();
        lastCamPos = camPos;
        lastProjMatrix = new Matrix4f(context.projectionMatrix());
        lastViewMatrix = new Matrix4f().rotation(new Quaternionf(camera.rotation()).conjugate());
        PoseStack poseStack = context.matrixStack();
        if (poseStack == null) return;

        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f matrix = poseStack.last().pose();

        boolean hasLines = false;

        // 1. Аккуратная траектория предмета в руке (выходит сбоку от руки, не загораживает прицел)
        if (showSelf.getValue()) {
            ItemStack stack = mc.player.getMainHandItem();
            if (!isSupportedHandItem(stack)) {
                stack = mc.player.getOffhandItem();
            }
            if (isSupportedHandItem(stack)) {
                if (true) {
                    List<SimParams> sims = getHandSimulations(stack, partialTicks);
                    for (SimParams sim : sims) {
                        // Смещаем старт чуть вправо от камеры, чтобы дуга красиво выходила из руки
                        Vec3 handOffset = Vec3.directionFromRotation(0.0f, mc.player.getViewYRot(partialTicks) + 90.0f).scale(0.34).subtract(0.0, 0.14, 0.0);
                        if (simulateAndDraw(buffer, matrix, sim, 0.15f, 0.92f, 1.0f, handOffset)) {
                            hasLines = true;
                        }
                    }
                }
            }
        }

        // 2. Траектории уже летящих в мире снарядов (своих и чужих)
        if (showOthers.getValue()) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (!(entity instanceof Projectile proj) || entity.onGround()) continue;
                if (!isEntityAllowed(proj)) continue;

                double gravity = getEntityGravity(proj);
                double drag = proj.isInWater() ? 0.6 : 0.99;
                SimParams sim = new SimParams(proj.position(), proj.getDeltaMovement(), gravity, drag);

                boolean isMine = proj.getOwner() == mc.player;
                float r = isMine ? 0.2f : 1.0f;
                float g = isMine ? 1.0f : 0.35f;
                float b = isMine ? 0.4f : 0.2f;

                if (simulateAndDraw(buffer, matrix, sim, r, g, b, Vec3.ZERO)) {
                    hasLines = true;
                }
            }
        }


        // 3. Чистый широкий 3D-круг в месте, куда приземлилась перка (без лишних вертикальных лучей)
        if (pearlLandings.getValue() && !landedPearls.isEmpty()) {
            long now = System.currentTimeMillis();
            Tesselator tess = Tesselator.getInstance();
            BufferBuilder qBuf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            boolean hasQuads = false;

            for (LandedPearl lp : landedPearls) {
                long age = now - lp.landedTime;
                if (age > 1400L) continue;

                float alpha = 1.0f - (age / 1400.0f);
                float px = (float) lp.pos.x, py = (float) lp.pos.y + 0.02f, pz = (float) lp.pos.z;

                float rOut = 0.55f;
                int segs = 40;

                for (int i = 0; !(i >= segs); i++) {
                    double a1 = (i * Math.PI * 2.0) / segs;
                    double a2 = ((i + 1) * Math.PI * 2.0) / segs;
                    float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                    float c2 = (float) Math.cos(a2), s2 = (float) Math.sin(a2);

                    // Полноценный заполненный неоновый круг от самого центра (px, py, pz) к краям
                    qBuf.addVertex(matrix, px, py, pz).setColor(0.10f, 0.95f, 1.0f, alpha * 0.65f);
                    qBuf.addVertex(matrix, px + c1 * rOut, py, pz + s1 * rOut).setColor(0.85f, 0.25f, 1.0f, alpha * 0.15f);
                    qBuf.addVertex(matrix, px + c2 * rOut, py, pz + s2 * rOut).setColor(0.85f, 0.25f, 1.0f, alpha * 0.15f);
                    qBuf.addVertex(matrix, px, py, pz).setColor(0.10f, 0.95f, 1.0f, alpha * 0.65f);

                    buffer.addVertex(matrix, px + c1 * rOut, py + 0.004f, pz + s1 * rOut).setColor(1.0f, 1.0f, 1.0f, alpha * 0.95f);
                    buffer.addVertex(matrix, px + c2 * rOut, py + 0.004f, pz + s2 * rOut).setColor(1.0f, 1.0f, 1.0f, alpha * 0.95f);
                }
                hasQuads = true;
                hasLines = true;
            }

            if (hasQuads) {
                MeshData qm = qBuf.build();
                if (qm != null) BufferUploader.drawWithShader(qm);
            }
        }

        if (hasLines) {
            MeshData mesh = buffer.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        }

        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private boolean simulateAndDraw(BufferBuilder lineBuf, Matrix4f matrix, SimParams sim, float baseR, float baseG, float baseB, Vec3 handOffset) {
        Vec3 pos = sim.pos;
        Vec3 vel = sim.vel;
        List<Vec3> points = new ArrayList<>();
        points.add(pos);

        Vec3 hitPoint = null;
        boolean hitEntityFlag = false;

        for (int step = 0; step < 160; step++) {
            Vec3 nextPos = pos.add(vel);
            BlockHitResult blockHit = mc.level.clip(new ClipContext(pos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
            if (blockHit.getType() != HitResult.Type.MISS) {
                hitPoint = blockHit.getLocation();
                points.add(hitPoint);
                break;
            }

            AABB searchBox = new AABB(pos, nextPos).inflate(0.3);
            Entity hitEntity = null;
            double closestDist = pos.distanceToSqr(nextPos);
            for (Entity e : mc.level.getEntities(mc.player, searchBox, ent -> ent.isPickable() && ent != mc.player)) {
                var opt = e.getBoundingBox().inflate(0.25).clip(pos, nextPos);
                if (opt.isPresent()) {
                    double d = pos.distanceToSqr(opt.get());
                    if (d < closestDist) {
                        closestDist = d;
                        hitEntity = e;
                        hitPoint = opt.get();
                    }
                }
            }
            if (hitEntity != null && hitPoint != null) {
                points.add(hitPoint);
                hitEntityFlag = true;
                break;
            }

            pos = nextPos;
            points.add(pos);
            vel = vel.scale(sim.drag).subtract(0.0, sim.gravity, 0.0);
            if (pos.y < mc.level.getMinBuildHeight()) break;
        }

        if (points.size() < 2) return false;

        float r1 = hitEntityFlag ? 1.0f : baseR, g1 = hitEntityFlag ? 0.20f : baseG, b1 = hitEntityFlag ? 0.30f : baseB;
        float r2 = hitEntityFlag ? 1.0f : 0.85f, g2 = hitEntityFlag ? 0.75f : 0.25f, b2 = hitEntityFlag ? 0.15f : 1.00f;

        int total = points.size() - 1;
        for (int i = 0; i < total; i++) {
            float t1 = (float) i / (float) total;
            float t2 = (float) (i + 1) / (float) total;

            float blend1 = (float) Math.pow(Math.max(0.0f, 1.0f - t1 * 3.5f), 2.0);
            float blend2 = (float) Math.pow(Math.max(0.0f, 1.0f - t2 * 3.5f), 2.0);

            Vec3 p1 = points.get(i).add(handOffset.scale(blend1));
            Vec3 p2 = points.get(i + 1).add(handOffset.scale(blend2));

            float cr1 = Mth.lerp(t1, r1, r2), cg1 = Mth.lerp(t1, g1, g2), cb1 = Mth.lerp(t1, b1, b2);
            float cr2 = Mth.lerp(t2, r1, r2), cg2 = Mth.lerp(t2, g1, g2), cb2 = Mth.lerp(t2, b1, b2);
            float fadeIn1 = Math.min(1.0f, t1 * 6.0f + 0.25f);
            float fadeIn2 = Math.min(1.0f, t2 * 6.0f + 0.25f);

            // Многослойная неоновая линия без конфликта второго BufferBuilder в Tesselator
            for (int layer = -1; layer <= 1; layer++) {
                float offY = layer * 0.012f;
                float offX = layer * 0.008f;
                float alpha = (layer == 0) ? 0.98f : 0.45f;
                lineBuf.addVertex(matrix, (float) p1.x + offX, (float) p1.y + offY, (float) p1.z).setColor(cr1, cg1, cb1, alpha * fadeIn1);
                lineBuf.addVertex(matrix, (float) p2.x + offX, (float) p2.y + offY, (float) p2.z).setColor(cr2, cg2, cb2, alpha * fadeIn2);
            }
        }

        if (hitPoint != null) {
            float hx = (float) hitPoint.x, hy = (float) hitPoint.y + 0.02f, hz = (float) hitPoint.z;
            float pulse = (float) (Math.sin((System.currentTimeMillis() % 1200L) / 1200.0 * Math.PI * 2.0) * 0.04);
            float rOut = (hitEntityFlag ? 0.40f : 0.32f) + pulse;

            int segs = 32;
            for (int i = 0; i < segs; i++) {
                double a1 = (i * Math.PI * 2.0) / segs;
                double a2 = ((i + 1) * Math.PI * 2.0) / segs;
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float c2 = (float) Math.cos(a2), s2 = (float) Math.sin(a2);

                for (int ring = 0; ring < 3; ring++) {
                    float rL = rOut - ring * 0.022f;
                    lineBuf.addVertex(matrix, hx + c1 * rL, hy, hz + s1 * rL).setColor(r2, g2, b2, 0.95f);
                    lineBuf.addVertex(matrix, hx + c2 * rL, hy, hz + s2 * rL).setColor(1.0f, 1.0f, 1.0f, 0.95f);
                }
            }
        }

        return true;
    }

    private boolean isSupportedHandItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        Item item = stack.getItem();
        if (item instanceof BowItem) return bows.getValue();
        if (item instanceof CrossbowItem) return crossbows.getValue() && CrossbowItem.isCharged(stack);
        if (item instanceof EnderpearlItem) return pearls.getValue();
        if (item instanceof SnowballItem || item instanceof EggItem || item instanceof ThrowablePotionItem || item instanceof ExperienceBottleItem) {
            return snowballs.getValue();
        }
        return false;
    }

    private boolean isEntityAllowed(Projectile proj) {
        if (proj instanceof AbstractArrow) return bows.getValue() || crossbows.getValue();
        if (proj instanceof ThrownEnderpearl) return pearls.getValue();
        if (proj instanceof Snowball || proj instanceof ThrownEgg || proj instanceof ThrownPotion || proj instanceof ThrownExperienceBottle) {
            return snowballs.getValue();
        }
        return false;
    }

    private double getEntityGravity(Projectile proj) {
        if (proj instanceof AbstractArrow) return 0.05;
        if (proj instanceof ThrownPotion || proj instanceof ThrownExperienceBottle) return 0.05;
        return 0.03; // Жемчуг, снежки, яйца
    }

    private List<SimParams> getHandSimulations(ItemStack stack, float partialTicks) {
        List<SimParams> list = new ArrayList<>();
        Item item = stack.getItem();

        float yaw = mc.player.getViewYRot(partialTicks);
        float pitch = mc.player.getViewXRot(partialTicks);
        Vec3 startPos = mc.player.getEyePosition(partialTicks).subtract(0.0, 0.1, 0.0);

        if (item instanceof BowItem) {
            float power = 1.0f;
            if (mc.player.isUsingItem()) {
                int useTicks = stack.getUseDuration(mc.player) - mc.player.getUseItemRemainingTicks();
                float f = (float) useTicks / 20.0f;
                f = (f * f + f * 2.0f) / 3.0f;
                power = Math.min(f, 1.0f);
                if (power < 0.1f) power = 0.1f;
            }

            list.add(createSim(startPos, yaw, pitch, power * 3.0f, 0.05));
        } else if (item instanceof CrossbowItem) {
            ChargedProjectiles charged = stack.get(DataComponents.CHARGED_PROJECTILES);
            float speed = (charged != null && charged.contains(Items.FIREWORK_ROCKET)) ? 1.6f : 3.15f;
            int count = (charged != null) ? charged.getItems().size() : 1;
            if (count > 1) {
                list.add(createSim(startPos, yaw - 10.0f, pitch, speed, 0.05));
                list.add(createSim(startPos, yaw, pitch, speed, 0.05));
                list.add(createSim(startPos, yaw + 10.0f, pitch, speed, 0.05));
            } else {
                list.add(createSim(startPos, yaw, pitch, speed, 0.05));
            }
        } else if (item instanceof ThrowablePotionItem || item instanceof ExperienceBottleItem) {
            list.add(createSim(startPos, yaw, pitch - 20.0f, 0.5f, 0.05));
        } else {
            // Жемчуг, снежки, яйца
            list.add(createSim(startPos, yaw, pitch, 1.5f, 0.03));
        }

        return list;
    }

    private SimParams createSim(Vec3 pos, float yaw, float pitch, float speed, double gravity) {
        float yawRad = yaw * Mth.DEG_TO_RAD;
        float pitchRad = pitch * Mth.DEG_TO_RAD;

        double vx = -Mth.sin(yawRad) * Mth.cos(pitchRad);
        double vy = -Mth.sin(pitchRad);
        double vz = Mth.cos(yawRad) * Mth.cos(pitchRad);

        Vec3 vel = new Vec3(vx, vy, vz).normalize().scale(speed);
        return new SimParams(pos, vel, gravity, 0.99);
    }

    private record SimParams(Vec3 pos, Vec3 vel, double gravity, double drag) {}

    @Override
    public void onTick() {
        if (!isEnabled() || mc.level == null || mc.player == null) return;

        // Обновляем список летящих эндер-жемчужин
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof ThrownEnderpearl pearl && pearl.isAlive()) {
                String ownerName = (pearl.getOwner() != null) ? pearl.getOwner().getName().getString() : "Игрок";
                Vec3 predPos = predictPearlLanding(pearl);
                activePearls.put(pearl.getId(), new ActivePearl(ownerName, predPos, System.currentTimeMillis()));
            }
        }

        // Если жемчужина исчезла (приземлилась/телепортировала) — переносим её в landedPearls на 5 секунд!
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<Integer, ActivePearl>> it = activePearls.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, ActivePearl> entry = it.next();
            Entity ent = mc.level.getEntity(entry.getKey());
            if (ent == null || !ent.isAlive()) {
                if (pearlLandings.getValue()) {
                    ActivePearl ap = entry.getValue();
                    landedPearls.add(new LandedPearl(ap.ownerName, ap.predictedLanding, now));
                }
                it.remove();
            }
        }
        landedPearls.removeIf(lp -> (now - lp.landedTime) > 1400L);
    }

    private Vec3 predictPearlLanding(ThrownEnderpearl pearl) {
        Vec3 pos = pearl.position();
        Vec3 vel = pearl.getDeltaMovement();
        for (int step = 0; !(step >= 160); step++) {
            Vec3 nextPos = pos.add(vel);
            BlockHitResult hit = mc.level.clip(new ClipContext(pos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, pearl));
            if (hit.getType() != HitResult.Type.MISS) {
                return hit.getLocation();
            }
            pos = nextPos;
            vel = vel.scale(0.99).subtract(0.0, 0.03, 0.0);
            if (mc.level.getMinBuildHeight() > pos.y) break;
        }
        return pos;
    }

    private void onHudRender(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!isEnabled() || !pearlLandings.getValue() || mc.player == null || mc.level == null) return;

        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();

        // Показываем надпись НАД ТОЧКОЙ ПРИЗЕМЛЕНИЯ, пока перка ещё в полёте (до телепортации!)
        for (Map.Entry<Integer, ActivePearl> entry : activePearls.entrySet()) {
            Entity ent = mc.level.getEntity(entry.getKey());
            if (!(ent instanceof ThrownEnderpearl pearl) || !pearl.isAlive()) continue;

            ActivePearl ap = entry.getValue();
            Vec3 labelPos = ap.predictedLanding.add(0.0, 0.75, 0.0);

            Vector4f vec = new Vector4f((float) (labelPos.x - lastCamPos.x), (float) (labelPos.y - lastCamPos.y), (float) (labelPos.z - lastCamPos.z), 1.0f);
            vec.mul(lastViewMatrix);
            vec.mul(lastProjMatrix);
            if (!(vec.w > 0.05f)) continue;

            int sx = (int) (((vec.x / vec.w) + 1.0f) * 0.5f * screenW);
            int sy = (int) ((1.0f - (vec.y / vec.w)) * 0.5f * screenH);

            double dist = Math.sqrt(mc.player.distanceToSqr(ap.predictedLanding));
            String text = "§d✦ Перка: §f" + ap.ownerName + " §7[" + (int) Math.round(dist) + "m]";

            int w = mc.font.width(text);
            graphics.fill(sx - w / 2 - 4, sy - 11, sx + w / 2 + 4, sy + 1, 0x95090C12);
            graphics.fill(sx - w / 2 - 4, sy - 11, sx - w / 2 - 2, sy + 1, 0xFFD946EF);
            graphics.drawString(mc.font, text, sx - w / 2, sy - 9, 0xFFFFFF, true);
        }
    }

    private record ActivePearl(String ownerName, Vec3 predictedLanding, long lastSeen) {}
    private record LandedPearl(String ownerName, Vec3 pos, long landedTime) {}
}
