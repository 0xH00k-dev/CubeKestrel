package com.cubekestrel.mixin;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LocalPlayer.class)
public interface ILocalPlayer {
    @Accessor("yRotLast")
    float getLastYaw();

    @Accessor("xRotLast")
    float getLastPitch();
}
