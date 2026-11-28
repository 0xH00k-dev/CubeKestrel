package com.cubekestrel.cheats.movement;

import com.cubekestrel.CheatModule;
import com.cubekestrel.CheatRegistry;
import com.cubekestrel.ConfigManager;
import com.cubekestrel.NumberSetting;
import com.cubekestrel.RubberbandDetector;
import net.minecraft.network.chat.Component;

public class AutoCalibrate extends CheatModule {

    private enum Stage { SPEED, JUMP }

    private Stage stage = Stage.SPEED;
    private CheatModule speedMod, jumpMod;
    private NumberSetting speedSetting, jumpSetting;

    private double low, high, currentTest;
    private double bestSafeSpeed = 1.0;
    private double bestSafeJump = 1.0;
    private boolean speedFlagged = false;
    private boolean jumpFlagged = false;

    private int totalTicks = 0;
    private int stepTicks = 0;
    private int attempts = 0;

    public AutoCalibrate() {
        super("AutoCalibrate", "Калибровка движения", "Movement calibration");
    }

    @Override
    public void onEnable() {
        if (mc.player == null) {
            setEnabled(false);
            return;
        }

        speedMod = findModule("Speed");
        jumpMod = findModule("HighJump");

        if (speedMod == null || speedMod.getSettings().isEmpty() || jumpMod == null || jumpMod.getSettings().isEmpty()) {
            sendChat("§c[CubeKestrel] Ошибка: модули Speed или HighJump не найдены!");
            setEnabled(false);
            return;
        }

        speedSetting = speedMod.getSettings().get(0);
        jumpSetting = jumpMod.getSettings().get(0);

        totalTicks = 0;
        bestSafeSpeed = 1.0;
        bestSafeJump = 1.0;
        speedFlagged = false;
        jumpFlagged = false;

        // Начинаем с проверки МАКСИМУМА скорости
        stage = Stage.SPEED;
        low = 1.0;
        high = speedSetting.getMax();
        attempts = 0;
        stepTicks = 0;

        RubberbandDetector.reset();
        jumpMod.setEnabled(false);
        speedMod.setEnabled(true);

        // Первый шаг — сразу максимальное значение!
        currentTest = high;
        speedSetting.setValue(currentTest);

        sendChat("§e[CubeKestrel] Проверка лимитов (тест максимума)...");
    }

    @Override
    public void onTick() {
        if (mc.player == null) return;

        totalTicks++;
        stepTicks++;

        // Общий предохранитель на 120 тиков (6 секунд)
        if (totalTicks >= 120) {
            finishAll();
            return;
        }

        boolean serverFlagged = RubberbandDetector.consume();

        if (stage == Stage.SPEED) {
            mc.options.keyUp.setDown(true);

            if (serverFlagged) {
                speedFlagged = true;
                high = currentTest - 0.05;
                attempts++;
                if (attempts >= 5 || high - low < 0.08) {
                    startJumpStage();
                } else {
                    stepTicks = 0;
                    nextBinaryStep(speedSetting);
                }
            } else if (stepTicks >= 10) {
                // 10 тиков (0.5 сек) прошли чисто без единого отката!
                bestSafeSpeed = currentTest;
                if (!speedFlagged) {
                    // Раз максимум прошел без отката — лимитов на скорость нет, сразу идем к прыжку!
                    startJumpStage();
                    return;
                }

                low = currentTest + 0.05;
                attempts++;
                if (attempts >= 5 || high - low < 0.08) {
                    startJumpStage();
                } else {
                    stepTicks = 0;
                    nextBinaryStep(speedSetting);
                }
            }
        } else if (stage == Stage.JUMP) {
            if (serverFlagged) {
                jumpFlagged = true;
                high = currentTest - 0.1;
                attempts++;
                if (attempts >= 5 || high - low < 0.15) {
                    finishAll();
                    return;
                }
                stepTicks = 0;
                nextBinaryStep(jumpSetting);
                return;
            }

            if (mc.player.onGround()) {
                if (stepTicks > 5) {
                    // Прыжок приземлился или прошел чисто без отката
                    bestSafeJump = currentTest;
                    if (!jumpFlagged) {
                        // Раз максимальный прыжок прошел без отката — лимитов нет, завершаем!
                        finishAll();
                        return;
                    }

                    low = currentTest + 0.1;
                    attempts++;
                    if (attempts >= 5 || high - low < 0.15) {
                        finishAll();
                        return;
                    }
                    nextBinaryStep(jumpSetting);
                }
                mc.options.keyJump.setDown(true);
                stepTicks = 0;
            } else {
                mc.options.keyJump.setDown(false);
                // Если в воздухе уже 10 тиков и отката не было — прыжок разрешен сервером
                if (!jumpFlagged && stepTicks >= 10) {
                    bestSafeJump = currentTest;
                    finishAll();
                    return;
                }
            }
        }
    }

    private void nextBinaryStep(NumberSetting setting) {
        RubberbandDetector.reset();
        currentTest = Math.round(((low + high) / 2.0) * 100.0) / 100.0;
        currentTest = Math.max(setting.getMin(), Math.min(setting.getMax(), currentTest));
        setting.setValue(currentTest);
    }

    private void startJumpStage() {
        speedMod.setEnabled(false);
        mc.options.keyUp.setDown(false);
        RubberbandDetector.reset();

        stage = Stage.JUMP;
        low = 1.0;
        high = jumpSetting.getMax();
        attempts = 0;
        stepTicks = 0;
        jumpMod.setEnabled(true);

        // Сразу проверяем максимум прыжка!
        currentTest = high;
        jumpSetting.setValue(currentTest);
    }

    private void finishAll() {
        // Вычитаем запас ТОЛЬКО если реально был зафиксирован откат от сервера
        double finalSpeed = speedFlagged
                ? Math.max(1.0, Math.round((bestSafeSpeed - 0.05) * 100.0) / 100.0)
                : bestSafeSpeed;

        double finalJump = jumpFlagged
                ? Math.max(1.0, Math.round((bestSafeJump - 0.1) * 100.0) / 100.0)
                : bestSafeJump;

        speedSetting.setValue(finalSpeed);
        jumpSetting.setValue(finalJump);

        if (mc.options != null) {
            mc.options.keyUp.setDown(false);
            mc.options.keyJump.setDown(false);
        }

        if (speedMod != null) speedMod.setEnabled(true);
        if (jumpMod != null) jumpMod.setEnabled(true);

        ConfigManager.save();
        String status = (!speedFlagged && !jumpFlagged) ? "Ограничений нет!" : "Найдены лимиты!";
        sendChat("§a[CubeKestrel] " + status + " (" + (totalTicks / 20.0) + "с) -> Speed: "
                + finalSpeed + " | HighJump: " + finalJump);
        setEnabled(false);
    }

    @Override
    public void onDisable() {
        if (mc.options != null) {
            mc.options.keyUp.setDown(false);
            mc.options.keyJump.setDown(false);
        }
    }

    private CheatModule findModule(String name) {
        for (CheatModule m : CheatRegistry.MODULES) {
            if (m.getName().equalsIgnoreCase(name)) return m;
        }
        return null;
    }

    private void sendChat(String msg) {
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal(msg), false);
        }
    }
}
