package com.cubekestrel.mixin;

import com.cubekestrel.cheats.render.PlayerESP;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(PlayerRenderer.class)
public class PlayerRendererMixin {

    @ModifyVariable(
            method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V",
            at = @At("HEAD"),
            argsOnly = true
    )
    private Component appendHealthToNameTag(Component displayName, AbstractClientPlayer player) {
        if (!PlayerESP.isShowHealthInName() || player == null) {
            return displayName;
        }
        // Не приписываем ХП торговцам/NPC (UUID v2)
        if (player.getUUID().version() == 2) {
            return displayName;
        }

        float hp = player.getHealth() + player.getAbsorptionAmount();
        String hpColor = hp > 14.0f ? "§a" : (hp > 7.0f ? "§e" : "§c");
        String suffix = " " + hpColor + String.format("%.1f", hp) + " §c❤";

        return displayName.copy().append(Component.literal(suffix));
    }
}
