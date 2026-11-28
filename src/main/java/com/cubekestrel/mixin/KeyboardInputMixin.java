package com.cubekestrel.mixin;

import com.cubekestrel.cheats.movement.Scaffold;
import com.cubekestrel.cheats.render.Freecam;
import com.cubekestrel.utils.RotationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public class KeyboardInputMixin extends Input {

    @Inject(method = "tick", at = @At("RETURN"))
    private void onTick(boolean isMovingSlowly, float sneakingSpeedMultiplier, CallbackInfo ci) {
        if (Freecam.isFreecamActive()) {
            this.up = false;
            this.down = false;
            this.left = false;
            this.right = false;
            this.forwardImpulse = 0.0f;
            this.leftImpulse = 0.0f;
            this.jumping = false;
            this.shiftKeyDown = false;
            return;
        }

        if (Scaffold.shouldSneakOnLedge()) {
            this.shiftKeyDown = true;
        }

        // LiquidBounce Silent MoveFix: пересчитываем forwardImpulse и leftImpulse под серверный угол (fixRotation)
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && !Float.isNaN(RotationManager.fixRotation)) {
            float forward = this.forwardImpulse;
            float strafe = this.leftImpulse;
            if (forward != 0.0f || strafe != 0.0f) {
                float deltaYaw = (mc.player.getYRot() - RotationManager.fixRotation) * Mth.DEG_TO_RAD;
                float cos = Mth.cos(deltaYaw);
                float sin = Mth.sin(deltaYaw);

                float calcForward = forward * cos + strafe * sin;
                float calcStrafe = strafe * cos - forward * sin;

                this.forwardImpulse = Math.round(calcForward);
                this.leftImpulse = Math.round(calcStrafe);

                if (isMovingSlowly) {
                    this.forwardImpulse *= sneakingSpeedMultiplier;
                    this.leftImpulse *= sneakingSpeedMultiplier;
                }
            }
        }
    }
}
