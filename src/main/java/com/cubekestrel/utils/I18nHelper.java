package com.cubekestrel.utils;

import net.minecraft.client.Minecraft;
import java.util.HashMap;
import java.util.Map;

public class I18nHelper {
    private static final Map<String, String> EN_SETTINGS = new HashMap<>();

    static {
        EN_SETTINGS.put("Дистанция удара", "Attack Range");
        EN_SETTINGS.put("Игроки", "Players");
        EN_SETTINGS.put("Враждебные мобы", "Hostile Mobs");
        EN_SETTINGS.put("Животные", "Animals");
        EN_SETTINGS.put("Только криты", "Criticals Only");
        EN_SETTINGS.put("Стрейф вокруг цели", "Target Strafe");
        EN_SETTINGS.put("Радиус круга", "Strafe Radius");
        EN_SETTINGS.put("Прыгать в стрейфе", "Jump in Strafe");
        EN_SETTINGS.put("Защита от обрывов", "Cliff Protection");
        EN_SETTINGS.put("Здоровье (ХП)", "Health (HP)");
        EN_SETTINGS.put("Задержка (тики)", "Delay (Ticks)");
        EN_SETTINGS.put("При падении/взрывах", "On Fall / Explosions");
        EN_SETTINGS.put("Держать всегда", "Always Hold");
        EN_SETTINGS.put("Дистанция", "Range");
        EN_SETTINGS.put("Зона захвата (FOV)", "Capture FOV");
        EN_SETTINGS.put("Плавность", "Smoothness");
        EN_SETTINGS.put("Мобы", "Mobs");
        EN_SETTINGS.put("Упреждение", "Movement Prediction");
        EN_SETTINGS.put("Радиус удара", "Hit Radius");
        EN_SETTINGS.put("Скрытая наводка (GCD)", "Silent Aim (GCD)");
        EN_SETTINGS.put("Не бить свои шары", "Ignore Own Fireballs");
        EN_SETTINGS.put("Радиус реакции", "Reaction Range");
        EN_SETTINGS.put("От ударов игроков", "Block Melee");
        EN_SETTINGS.put("От стрел и фаерболов", "Block Projectiles");
        EN_SETTINGS.put("Доворот на угрозу", "Face Threat");
        EN_SETTINGS.put("Авто-обход кровати", "Auto Bed Path");
        EN_SETTINGS.put("Скрытая наводка", "Silent Rotation");
        EN_SETTINGS.put("Длительность (тики)", "Duration (Ticks)");
        EN_SETTINGS.put("Прыжок при уклонении", "Jump on Dodge");
        EN_SETTINGS.put("Не шагать в пропасть", "Avoid Void");
        EN_SETTINGS.put("Дистанция падения", "Fall Distance");
        EN_SETTINGS.put("Задержка забора", "Pickup Delay");
        EN_SETTINGS.put("Ведро воды", "Water Bucket");
        EN_SETTINGS.put("Рыхлый снег", "Powder Snow");
        EN_SETTINGS.put("Лодки", "Boats");
        EN_SETTINGS.put("Паутина", "Cobweb");
        EN_SETTINGS.put("Забирать воду/снег", "Collect Water/Snow");
        EN_SETTINGS.put("Брать из инвентаря", "Pull from Inventory");
        EN_SETTINGS.put("Множитель скорости", "Speed Multiplier");
        EN_SETTINGS.put("Множитель прыжка", "Jump Multiplier");
        EN_SETTINGS.put("Разворот (тики)", "Turn Ticks");
        EN_SETTINGS.put("Shift при развороте", "Sneak on Edge");
        EN_SETTINGS.put("Скорость", "Speed");
        EN_SETTINGS.put("Выключать при уроне", "Disable on Damage");
        EN_SETTINGS.put("3D-рамка и кольцо", "3D Box & Ring");
        EN_SETTINGS.put("Названия и кол-во (x4)", "Names & Count");
        EN_SETTINGS.put("Только ценный лут", "Valuable Loot Only");
        EN_SETTINGS.put("Свой прицел в руке", "Own Aim Preview");
        EN_SETTINGS.put("Чужие в полёте", "Others in Flight");
        EN_SETTINGS.put("Луки и стрелы", "Bows & Arrows");
        EN_SETTINGS.put("Арбалеты", "Crossbows");
        EN_SETTINGS.put("Эндер-жемчуг", "Ender Pearls");
        EN_SETTINGS.put("Метка приземления перки", "Pearl Landing Marker");
        EN_SETTINGS.put("Снежки / яйца / зелья", "Snowballs / Eggs / Potions");
        EN_SETTINGS.put("Дальность сканера", "Scanner Range");
        EN_SETTINGS.put("Показывать над врагами", "Show Above Enemies");
        EN_SETTINGS.put("Запоминать мечи и луки", "Track Swords & Bows");
        EN_SETTINGS.put("Радиус сканера", "Scan Radius");
        EN_SETTINGS.put("Показывать слои защиты", "Show Defense Layers");
        EN_SETTINGS.put("3D-рамка кровати", "3D Bed Box");
        EN_SETTINGS.put("3D-уголки (Corner Box)", "3D Corner Box");
        EN_SETTINGS.put("Внутреннее свечение", "Inner Glow");
        EN_SETTINGS.put("Выделять невидимок", "Highlight Invisibles");
        EN_SETTINGS.put("Отрисовка ХП", "Render Health");
        EN_SETTINGS.put("Анимация блоков", "Block Animations");
        EN_SETTINGS.put("Анимация ударов", "Hit Animations");
        EN_SETTINGS.put("Круги при прыжке", "Jump Circles");
        EN_SETTINGS.put("Шлейф бега (Trail)", "Player Trail");
        EN_SETTINGS.put("Логотип в мире", "3D World Logo");
        EN_SETTINGS.put("Прозрачность заливки", "Fill Opacity");
        EN_SETTINGS.put("Только у пещер (Anti-Xray)", "Exposed Only (Anti-Xray)");
        EN_SETTINGS.put("Diamond (Алмазы)", "Diamond");
        EN_SETTINGS.put("Ancient Debris (Незерит)", "Ancient Debris");
        EN_SETTINGS.put("Emerald (Изумруды)", "Emerald");
        EN_SETTINGS.put("Gold (Золото)", "Gold");
        EN_SETTINGS.put("Iron (Железо)", "Iron");
        EN_SETTINGS.put("Redstone (Редстоун)", "Redstone");
        EN_SETTINGS.put("Lapis (Лазурит)", "Lapis");
        EN_SETTINGS.put("Coal (Уголь)", "Coal");
        EN_SETTINGS.put("Свой единый цвет", "Custom Single Color");
        EN_SETTINGS.put("Красный (R)", "Red (R)");
        EN_SETTINGS.put("Зелёный (G)", "Green (G)");
        EN_SETTINGS.put("Синий (B)", "Blue (B)");
    }

    public static boolean isRussian() {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.options != null && mc.options.languageCode != null) {
            return mc.options.languageCode.toLowerCase().startsWith("ru");
        }
        return false;
    }

    public static String tr(String ru, String en) {
        return isRussian() ? ru : en;
    }

    public static String translateSetting(String ruName) {
        if (isRussian()) return ruName;
        return EN_SETTINGS.getOrDefault(ruName, ruName);
    }
}
