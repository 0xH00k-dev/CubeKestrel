package com.cubekestrel.cheats.render;

import com.cubekestrel.CheatModule;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

public class Fullbright extends CheatModule {

    public Fullbright() {
        super("Fullbright", "Ночное зрение в темноте", "Full brightness in dark areas");
    }

    @Override
    public void onTick() {
        if (mc.player == null) return;

        // Накладываем клиентский эффект ночного зрения на 500 тиков (чтобы не мигал)
        if (!mc.player.hasEffect(MobEffects.NIGHT_VISION) || mc.player.getEffect(MobEffects.NIGHT_VISION).getDuration() < 250) {
            mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 500, 0, false, false, false));
        }
    }

    @Override
    public void onDisable() {
        if (mc.player != null) {
            mc.player.removeEffect(MobEffects.NIGHT_VISION);
        }
    }
}
