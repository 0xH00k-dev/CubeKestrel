package com.cubekestrel.utils;

import com.cubekestrel.utils.CosmeticAssets.CosmeticItem;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class PromoManager {
    private static final String WORKER_URL = "https://promo-scubekestrel." + "0xh00k-dev.workers.dev/";
    private static final Path SAVE_PATH = FabricLoader.getInstance().getConfigDir().resolve("cubekestrel").resolve("promos.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    public static class UnlockedReward {
        public final String rewardId;
        public final String rewardName;
        public final String promoCode;

        public UnlockedReward(String rewardId, String rewardName, String promoCode) {
            this.rewardId = rewardId;
            this.rewardName = rewardName;
            this.promoCode = promoCode;
        }
    }

    private static final Map<String, UnlockedReward> UNLOCKED = new LinkedHashMap<>();
    private static String transferCode = "";
    private static String savedNickHash = "";
    private static String statusMessage = "Enter a promocode";
    private static long statusTimestampMs = 0L;
    private static boolean statusError = false;
    private static boolean busy = false;
    private static volatile boolean clearInputRequested = false;
    private static boolean loaded = false;

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.exists(SAVE_PATH)) return;
            String raw = Files.readString(SAVE_PATH, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            savedNickHash = root.has("nick_hash") ? root.get("nick_hash").getAsString() : "";
            transferCode = root.has("transfer_code") ? root.get("transfer_code").getAsString() : "";

            String curHash = getCurrentNickHash();
            if (!curHash.isEmpty() && !curHash.equals(savedNickHash)) {
                UNLOCKED.clear();
                transferCode = "";
                statusMessage = "Enter a promocode";
                statusError = false;
                return;
            }

            if (root.has("rewards") && root.get("rewards").isJsonObject()) {
                JsonObject rewObj = root.getAsJsonObject("rewards");
                for (String key : rewObj.keySet()) {
                    JsonObject item = rewObj.getAsJsonObject(key);
                    String name = item.has("name") ? item.get("name").getAsString() : key;
                    String code = item.has("code") ? item.get("code").getAsString() : "";
                    UNLOCKED.put(key.toLowerCase(), new UnlockedReward(key.toLowerCase(), name, code));
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static synchronized void save() {
        try {
            Files.createDirectories(SAVE_PATH.getParent());
            JsonObject root = new JsonObject();
            root.addProperty("nick_hash", getCurrentNickHash());
            root.addProperty("transfer_code", transferCode == null ? "" : transferCode);
            JsonObject rewObj = new JsonObject();
            for (UnlockedReward r : UNLOCKED.values()) {
                JsonObject item = new JsonObject();
                item.addProperty("name", r.rewardName);
                item.addProperty("code", r.promoCode);
                rewObj.add(r.rewardId, item);
            }
            root.add("rewards", rewObj);
            Files.writeString(SAVE_PATH, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    public static String getCurrentNick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getUser() != null && mc.getUser().getName() != null) {
            return mc.getUser().getName();
        }
        return "Player";
    }

    public static String getCurrentNickHash() {
        try {
            String clean = getCurrentNick().trim().toLowerCase();
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(clean.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 4; i++) {
                hex.append(String.format("%02X", hash[i]));
            }
            return hex.substring(0, 4) + "-" + hex.substring(4, 8);
        } catch (Exception e) {
            return "0000-0000";
        }
    }

    public static boolean hasReward(String rewardId) {
        ensureLoaded();
        if (rewardId == null) return false;
        String curHash = getCurrentNickHash();
        if (!savedNickHash.isEmpty() && !savedNickHash.equals(curHash)) {
            return false;
        }
        return UNLOCKED.containsKey(rewardId.toLowerCase());
    }

    public static boolean isItemUnlocked(CosmeticItem item) {
        if (item == null) return true;
        if ("hat_youtuber_halo".equals(item.id)) {
            return hasReward("bloger");
        }
        return true;
    }

    public static List<UnlockedReward> getUnlockedRewards() {
        ensureLoaded();
        return new ArrayList<>(UNLOCKED.values());
    }

    public static String getTransferCode() {
        ensureLoaded();
        return transferCode;
    }

    private static void setStatus(String msg, boolean error) {
        statusMessage = msg;
        statusError = error;
        statusTimestampMs = System.currentTimeMillis();
    }

    public static String getStatusMessage() {
        ensureLoaded();
        if (!busy && statusTimestampMs > 0L && (System.currentTimeMillis() - statusTimestampMs) > 5000L) {
            statusMessage = "Enter a promocode";
            statusError = false;
            statusTimestampMs = 0L;
        }
        return statusMessage;
    }

    public static boolean isStatusError() {
        getStatusMessage();
        return statusError;
    }

    public static boolean consumeClearInputRequest() {
        if (clearInputRequested) {
            clearInputRequested = false;
            return true;
        }
        return false;
    }

    public static boolean isBusy() {
        return busy;
    }

    public static void verifyAllAsync() {
        ensureLoaded();
        List<UnlockedReward> snapshot;
        synchronized (PromoManager.class) {
            if (UNLOCKED.isEmpty()) return;
            snapshot = new ArrayList<>(UNLOCKED.values());
        }
        String nickHash = getCurrentNickHash();

        CompletableFuture.runAsync(() -> {
            boolean changed = false;
            for (UnlockedReward item : snapshot) {
                if (item.promoCode == null || item.promoCode.isEmpty()) continue;
                try {
                    JsonObject reqJson = new JsonObject();
                    reqJson.addProperty("code", item.promoCode);
                    reqJson.addProperty("nick_hash", nickHash);

                    HttpRequest request = HttpRequest.newBuilder()
                            .uri(URI.create(WORKER_URL))
                            .timeout(Duration.ofSeconds(10))
                            .header("Content-Type", "application/json")
                            .header("User-Agent", "CubeKestrel-Client/1.0")
                            .POST(HttpRequest.BodyPublishers.ofString(reqJson.toString(), StandardCharsets.UTF_8))
                            .build();

                    HttpResponse<String> resp = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                    String body = resp.body() == null ? "" : resp.body().trim();
                    if (body.isEmpty()) continue;

                    JsonObject res = JsonParser.parseString(body).getAsJsonObject();
                    boolean ok = res.has("ok") && res.get("ok").getAsBoolean();

                    synchronized (PromoManager.class) {
                        if (!ok) {
                            UNLOCKED.remove(item.rewardId);
                            if (UNLOCKED.isEmpty()) {
                                transferCode = "";
                            }
                            setStatus("Enter a promocode", false);
                            changed = true;
                        } else {
                            String tr = res.has("transfer_code") ? res.get("transfer_code").getAsString() : "";
                            if (!tr.isEmpty() && !tr.equals(transferCode)) {
                                transferCode = tr;
                                changed = true;
                            }
                        }
                    }
                } catch (Exception ignored) {
                    // При отсутствии сети сохраняем локальный кэш до следующей проверки
                }
            }
            if (changed) {
                synchronized (PromoManager.class) {
                    save();
                }
            }
        });
    }

    public static void activateAsync(String rawCode) {
        ensureLoaded();
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase();
        if (code.isEmpty()) {
            setStatus("Введите промокод!", true);
            return;
        }
        if (busy) return;

        busy = true;
        setStatus("Checking promocode...", false);

        String nickHash = getCurrentNickHash();
        JsonObject reqJson = new JsonObject();
        reqJson.addProperty("code", code);
        reqJson.addProperty("nick_hash", nickHash);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(WORKER_URL))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .header("User-Agent", "CubeKestrel-Client/1.0")
                .POST(HttpRequest.BodyPublishers.ofString(reqJson.toString(), StandardCharsets.UTF_8))
                .build();

        CompletableFuture.runAsync(() -> {
            try {
                HttpResponse<String> resp = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                String body = resp.body() == null ? "" : resp.body().trim();
                JsonObject res = JsonParser.parseString(body).getAsJsonObject();
                boolean ok = res.has("ok") && res.get("ok").getAsBoolean();
                String msg = res.has("message") ? res.get("message").getAsString() : (ok ? "Активировано!" : "Ошибка активации");

                if (ok) {
                    String rewardId = res.has("reward") ? res.get("reward").getAsString().trim().toLowerCase() : "king";
                    String rewardName = res.has("reward_name") ? res.get("reward_name").getAsString() : rewardId;
                    String tr = res.has("transfer_code") ? res.get("transfer_code").getAsString() : "";

                    synchronized (PromoManager.class) {
                        UNLOCKED.put(rewardId, new UnlockedReward(rewardId, rewardName, code));
                        if (!tr.isEmpty()) transferCode = tr;
                        savedNickHash = nickHash;
                        save();
                    }
                    setStatus(msg, false);
                } else {
                    clearInputRequested = true;
                    setStatus(msg, true);
                }
            } catch (Exception e) {
                clearInputRequested = true;
                setStatus("Server connection error", true);
            } finally {
                busy = false;
            }
        });
    }
}
