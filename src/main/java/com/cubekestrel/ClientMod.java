package com.cubekestrel;

import com.cubekestrel.cheats.render.Freecam;
import com.cubekestrel.cheats.render.ItemESP;
import com.cubekestrel.cheats.render.HUD;
import com.cubekestrel.cheats.render.PlayerESP;
import com.cubekestrel.cheats.render.XRay;
import com.cubekestrel.cheats.misc.SelfDestruct;
import com.cubekestrel.utils.PromoManager;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Set;

public class ClientMod implements ClientModInitializer {
    private final Set<Integer> pressedKeys = new HashSet<>();
    private int closeCooldown = 0;
    private boolean configLoadedForWorld = false;

    @Override
    public void onInitializeClient() {
        PromoManager.verifyAllAsync();
        HudRenderCallback.EVENT.register((graphics, tickCounter) -> {
            if (!SelfDestruct.isPanicked()) HUD.renderWatermark(graphics);
            for (CheatModule m : CheatRegistry.MODULES) {
                if (m instanceof HUD hud) {
                    hud.renderHud(graphics);
                    break;
                }
            }
        });

        WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> {
            Minecraft mcX = Minecraft.getInstance();
            if (mcX.player != null && mcX.level != null && context.matrixStack() != null) {
                for (CheatModule m : CheatRegistry.MODULES) {
                    if (m instanceof XRay xr && xr.isEnabled()) {
                        xr.renderXRay(context.matrixStack(), context.camera().getPosition());
                        break;
                    }
                }
            }
            PlayerESP esp = null;
            ItemESP itemEsp = null;
            for (CheatModule m : CheatRegistry.MODULES) {
                if (m instanceof PlayerESP p && p.isBox3DEnabled()) esp = p;
                else if (m instanceof ItemESP i && i.isEnabled()) itemEsp = i;
            }
            if (esp == null && itemEsp == null) return;

            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) return;
            PoseStack matrices = context.matrixStack();
            if (matrices == null) return;

            Camera camera = context.camera();
            Vec3 camPos = camera.getPosition();
            float tickDelta = context.tickCounter().getGameTimeDeltaPartialTick(true);

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.lineWidth(2.0f);

            Tesselator tesselator = Tesselator.getInstance();
            BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
            boolean hasLines = false;

            matrices.pushPose();
            matrices.translate(-camPos.x, -camPos.y, -camPos.z);
            Matrix4f posMatrix = matrices.last().pose();

            // 1. Рамки игроков
            if (esp != null) {
                for (Player target : mc.level.players()) {
                    if (target == mc.player && !esp.isShowSelf() && !Freecam.isFreecamActive()) continue;
                    if (camPos.distanceTo(target.position()) > esp.getRange()) continue;

                    double ix = Mth.lerp(tickDelta, target.xOld, target.getX());
                    double iy = Mth.lerp(tickDelta, target.yOld, target.getY());
                    double iz = Mth.lerp(tickDelta, target.zOld, target.getZ());

                    AABB box = target.getBoundingBox().move(ix - target.getX(), iy - target.getY(), iz - target.getZ());
                    drawBoxLines(buffer, posMatrix, box, 0.9f, 0.22f, 0.21f, 1.0f);
                    hasLines = true;
                }
            }

            // 2. Рамки предметов
            if (itemEsp != null && itemEsp.isBox3DEnabled()) {
                for (Entity entity : mc.level.entitiesForRendering()) {
                    if (!(entity instanceof ItemEntity itemEntity)) continue;
                    if (camPos.distanceTo(itemEntity.position()) > itemEsp.getRange()) continue;

                    double ix = Mth.lerp(tickDelta, itemEntity.xOld, itemEntity.getX());
                    double iy = Mth.lerp(tickDelta, itemEntity.yOld, itemEntity.getY());
                    double iz = Mth.lerp(tickDelta, itemEntity.zOld, itemEntity.getZ());

                    AABB box = itemEntity.getBoundingBox().move(ix - itemEntity.getX(), iy - itemEntity.getY(), iz - itemEntity.getZ()).inflate(0.08);
                    drawBoxLines(buffer, posMatrix, box, 0.15f, 0.85f, 1.0f, 1.0f);
                    hasLines = true;
                }
            }

            if (hasLines) {
                MeshData mesh = buffer.build();
                if (mesh != null) {
                    BufferUploader.reset();
                    BufferUploader.drawWithShader(mesh);
                    BufferUploader.reset();
                }
            }

            // 3. Названия предметов
            if (itemEsp != null && itemEsp.isShowNamesEnabled()) {
                MultiBufferSource.BufferSource textBuffer = mc.renderBuffers().bufferSource();
                Font font = mc.font;
                for (Entity entity : mc.level.entitiesForRendering()) {
                    if (!(entity instanceof ItemEntity itemEntity)) continue;
                    double dist = camPos.distanceTo(itemEntity.position());
                    if (dist > itemEsp.getRange()) continue;

                    double ix = Mth.lerp(tickDelta, itemEntity.xOld, itemEntity.getX());
                    double iy = Mth.lerp(tickDelta, itemEntity.yOld, itemEntity.getY()) + itemEntity.getBbHeight() + 0.35;
                    double iz = Mth.lerp(tickDelta, itemEntity.zOld, itemEntity.getZ());

                    ItemStack stack = itemEntity.getItem();
                    String label = stack.getHoverName().getString() + (stack.getCount() > 1 ? " x" + stack.getCount() : "");

                    matrices.pushPose();
                    matrices.translate(ix, iy, iz);
                    matrices.mulPose(camera.rotation());
                    float scale = (float) Math.max(0.02, dist * 0.0025);
                    matrices.scale(scale, -scale, scale);
                    font.drawInBatch(label, -font.width(label) / 2.0f, 0, 0xFFFFFFFF, false, matrices.last().pose(), textBuffer, Font.DisplayMode.SEE_THROUGH, 0x80000000, 15728880);
                    matrices.popPose();
                }
                textBuffer.endBatch();
                BufferUploader.reset();
            }

            matrices.popPose();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) {
                configLoadedForWorld = false;
                return;
            }
            if (!configLoadedForWorld) {
                ConfigManager.load();
                configLoadedForWorld = true;
            }
            long window = client.getWindow().getWindow();

