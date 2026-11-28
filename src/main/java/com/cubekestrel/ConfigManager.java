package com.cubekestrel;

import com.cubekestrel.cheats.render.XRay;
import com.cubekestrel.utils.FriendManager;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;

public class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final File CONFIG_FILE = FabricLoader.getInstance().getConfigDir().resolve("cubekestrel.json").toFile();
    public static boolean isLoading = false;

    public static void save() {
        if (isLoading) return;
        try {
            JsonObject root = new JsonObject();

            for (CheatModule mod : CheatRegistry.MODULES) {
                String moduleKey = mod.getCategory() + "." + mod.getName();
                JsonObject modObj = new JsonObject();

                modObj.addProperty("enabled", !(mod instanceof com.cubekestrel.cheats.misc.SelfDestruct) && mod.isEnabled());
                modObj.addProperty("key", mod.getKey());

                if (!mod.getSettings().isEmpty()) {
                    JsonObject settingsObj = new JsonObject();
                    for (NumberSetting setting : mod.getSettings()) {
                        settingsObj.addProperty(setting.getName(), setting.getValue());
                    }
                    modObj.add("settings", settingsObj);
                }

                if (!mod.getBoolSettings().isEmpty()) {
                    JsonObject boolsObj = new JsonObject();
                    for (BooleanSetting b : mod.getBoolSettings()) {
                        boolsObj.addProperty(b.getName(), b.getValue());
                    }
                    modObj.add("booleans", boolsObj);
                }

                root.add(moduleKey, modObj);
            }

            // Сохраняем друзей
            JsonArray friendsArr = new JsonArray();
            for (String friend : FriendManager.getList()) {
                friendsArr.add(friend);
            }
            root.add("friends", friendsArr);
            JsonObject xrayOresObj = new JsonObject();
            for (XRay.OreEntry ore : XRay.ORES) {
                JsonObject o = new JsonObject();
                o.addProperty("enabled", ore.enabled);
                o.addProperty("color", ore.color);
                xrayOresObj.add(ore.id, o);
            }
            root.add("xray_ores", xrayOresObj);
            root.addProperty("theme", ClickGuiScreen.getThemeMode());

            CONFIG_FILE.getParentFile().mkdirs();
            try (FileWriter writer = new FileWriter(CONFIG_FILE, StandardCharsets.UTF_8)) {
                GSON.toJson(root, writer);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void load() {
        if (!CONFIG_FILE.exists()) return;
        isLoading = true;
        try (FileReader reader = new FileReader(CONFIG_FILE, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonObject()) return;

            JsonObject root = parsed.getAsJsonObject();

            for (CheatModule mod : CheatRegistry.MODULES) {
                String moduleKey = mod.getCategory() + "." + mod.getName();
                if (!root.has(moduleKey)) continue;

                JsonObject modObj = root.getAsJsonObject(moduleKey);

                if (modObj.has("key")) {
                    mod.setKey(modObj.get("key").getAsInt());
                }

                if (modObj.has("settings") && modObj.get("settings").isJsonObject()) {
                    JsonObject settingsObj = modObj.getAsJsonObject("settings");
                    for (NumberSetting setting : mod.getSettings()) {
                        if (settingsObj.has(setting.getName())) {
                            setting.setValue(settingsObj.get(setting.getName()).getAsDouble());
                        }
                    }
                }

                if (modObj.has("booleans") && modObj.get("booleans").isJsonObject()) {
                    JsonObject boolsObj = modObj.getAsJsonObject("booleans");
                    for (BooleanSetting b : mod.getBoolSettings()) {
                        if (boolsObj.has(b.getName())) {
                            b.setValue(boolsObj.get(b.getName()).getAsBoolean());
                        }
                    }
                }

                if (modObj.has("enabled") && modObj.get("enabled").getAsBoolean()) {
                    mod.setEnabled(true);
                }
            }

            if (root.has("xray_ores") && root.get("xray_ores").isJsonObject()) {
                JsonObject xo = root.getAsJsonObject("xray_ores");
                for (XRay.OreEntry ore : XRay.ORES) {
                    if (xo.has(ore.id) && xo.get(ore.id).isJsonObject()) {
                        JsonObject o = xo.getAsJsonObject(ore.id);
                        if (o.has("enabled")) ore.enabled = o.get("enabled").getAsBoolean();
                        if (o.has("color")) ore.color = o.get("color").getAsInt();
                    }
                }
            }
            if (root.has("theme")) {
                ClickGuiScreen.setThemeMode(root.get("theme").getAsInt());
            }

            if (root.has("friends") && root.get("friends").isJsonArray()) {
                FriendManager.clear();
                for (JsonElement el : root.getAsJsonArray("friends")) {
                    FriendManager.addFriend(el.getAsString());
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            isLoading = false;
        }
    }
}
