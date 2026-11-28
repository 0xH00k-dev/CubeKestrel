package com.cubekestrel.mixin;

import com.cubekestrel.CheatModule;
import com.cubekestrel.CheatRegistry;
import com.cubekestrel.cheats.visual.Cosmetics;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ElytraLayer.class)
public abstract class ElytraLayerMixin<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {

    public ElytraLayerMixin(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void onRenderElytra(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity,
                                float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
                                float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player) {
            boolean enabled = false;
            for (CheatModule m : CheatRegistry.MODULES) {
                if (m instanceof Cosmetics && m.isEnabled()) {
                    enabled = true;
                    break;
                }
            }
            if (enabled && (Cosmetics.equippedWings != null || Cosmetics.equippedHat != null)) {
                // 1. Рендерим 3D-шляпу точно так же, как сидит шлем на голове (через кость head.translateAndRotate!)
                if (Cosmetics.equippedHat != null && this.getParentModel() instanceof HumanoidModel<?> humanoid) {
                    poseStack.pushPose();
                    humanoid.head.translateAndRotate(poseStack);
                    Cosmetics.renderHatOnHeadBone(poseStack);
                    poseStack.popPose();
                }

                // 2. Рендерим 3D-крылья на спине (через кость body.translateAndRotate!)
                if (Cosmetics.equippedWings != null && this.getParentModel() instanceof HumanoidModel<?> humanoid) {
                    poseStack.pushPose();
                    humanoid.body.translateAndRotate(poseStack);
                    Cosmetics.renderWingsOnBodyBone(poseStack, player, partialTicks);
                    poseStack.popPose();
                    ci.cancel();
                }
            }
        }
    }
}
