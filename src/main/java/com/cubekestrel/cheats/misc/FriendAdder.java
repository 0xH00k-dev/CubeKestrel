package com.cubekestrel.cheats.misc;

import com.cubekestrel.CheatModule;
import com.cubekestrel.ConfigManager;
import com.cubekestrel.utils.FriendManager;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

public class FriendAdder extends CheatModule {

    private boolean wasMouseDown = false;

    public FriendAdder() {
        super("FriendAdder", "Друзья по клику СКМ", "Middle-click friend manager");
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.level == null) return;

        boolean isMouseDown = GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), 2) == 1;

        if (isMouseDown && !wasMouseDown) {
            HitResult hit = mc.hitResult;

            if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof Player targetPlayer) {
                String name = targetPlayer.getName().getString();

                if (FriendManager.isFriend(name)) {
                    FriendManager.removeFriend(name);
                    mc.player.sendSystemMessage(Component.literal("§c[Friend] §fУдалён друг: §e" + name));
                } else {
                    FriendManager.addFriend(name);
                    mc.player.sendSystemMessage(Component.literal("§a[Friend] §fДобавлен друг: §e" + name));
                }
                ConfigManager.save();
            }
        }

        wasMouseDown = isMouseDown;
    }
}
