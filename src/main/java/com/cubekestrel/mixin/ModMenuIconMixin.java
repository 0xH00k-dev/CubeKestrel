package com.cubekestrel.mixin;

import com.cubekestrel.utils.LogoGenerator;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.FileInputStream;

@Pseudo
@Mixin(targets = "com.terraformersmc.modmenu.util.mod.fabric.FabricIconHandler", remap = false)
public class ModMenuIconMixin {

    @Inject(method = "createIcon", at = @At("HEAD"), cancellable = true, remap = false)
    private void onCreateIcon(ModContainer iconSource, String iconPath, CallbackInfoReturnable<DynamicTexture> cir) {
        if (iconSource != null && "cubekestrel".equals(iconSource.getMetadata().getId())) {
            try {
                LogoGenerator.ensureIconFileGenerated();
                if (LogoGenerator.ICON_FILE.exists()) {
                    try (FileInputStream fis = new FileInputStream(LogoGenerator.ICON_FILE)) {
                        NativeImage nativeImage = NativeImage.read(fis);
                        cir.setReturnValue(new DynamicTexture(nativeImage));
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}
