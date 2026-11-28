package com.cubekestrel.cheats.movement;

import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import net.minecraft.world.phys.Vec3;

public class Speed extends CheatModule {

    private final NumberSetting speedMultiplier = addSetting(
            new NumberSetting("Множитель скорости", 1.0, 3.0, 1.3, 0.1)
    );

    public Speed() {
        super("Speed", "Ускорение передвижения", "Increase movement speed");
    }

    @Override
    public void onTick() {
        if (mc.player != null && mc.player.onGround() && (mc.player.input.forwardImpulse != 0 || mc.player.input.leftImpulse != 0)) {
            double mult = speedMultiplier.getValue();
            Vec3 vel = mc.player.getDeltaMovement();
            double baseSpeed = 0.22 * mult;
            float yaw = (float) Math.toRadians(mc.player.getYRot());
            double forward = mc.player.input.forwardImpulse;
            double strafe = mc.player.input.leftImpulse;

            double motionX = (strafe * Math.cos(yaw) - forward * Math.sin(yaw)) * baseSpeed;
            double motionZ = (forward * Math.cos(yaw) + strafe * Math.sin(yaw)) * baseSpeed;

            mc.player.setDeltaMovement(motionX, vel.y, motionZ);
        }
    }
}
