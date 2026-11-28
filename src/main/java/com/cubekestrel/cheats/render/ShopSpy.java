package com.cubekestrel.cheats.render;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import java.util.*;

public class ShopSpy extends CheatModule {

    private final NumberSetting maxDistance = addSetting(new NumberSetting("Дальность сканера", 30.0, 150.0, 120.0, 10.0));
    private final BooleanSetting showOverHead = addSetting(new BooleanSetting("Показывать над врагами", true));
    private final BooleanSetting trackWeapons = addSetting(new BooleanSetting("Запоминать мечи и луки", true));

    private static boolean eventRegistered = false;
    // Ключ: UUID игрока -> (ключ категории предмета -> ItemStack для отрисовки иконки)
    private final Map<UUID, LinkedHashMap<String, ItemStack>> playerArsenal = new HashMap<>();

    private Matrix4f lastProjMatrix = new Matrix4f();
    private Matrix4f lastViewMatrix = new Matrix4f();
    private Vec3 lastCamPos = Vec3.ZERO;

    public ShopSpy() {
        super("ShopSpy", "Отслеживание покупок врагов", "Track enemy shop purchases");
        if (!eventRegistered) {
            eventRegistered = true;
            WorldRenderEvents.AFTER_TRANSLUCENT.register(this::onWorldRender);
            HudRenderCallback.EVENT.register(this::onHudRender);
        }
    }

    @Override
    public void onEnable() {
        playerArsenal.clear();
    }

    @Override
    public void onTick() {
        if (!isEnabled() || mc.player == null || mc.level == null) return;

        // 1. Очищаем данные только тех игроков, кто реально умер или вышел с сервера
        Iterator<Map.Entry<UUID, LinkedHashMap<String, ItemStack>>> it = playerArsenal.entrySet().iterator();
        while (it.hasNext()) {
            UUID uuid = it.next().getKey();
            Player tracked = mc.level.getPlayerByUUID(uuid);
            if (tracked != null) {
                if (!tracked.isAlive() || tracked.getHealth() <= 0.0f) {
                    it.remove();
                }
            } else if (mc.getConnection() != null) {
                PlayerInfo info = mc.getConnection().getPlayerInfo(uuid);
                if (info == null) {
                    it.remove();
                }
            }
        }

        // 2. Сканируем всех живых врагов в радиусе (если игрок ушёл и вернулся живым — его кэш сохраняется!)
        double maxDistSq = maxDistance.getValue() * maxDistance.getValue();
        for (Player enemy : mc.level.players()) {
            if (enemy == mc.player || enemy.isSpectator()) continue;
            if (!enemy.isAlive() || enemy.getHealth() <= 0.0f) {
                playerArsenal.remove(enemy.getUUID());
                continue;
            }
            if (enemy.isAlliedTo(mc.player)) continue;
            if (mc.player.distanceToSqr(enemy) > maxDistSq) continue;

            LinkedHashMap<String, ItemStack> items = playerArsenal.computeIfAbsent(enemy.getUUID(), k -> new LinkedHashMap<>());
            checkHandItem(items, enemy.getMainHandItem());
            checkHandItem(items, enemy.getOffhandItem());
        }
    }

