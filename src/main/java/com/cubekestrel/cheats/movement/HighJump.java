package com.cubekestrel.cheats.movement;

import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import net.minecraft.world.phys.Vec3;

public class HighJump extends CheatModule {

    private final NumberSetting jumpMultiplier = addSetting(
            new NumberSetting("Множитель прыжка", 1.0, 5.0, 1.5, 0.1)
    );

    private boolean wasOnGround = false;

    public HighJump() {
        super("HighJump", "Увеличенная высота прыжка", "Increase jump height");
    }

    @Override
    public void onTick() {
        if (mc.player == null) return;

        boolean onGround = mc.player.onGround();
        Vec3 vel = mc.player.getDeltaMovement();

        if (wasOnGround && !onGround && vel.y > 0) {
            mc.player.setDeltaMovement(vel.x, vel.y * jumpMultiplier.getValue(), vel.z);
        }

        wasOnGround = onGround;
    }
}
