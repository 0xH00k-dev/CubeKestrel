package com.cubekestrel;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class CheatRegistry {
    public static final List<CheatModule> MODULES = new ArrayList<>();
    public static final List<String> CATEGORIES = new ArrayList<>();

    static {
        CATEGORIES.add("Combat");
        CATEGORIES.add("Misc");
        CATEGORIES.add("Movement");
        CATEGORIES.add("Render");
        CATEGORIES.add("Visual");
        MODULES.add(new com.cubekestrel.cheats.combat.KillAura());
        MODULES.add(new com.cubekestrel.cheats.combat.AutoTotem());
        MODULES.add(new com.cubekestrel.cheats.combat.BowAimbot());
        MODULES.add(new com.cubekestrel.cheats.combat.FireballReturn());
        MODULES.add(new com.cubekestrel.cheats.combat.AutoShield());
        MODULES.add(new com.cubekestrel.cheats.misc.AutoBedDefense());
        MODULES.add(new com.cubekestrel.cheats.misc.SelfDestruct());
        MODULES.add(new com.cubekestrel.cheats.misc.FriendAdder());
        MODULES.add(new com.cubekestrel.cheats.movement.ArrowDodge());
        MODULES.add(new com.cubekestrel.cheats.movement.AutoWaterDrop());
        MODULES.add(new com.cubekestrel.cheats.movement.Speed());
        MODULES.add(new com.cubekestrel.cheats.movement.Sprint());
        MODULES.add(new com.cubekestrel.cheats.movement.HighJump());
        MODULES.add(new com.cubekestrel.cheats.movement.BlockClutch());
        MODULES.add(new com.cubekestrel.cheats.movement.AutoCalibrate());
        MODULES.add(new com.cubekestrel.cheats.movement.Scaffold());
        MODULES.add(new com.cubekestrel.cheats.render.Freecam());
        MODULES.add(new com.cubekestrel.cheats.render.ItemESP());
        MODULES.add(new com.cubekestrel.cheats.render.Trajectories());
        MODULES.add(new com.cubekestrel.cheats.render.ShopSpy());
        MODULES.add(new com.cubekestrel.cheats.render.BedRadar());
        MODULES.add(new com.cubekestrel.cheats.render.Fullbright());
        MODULES.add(new com.cubekestrel.cheats.render.PlayerESP());
        MODULES.add(new com.cubekestrel.cheats.render.XRay());
        MODULES.add(new com.cubekestrel.cheats.render.HUD());
        MODULES.add(new com.cubekestrel.cheats.visual.VisualEffects());
        MODULES.add(new com.cubekestrel.cheats.visual.Cosmetics());
    }

    public static List<String> getCategories() {
        return CATEGORIES;
    }

    public static List<CheatModule> getByCategory(String category) {
        return MODULES.stream()
                .filter(m -> m.getCategory().equalsIgnoreCase(category))
                .collect(Collectors.toList());
    }
}
