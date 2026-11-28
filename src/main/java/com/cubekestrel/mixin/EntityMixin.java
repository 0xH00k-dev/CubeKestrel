package com.cubekestrel.mixin;

import com.cubekestrel.cheats.render.Freecam;
import com.cubekestrel.utils.RotationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class EntityMixin {

    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void onTurn(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
        if (Freecam.isFreecamActive() && (Object) this == Minecraft.getInstance().player) {
            Freecam.INSTANCE.updateRotation(cursorDeltaX, cursorDeltaY);
            ci.cancel();
        }
    }

    @Inject(method = "moveRelative", at = @At("HEAD"), cancellable = true)
    private void onMoveRelative(float speed, Vec3 movementInput, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (self == Minecraft.getInstance().player && RotationManager.hasMoveFix()) {
            double lenSqr = movementInput.lengthSqr();
            if (lenSqr >= 1.0E-7) {
                Vec3 norm = (lenSqr > 1.0 ? movementInput.normalize() : movementInput).scale(speed);
                float rad = RotationManager.getServerYaw() * Mth.DEG_TO_RAD;
                float sin = Mth.sin(rad);
                float cos = Mth.cos(rad);
                Vec3 vec = new Vec3(norm.x * cos - norm.z * sin, norm.y, norm.z * cos + norm.x * sin);
                self.setDeltaMovement(self.getDeltaMovement().add(vec));
            }
            ci.cancel();
        }
    }
}