            if (client.screen instanceof ClickGuiScreen) {
                closeCooldown = 5;
                pressedKeys.add(GLFW.GLFW_KEY_RIGHT_SHIFT);
            } else if (closeCooldown > 0) {
                closeCooldown--;
            } else {
                boolean rShift = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_SHIFT);
                if (!SelfDestruct.isPanicked() && rShift && !pressedKeys.contains(GLFW.GLFW_KEY_RIGHT_SHIFT) && client.screen == null) {
                    client.setScreen(new ClickGuiScreen());
                }
                updateKey(GLFW.GLFW_KEY_RIGHT_SHIFT, rShift);
            }

            if (client.screen == null) {
                for (CheatModule mod : CheatRegistry.MODULES) {
                    if (SelfDestruct.isPanicked() && !(mod instanceof SelfDestruct)) continue;
                    int key = mod.getKey();
                    if (key != GLFW.GLFW_KEY_UNKNOWN) {
                        boolean down = InputConstants.isKeyDown(window, key);
                        if (down && !pressedKeys.contains(key)) {
                            mod.toggle();
                            ConfigManager.save();
                        }
                        updateKey(key, down);
                    }
                }
            }

            for (CheatModule mod : CheatRegistry.MODULES) {
                if (mod.isEnabled()) mod.onTick();
            }
        });
    }

    private void drawBoxLines(BufferBuilder b, Matrix4f m, AABB box, float r, float g, float bl, float a) {
        float x1 = (float) box.minX, y1 = (float) box.minY, z1 = (float) box.minZ;
        float x2 = (float) box.maxX, y2 = (float) box.maxY, z2 = (float) box.maxZ;
        l(b, m, x1, y1, z1, x2, y1, z1, r, g, bl, a); l(b, m, x2, y1, z1, x2, y1, z2, r, g, bl, a);
        l(b, m, x2, y1, z2, x1, y1, z2, r, g, bl, a); l(b, m, x1, y1, z2, x1, y1, z1, r, g, bl, a);
        l(b, m, x1, y2, z1, x2, y2, z1, r, g, bl, a); l(b, m, x2, y2, z1, x2, y2, z2, r, g, bl, a);
        l(b, m, x2, y2, z2, x1, y2, z2, r, g, bl, a); l(b, m, x1, y2, z2, x1, y2, z1, r, g, bl, a);
        l(b, m, x1, y1, z1, x1, y2, z1, r, g, bl, a); l(b, m, x2, y1, z1, x2, y2, z1, r, g, bl, a);
        l(b, m, x2, y1, z2, x2, y2, z2, r, g, bl, a); l(b, m, x1, y1, z2, x1, y2, z2, r, g, bl, a);
    }

    private void l(BufferBuilder b, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float bl, float a) {
        b.addVertex(m, x1, y1, z1).setColor(r, g, bl, a);
        b.addVertex(m, x2, y2, z2).setColor(r, g, bl, a);
    }

    private void updateKey(int key, boolean down) {
        if (down) pressedKeys.add(key); else pressedKeys.remove(key);
    }
}
