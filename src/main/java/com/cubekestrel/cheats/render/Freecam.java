package com.cubekestrel.cheats.render;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class Freecam extends CheatModule {
    public static Freecam INSTANCE;

    private final NumberSetting speed = addSetting(new NumberSetting("Скорость", 0.1, 5.0, 1.0, 0.1));
    private final BooleanSetting disableOnDamage = addSetting(new BooleanSetting("Выключать при уроне", false));

    public double camX, camY, camZ;
    public double prevCamX, prevCamY, prevCamZ;
    public float camYaw, camPitch;
    public float prevCamYaw, prevCamPitch;

    private float lastHealth = -1.0f;

    public Freecam() {
        super("Freecam", "Свободный полёт камеры", "Free camera movement");
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        if (mc.player == null) return;

        Vec3 eyePos = mc.player.getEyePosition();
        camX = prevCamX = eyePos.x;
        camY = prevCamY = eyePos.y;
        camZ = prevCamZ = eyePos.z;

        camYaw = prevCamYaw = mc.player.getYRot();
        camPitch = prevCamPitch = mc.player.getXRot();

        lastHealth = mc.player.getHealth();
        mc.smartCull = false;
    }

    @Override
    public void onDisable() {
        mc.smartCull = true;
        lastHealth = -1.0f;
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.level == null) return;
        if (camX == 0 && camY == 0 && camZ == 0) onEnable();

        float currentHealth = mc.player.getHealth();
        if (disableOnDamage.getValue() && (mc.player.hurtTime > 0 || (lastHealth > 0 && currentHealth < lastHealth))) {
            setEnabled(false);
            return;
        }
        lastHealth = currentHealth;

        prevCamX = camX;
        prevCamY = camY;
        prevCamZ = camZ;
        prevCamYaw = camYaw;
        prevCamPitch = camPitch;

        double forward = 0;
        double strafe = 0;
        double vertical = 0;

        if (mc.options.keyUp.isDown()) forward += 1;
        if (mc.options.keyDown.isDown()) forward -= 1;
        if (mc.options.keyLeft.isDown()) strafe += 1;
        if (mc.options.keyRight.isDown()) strafe -= 1;
        if (mc.options.keyJump.isDown()) vertical += 1;
        if (mc.options.keyShift.isDown()) vertical -= 1;

        // Нормализуем диагональное движение, чтобы по диагонали камера не ускорялась в 1.41 раза
        double horizLen = Math.sqrt(forward * forward + strafe * strafe);
        if (horizLen > 1.0) {
            forward /= horizLen;
            strafe /= horizLen;
        }

        double currentSpeed = speed.getValue() * 0.5;
        if (mc.options.keySprint.isDown()) {
            currentSpeed *= 2.0;
        }

        float yawRad = camYaw * Mth.DEG_TO_RAD;
        double sin = Mth.sin(yawRad);
        double cos = Mth.cos(yawRad);

        double dx = (strafe * cos - forward * sin) * currentSpeed;
        double dz = (forward * cos + strafe * sin) * currentSpeed;
        double dy = vertical * currentSpeed;

        camX += dx;
        camY += dy;
        camZ += dz;

        // Полностью замораживаем движение самого игрока, пока активен Freecam!
        if (mc.player.input != null) {
            mc.player.input.forwardImpulse = 0.0f;
            mc.player.input.leftImpulse = 0.0f;
            mc.player.input.up = false;
            mc.player.input.down = false;
            mc.player.input.left = false;
            mc.player.input.right = false;
            mc.player.input.jumping = false;
            mc.player.input.shiftKeyDown = false;
        }
        mc.player.setSprinting(false);
    }

    public void updateRotation(double deltaX, double deltaY) {
        camYaw += (float) deltaX * 0.15f;
        camPitch = Mth.clamp(camPitch + (float) deltaY * 0.15f, -90.0f, 90.0f);
    }

    public void adjustSpeed(double scrollDelta) {
        if (scrollDelta > 0) {
            speed.setValue(Math.min(5.0, speed.getValue() + 0.2));
        } else if (scrollDelta < 0) {
            speed.setValue(Math.max(0.1, speed.getValue() - 0.2));
        }
    }

    public static boolean isFreecamActive() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }
}
