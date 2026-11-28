package com.cubekestrel.cheats.combat;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import com.cubekestrel.utils.RotationManager;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Fireball;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.phys.Vec3;

public class AutoShield extends CheatModule {

    private final NumberSetting detectRange = addSetting(new NumberSetting("Радиус реакции", 2.5, 6.0, 4.2, 0.1));
    private final BooleanSetting blockMelee = addSetting(new BooleanSetting("От ударов игроков", true));
    private final BooleanSetting blockProjectiles = addSetting(new BooleanSetting("От стрел и фаерболов", true));
    private final BooleanSetting faceThreat = addSetting(new BooleanSetting("Доворот на угрозу", true));

    private boolean blockingByMod = false;
    private int attackReleaseTicks = 0;

    public AutoShield() {
        super("AutoShield", "Авто-блок щитом", "Auto-block with shield");
    }

    @Override
    public void onEnable() {
        stopBlocking();
        attackReleaseTicks = 0;
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;

        // Если игрок сам бьёт ЛКМ — опускаем щит на 2 тика, чтобы удар прошёл
        if (mc.options.keyAttack.isDown()) {
            attackReleaseTicks = 2;
        }
        if (attackReleaseTicks > 0) {
            attackReleaseTicks--;
            stopBlocking();
            return;
        }

        InteractionHand shieldHand = getShieldHand();
        if (shieldHand == null || mc.player.getCooldowns().isOnCooldown(mc.player.getItemInHand(shieldHand).getItem())) {
            stopBlocking();
            return;
        }

        Entity threat = findNearestThreat();
        if (threat != null) {
            if (faceThreat.getValue()) {
                Vec3 eye = mc.player.getEyePosition();
                Vec3 targetPos = threat.getEyePosition();
                double dx = targetPos.x - eye.x;
                double dz = targetPos.z - eye.z;
                float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
                RotationManager.setRotation(targetYaw, mc.player.getXRot(), false);
            }

            mc.options.keyUse.setDown(true);
            if (!mc.player.isUsingItem()) {
                mc.gameMode.useItem(mc.player, shieldHand);
            }
            blockingByMod = true;
        } else {
            stopBlocking();
        }
    }

    private Entity findNearestThreat() {
        double range = detectRange.getValue();
        double rangeSq = range * range;
        Entity bestThreat = null;
        double closestDistSq = Double.MAX_VALUE;

        // 1. Проверка врагов в ближнем бою
        if (blockMelee.getValue()) {
            for (Player enemy : mc.level.players()) {
                if (enemy == mc.player || !enemy.isAlive() || enemy.isSpectator()) continue;
                if (enemy.isAlliedTo(mc.player)) continue;

                double distSq = mc.player.distanceToSqr(enemy);
                if (distSq > rangeSq) continue;

                // Проверяем, что враг смотрит в нашу сторону и атакует / держит оружие
                Vec3 toMe = mc.player.position().subtract(enemy.position()).normalize();
                Vec3 enemyLook = enemy.getLookAngle().normalize();
                if (toMe.dot(enemyLook) > 0.45 && (enemy.swinging || !(distSq > 11.5))) {
                    if (closestDistSq > distSq) {
                        closestDistSq = distSq;
                        bestThreat = enemy;
                    }
                }
            }
        }

        if (blockProjectiles.getValue()) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (!(entity instanceof Projectile proj) || entity.onGround()) continue;
                if (proj.getOwner() == mc.player) continue;
                if (!(proj instanceof AbstractArrow || proj instanceof Fireball)) continue;

                double distSq = mc.player.distanceToSqr(proj);
                if (distSq > 49.0) continue;

                Vec3 toMe = mc.player.getEyePosition().subtract(proj.position()).normalize();
                Vec3 projVel = proj.getDeltaMovement();
                if (projVel.lengthSqr() > 0.01 && toMe.dot(projVel.normalize()) > 0.5) {
                    if (distSq < closestDistSq) {
                        closestDistSq = distSq;
                        bestThreat = proj;
                    }
                }
            }
        }

        return bestThreat;
    }

    private InteractionHand getShieldHand() {
        if (mc.player.getOffhandItem().getItem() instanceof ShieldItem) return InteractionHand.OFF_HAND;
        if (mc.player.getMainHandItem().getItem() instanceof ShieldItem) return InteractionHand.MAIN_HAND;
        return null;
    }

    private void stopBlocking() {
        if (blockingByMod && mc.options != null) {
            mc.options.keyUse.setDown(false);
            if (mc.player != null && mc.player.isUsingItem() && mc.gameMode != null) {
                mc.gameMode.releaseUsingItem(mc.player);
            }
            blockingByMod = false;
        }
    }

    @Override
    public void onDisable() {
        stopBlocking();
        attackReleaseTicks = 0;
    }
}
