package com.cubekestrel.mixin;

import com.cubekestrel.cheats.render.Freecam;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow protected abstract void setPosition(double x, double y, double z);
    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("RETURN"))
    private void onSetup(BlockGetter level, Entity entity, boolean detached, boolean thirdPersonReverse, float partialTick, CallbackInfo ci) {
        if (Freecam.isFreecamActive()) {
            Freecam fc = Freecam.INSTANCE;
            double x = Mth.lerp(partialTick, fc.prevCamX, fc.camX);
            double y = Mth.lerp(partialTick, fc.prevCamY, fc.camY);
            double z = Mth.lerp(partialTick, fc.prevCamZ, fc.camZ);
            float yaw = fc.camYaw;
            float pitch = fc.camPitch;

            setPosition(x, y, z);
            setRotation(yaw, pitch);
        }
    }

    @Inject(method = "isDetached", at = @At("HEAD"), cancellable = true)
    private void onIsDetached(CallbackInfoReturnable<Boolean> cir) {
        if (Freecam.isFreecamActive()) {
            cir.setReturnValue(true);
        }
    }
}
