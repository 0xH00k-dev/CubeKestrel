package com.cubekestrel.mixin;

import com.cubekestrel.cheats.render.PlayerESP;
import com.cubekestrel.cheats.visual.Cosmetics;
import com.cubekestrel.cheats.visual.VisualEffects;
import com.cubekestrel.utils.BlockAnimationUtility;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void onUseItemOn(LocalPlayer player, InteractionHand hand, BlockHitResult hitResult, CallbackInfoReturnable<InteractionResult> cir) {
        if (VisualEffects.isBlockAnimEnabled() && cir.getReturnValue().consumesAction()) {
            if (player.getItemInHand(hand).getItem() instanceof BlockItem) {
                BlockPos placedPos = hitResult.getBlockPos().relative(hitResult.getDirection());
                BlockAnimationUtility.addBlockAnim(placedPos);
            }
        }
    }

    @Inject(method = "attack", at = @At("HEAD"))
    private void onAttack(Player player, Entity target, CallbackInfo ci) {

        if (VisualEffects.isHitAnimEnabled() && target != null) {
            BlockAnimationUtility.addAttackAnim(target.getBoundingBox());
            PlayerESP.hideTemporarily(target.getUUID(), 720L);
        }
    }
}
