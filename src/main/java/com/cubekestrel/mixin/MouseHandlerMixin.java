package com.cubekestrel.mixin;

import com.cubekestrel.cheats.render.Freecam;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void onMouseScroll(long windowPointer, double xOffset, double yOffset, CallbackInfo ci) {
        if (Freecam.isFreecamActive() && Minecraft.getInstance().screen == null) {
            Freecam.INSTANCE.adjustSpeed(yOffset);
            ci.cancel();
        }
    }
}
