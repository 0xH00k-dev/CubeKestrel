package com.cubekestrel.mixin;

import com.cubekestrel.cheats.movement.BlockClutch;
import com.cubekestrel.cheats.movement.Scaffold;
import com.cubekestrel.utils.RotationManager;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {

    @Inject(method = "tick", at = @At("HEAD"))
    private void onPlayerUpdate(CallbackInfo ci) {
        Scaffold.onPreTick();
        BlockClutch.onPreTick();
        RotationManager.playerTick();
        Scaffold.onNativeUseTick();
    }

    @Inject(method = "sendPosition", at = @At("HEAD"))
    private void onEventSync(CallbackInfo ci) {
        RotationManager.rotating();
    }

    @Inject(method = "sendPosition", at = @At("RETURN"))
    private void onEventPostSync(CallbackInfo ci) {
        RotationManager.post();
    }
}
