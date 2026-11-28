package com.cubekestrel.cheats.combat;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AutoTotem extends CheatModule {

    private final NumberSetting healthThreshold = addSetting(
            new NumberSetting("Здоровье (ХП)", 1.0, 20.0, 10.0, 0.5)
    );
    private final NumberSetting delayTicks = addSetting(
            new NumberSetting("Задержка (тики)", 0.0, 5.0, 1.0, 1.0)
    );
    private final BooleanSetting dangerCheck = addSetting(
            new BooleanSetting("При падении/взрывах", true)
    );
    private final BooleanSetting alwaysHold = addSetting(
            new BooleanSetting("Держать всегда", false)
    );

    private int timer = 0;

    public AutoTotem() {
        super("AutoTotem", "Авто-тотем в левую руку", "Auto-equip totem in offhand");
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;

        if (timer > 0) {
            timer--;
            return;
        }

        // Если в левой руке уже есть тотем — ничего делать не нужно
        if (mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) return;

        // Не делаем клики, если открыт сундук/верстак/печка (разрешаем только обычный инвентарь или игру без GUI)
        if (mc.screen instanceof AbstractContainerScreen<?> && !(mc.screen instanceof InventoryScreen)) {
            return;
        }

        if (!shouldEquipTotem()) return;

        int totemSlot = findTotemSlot();
        if (totemSlot == -1) return;

        // Перекладываем тотем в слот левой руки (45 в player.inventoryMenu)
        int containerId = mc.player.inventoryMenu.containerId;
        boolean hadOffhandItem = !mc.player.getOffhandItem().isEmpty();

        mc.gameMode.handleInventoryMouseClick(containerId, totemSlot, 0, ClickType.PICKUP, mc.player);
        mc.gameMode.handleInventoryMouseClick(containerId, 45, 0, ClickType.PICKUP, mc.player);
        if (hadOffhandItem) {
            mc.gameMode.handleInventoryMouseClick(containerId, totemSlot, 0, ClickType.PICKUP, mc.player);
        }

        timer = (int) Math.round(delayTicks.getValue());
    }

    private boolean shouldEquipTotem() {
        if (alwaysHold.getValue()) return true;

        float totalHealth = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        if (totalHealth <= healthThreshold.getValue()) return true;

        if (dangerCheck.getValue()) {
            // Опасное падение
            if (mc.player.fallDistance > 10.0f) return true;

            // Кристалл Края или зажжённый динамит в радиусе 6 блоков
            for (Entity entity : mc.level.entitiesForRendering()) {
                if ((entity instanceof EndCrystal || entity instanceof PrimedTnt)
                        && mc.player.distanceTo(entity) <= 6.0f) {
                    return true;
                }
            }
        }

        return false;
    }

    // Возвращает индекс слота в формате InventoryMenu (9..35 основной инвентарь, 36..44 хотбар)
    private int findTotemSlot() {
        // Сначала ищем в основном инвентаре (9..35), чтобы не занимать хотбар
        for (int i = 9; i < 36; i++) {
            if (mc.player.getInventory().getItem(i).is(Items.TOTEM_OF_UNDYING)) {
                return i;
            }
        }
        // Затем в хотбаре (0..8 -> слоты 36..44 в InventoryMenu)
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).is(Items.TOTEM_OF_UNDYING)) {
                return i + 36;
            }
        }
        return -1;
    }

    @Override
    public void onDisable() {
        timer = 0;
    }
}
