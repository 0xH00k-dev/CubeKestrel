package com.cubekestrel.utils;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.HashSet;
import java.util.Set;

public class FriendManager {

    private static final Set<String> FRIENDS = new HashSet<>();

    public static void addFriend(String name) {
        if (name != null && !name.isEmpty()) {
            FRIENDS.add(name.toLowerCase());
        }
    }

    public static void removeFriend(String name) {
        if (name != null) {
            FRIENDS.remove(name.toLowerCase());
        }
    }

    public static boolean isFriend(String name) {
        return name != null && FRIENDS.contains(name.toLowerCase());
    }

    public static boolean isFriend(LivingEntity entity) {
        if (entity instanceof Player) {
            return FRIENDS.contains(entity.getName().getString().toLowerCase());
        }
        return false;
    }

    public static void clear() {
        FRIENDS.clear();
    }

    public static Set<String> getList() {
        return FRIENDS;
    }
}