    private void checkHandItem(LinkedHashMap<String, ItemStack> items, ItemStack stack) {
        if (stack.isEmpty()) return;
        Item item = stack.getItem();

        if (item instanceof EnderpearlItem) {
            items.put("pearl", new ItemStack(Items.ENDER_PEARL));
        } else if (item instanceof FireChargeItem) {
            items.put("fireball", new ItemStack(Items.FIRE_CHARGE));
        } else if (item == Items.TNT) {
            items.put("tnt", new ItemStack(Items.TNT));
        } else if (item == Items.ENCHANTED_GOLDEN_APPLE) {
            items.put("egapple", new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
        } else if (item == Items.GOLDEN_APPLE) {
            items.putIfAbsent("gapple", new ItemStack(Items.GOLDEN_APPLE));
        } else if (item instanceof PotionItem || item instanceof SplashPotionItem || item instanceof LingeringPotionItem) {
            items.put("potion", stack.copyWithCount(1));
        } else if (item == Items.WATER_BUCKET) {
            items.put("water", new ItemStack(Items.WATER_BUCKET));
        } else if (item == Items.TOTEM_OF_UNDYING) {
            items.put("totem", new ItemStack(Items.TOTEM_OF_UNDYING));
        } else if (trackWeapons.getValue()) {
            if (item == Items.NETHERITE_SWORD) {
                items.put("sword", new ItemStack(Items.NETHERITE_SWORD));
            } else if (item == Items.DIAMOND_SWORD) {
                items.put("sword", new ItemStack(Items.DIAMOND_SWORD));
            } else if (item == Items.IRON_SWORD) {
                items.putIfAbsent("sword", new ItemStack(Items.IRON_SWORD));
            } else if (item instanceof CrossbowItem) {
                items.put("bow", new ItemStack(Items.CROSSBOW));
            } else if (item instanceof BowItem) {
                items.putIfAbsent("bow", new ItemStack(Items.BOW));
            }
        }
    }

    private void onWorldRender(WorldRenderContext context) {
        if (!isEnabled() || mc.player == null || mc.level == null) return;
        Camera camera = context.camera();
        lastCamPos = camera.getPosition();
        lastProjMatrix = new Matrix4f(context.projectionMatrix());

        Quaternionf invRot = new Quaternionf(camera.rotation()).conjugate();
        lastViewMatrix = new Matrix4f().rotation(invRot);
    }

    private void onHudRender(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!isEnabled() || !showOverHead.getValue() || mc.player == null || mc.level == null) return;

        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        double maxDistSq = maxDistance.getValue() * maxDistance.getValue();
        float pt = deltaTracker.getGameTimeDeltaPartialTick(true);

        for (Player enemy : mc.level.players()) {
            if (enemy == mc.player || !enemy.isAlive() || enemy.isSpectator()) continue;
            if (enemy.isAlliedTo(mc.player)) continue;

            double distSq = mc.player.distanceToSqr(enemy);
            if (distSq > maxDistSq) continue;

            LinkedHashMap<String, ItemStack> items = playerArsenal.get(enemy.getUUID());
            if (items == null || items.isEmpty()) continue;

            Vec3 pos = enemy.getPosition(pt).add(0.0, enemy.getBbHeight() + 0.68, 0.0);
            float relX = (float) (pos.x - lastCamPos.x);
            float relY = (float) (pos.y - lastCamPos.y);
            float relZ = (float) (pos.z - lastCamPos.z);

            Vector4f vec = new Vector4f(relX, relY, relZ, 1.0f);
            vec.mul(lastViewMatrix);
            vec.mul(lastProjMatrix);

            if (!(vec.w > 0.05f)) continue;

            float ndcX = vec.x / vec.w;
            float ndcY = vec.y / vec.w;

            int sx = (int) ((ndcX + 1.0f) * 0.5f * screenW);
            int sy = (int) ((1.0f - ndcY) * 0.5f * screenH);

            int count = items.size();
            float iconScale = 0.78f;
            int step = 14;
            int totalW = count * step + 4;
            int boxX = sx - totalW / 2;
            int boxY = sy - 16;

            graphics.fill(boxX, boxY, boxX + totalW, boxY + 15, 0x90101016);
            graphics.renderOutline(boxX, boxY, totalW, 15, 0x55FFFFFF);

            int idx = 0;
            for (ItemStack stack : items.values()) {
                graphics.pose().pushPose();
                graphics.pose().translate(boxX + 3 + idx * step, boxY + 1.5f, 0.0f);
                graphics.pose().scale(iconScale, iconScale, 1.0f);
                graphics.renderItem(stack, 0, 0);
                graphics.pose().popPose();
                idx++;
            }
        }
    }
}
