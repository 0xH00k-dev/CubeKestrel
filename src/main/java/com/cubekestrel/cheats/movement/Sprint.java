package com.cubekestrel.cheats.movement;

import com.cubekestrel.CheatModule;

public class Sprint extends CheatModule {

    public Sprint() {
        super("Sprint", "Автоматический спринт", "Automatic sprinting");
    }

    @Override
    public void onTick() {
        if (mc.player != null && mc.player.input != null && mc.player.input.forwardImpulse > 0) {
            if (!mc.player.horizontalCollision && !mc.player.isShiftKeyDown()) {
                mc.player.setSprinting(true);
            }
        }
    }

    @Override
    public void onDisable() {
        if (mc.player != null) {
            mc.player.setSprinting(false);
        }
    }
}
