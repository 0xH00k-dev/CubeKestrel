package com.cubekestrel.cheats.visual;

import com.cubekestrel.CheatModule;
import com.cubekestrel.CheatRegistry;
import com.cubekestrel.utils.CosmeticAssets;
import com.cubekestrel.utils.PromoManager;
import com.cubekestrel.utils.CosmeticAssets.CosmeticItem;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.server.packs.resources.Resource;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public class Cosmetics extends CheatModule {

    public static CosmeticItem equippedHat = CosmeticAssets.HATS.getFirst();
    public static CosmeticItem equippedShoulderPet = null;
    public static CosmeticItem equippedWings = CosmeticAssets.WINGS.getFirst();
    public static final CosmeticItem[] equippedPets = new CosmeticItem[]{
            CosmeticAssets.PETS.get(1), // По умолчанию Пчела
            CosmeticAssets.PETS.get(4), // И Мини-Крипер
            null
    };

    private static boolean eventRegistered = false;
    private static Cosmetics INSTANCE = null;

    public static boolean isCosmeticsEnabled() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }
    private static int lastAnimTick = -1;
    private static float currentWingLight = 1.0f;
    private static float smoothHorizSpeed = 0.0f;
    private static float smoothVertVel = 0.0f;
    private static float wingAnimPhase = 0.0f;
    private static long lastWingFrameMs = 0L;
    public static boolean bypassScreenshotHook = false;
    private static long photoSequenceStartMs = 0L;
    private static boolean photoSnapTaken = false;
    private static VillagerModel<?> cachedVillagerModel = null;
    private static final ResourceLocation FARMER_HAT_TEX = ResourceLocation.withDefaultNamespace("textures/entity/villager/profession/farmer.png");
    private static float prevElytraYaw = 0.0f;
    private static float smoothRollDeg = 0.0f;

    public Cosmetics() {
        super("Cosmetics", "ПКМ — 3D-гардероб и питомцы", "RMB — 3D wardrobe & pets");
        INSTANCE = this;
        if (!eventRegistered) {
            eventRegistered = true;
            WorldRenderEvents.AFTER_TRANSLUCENT.register(this::onWorldRender);
            HudRenderCallback.EVENT.register((graphics, tickCounter) -> {
                if (photoSequenceStartMs <= 0L) return;
                Minecraft client = Minecraft.getInstance();
                long elapsed = System.currentTimeMillis() - photoSequenceStartMs;

                // Ровно на 650-й мс (когда питомцы полностью выехали снизу и позируют в кадре) делаем сам скриншот ДО белой вспышки!
                if (elapsed >= 650L && !photoSnapTaken && client.player != null && client.level != null) {
                    photoSnapTaken = true;
                    client.level.playLocalSound(client.player.getX(), client.player.getY(), client.player.getZ(),
                            net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(),
                            net.minecraft.sounds.SoundSource.MASTER, 1.0f, 1.85f, false);
                    bypassScreenshotHook = true;
                    try {
                        net.minecraft.client.Screenshot.grab(client.gameDirectory, client.getMainRenderTarget(),
                                msg -> client.execute(() -> client.gui.getChat().addMessage(msg)));
                    } finally {
                        bypassScreenshotHook = false;
                    }
                }

                // Сразу после снимка (на 670-й мс) даём яркую белую фотовспышку со сбросом ShaderColor!
                long flashElapsed = elapsed - 670L;
                if (flashElapsed >= 0L && flashElapsed < 450L) {
                    graphics.flush();
                    RenderSystem.enableBlend();
                    RenderSystem.defaultBlendFunc();
                    RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                    float alpha = 1.0f - (flashElapsed / 450.0f);
                    alpha = alpha * alpha;
                    int a = Math.min(240, Math.max(0, (int) (alpha * 240.0f)));
                    int color = (a << 24) | 0x00FFFFFF;
                    graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), color);
                    graphics.flush();
                }
            });
        }
    }

    // Запускает отложенный скриншот: питомцы плавно выезжают снизу экрана (0..650мс), затем делается снимок и вспышка!
    public static boolean triggerPhotoEasterEgg() {
        Minecraft mc = Minecraft.getInstance();
        if (!isCosmeticsEnabled() || mc.player == null || mc.level == null) return false;
        boolean hasPets = false;
        for (CosmeticItem p : equippedPets) {
            if (p != null) { hasPets = true; break; }
        }
        if (!hasPets) return false;

        long now = System.currentTimeMillis();
        if (photoSequenceStartMs > 0L && (now - photoSequenceStartMs) < 1900L) return true;

        photoSequenceStartMs = now;
        photoSnapTaken = false;
        return true;
    }

    private static float getPhotoSlideProgress() {
        if (photoSequenceStartMs <= 0L) return 0.0f;
        long elapsed = System.currentTimeMillis() - photoSequenceStartMs;
        if (elapsed < 0L || elapsed > 1850L) {
            photoSequenceStartMs = 0L;
            return 0.0f;
        }
        if (elapsed < 650L) {
            float t = elapsed / 650.0f;
            float inv = 1.0f - t;
            return 1.0f - inv * inv * inv;
        }
        if (elapsed < 1300L) {
            return 1.0f;
        }
        float t = (elapsed - 1300L) / 550.0f;
        return 1.0f - (t * t);
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.level == null) return;
        if (photoSequenceStartMs > 0L && !photoSnapTaken) {
            long elapsed = System.currentTimeMillis() - photoSequenceStartMs;
            if (elapsed >= 650L) {
                photoSnapTaken = true;
                mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(),
                        net.minecraft.sounds.SoundSource.MASTER, 1.0f, 1.85f, false);
                bypassScreenshotHook = true;
                try {
                    net.minecraft.client.Screenshot.grab(mc.gameDirectory, mc.getMainRenderTarget(),
                            msg -> mc.execute(() -> mc.gui.getChat().addMessage(msg)));
                } finally {
                    bypassScreenshotHook = false;
                }
            }
        }
    }

    private void onWorldRender(WorldRenderContext context) {
        if (!isEnabled() || mc.player == null || mc.level == null) return;
        if (mc.options.getCameraType() == CameraType.FIRST_PERSON && getPhotoSlideProgress() <= 0.001f) return;

        PoseStack poseStack = context.matrixStack();
        if (poseStack == null) return;

        Vec3 camPos = context.camera().getPosition();
        float pt = context.tickCounter().getGameTimeDeltaPartialTick(true);
        double px = Mth.lerp(pt, mc.player.xOld, mc.player.getX());
        double py = Mth.lerp(pt, mc.player.yOld, mc.player.getY());
        double pz = Mth.lerp(pt, mc.player.zOld, mc.player.getZ());

        poseStack.pushPose();
        poseStack.translate(px - camPos.x, py - camPos.y, pz - camPos.z);

        float bodyYaw = Mth.lerp(pt, mc.player.yBodyRotO, mc.player.yBodyRot);
        render3DCosmeticsAtOrigin(poseStack, context.consumers(), mc.player.getBbHeight(), mc.player.isCrouching(), bodyYaw, pt);

        poseStack.popPose();
    }


    // Вычисляет реальный коэффициент яркости (0.24f .. 1.0f) в позиции игрока с учётом времени суток и света от блоков/факелов

    // Читает состояние модуля Fullbright напрямую из CheatRegistry (синхронизировано с конфигом cubekestrel.json)
    private static boolean isFullbrightActive(Minecraft mc) {
        for (CheatModule m : CheatRegistry.MODULES) {
            if (m.getName().equalsIgnoreCase("Fullbright") && m.isEnabled()) return true;
        }
        return mc.player != null && mc.player.hasEffect(MobEffects.NIGHT_VISION);
    }

    private static float getWorldLightFactor(Minecraft mc) {
        if (mc.level == null || mc.player == null || isFullbrightActive(mc)) return 1.0f;
        BlockPos pos = BlockPos.containing(mc.player.getX(), mc.player.getY() + 1.0, mc.player.getZ());
        int blockLight = mc.level.getBrightness(LightLayer.BLOCK, pos);
        int skyLight = mc.level.getBrightness(LightLayer.SKY, pos);
        float skyDarken = mc.level.getSkyDarken() / 11.0f; // 0.0 днём -> 1.0 ночью
        float effectiveSky = skyLight * (1.0f - skyDarken * 0.85f);
        float maxLight = Math.max(blockLight, effectiveSky);
        return Mth.clamp(0.15f + (maxLight / 15.0f) * 0.85f, 0.15f, 1.0f);
    }

    public static void render3DCosmeticsAtOrigin(PoseStack poseStack, MultiBufferSource bufferSource, float entityHeight, boolean crouching, float bodyYawDeg, float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        float orbitPeriodMs = 3600.0f;
        float spin = (now % 3600L) / orbitPeriodMs * (float) (Math.PI * 2.0);
        int currentTick = (int) (now / 50L);

        // 1. Рендер 3D-ШЛЯПЫ на голове
        // 2. Рендер НАСТОЯЩИХ 3D-МОБОВ из Minecraft вокруг игрока (цикл 3 круга = 10800 мс)
        int activeCount = 0;
        boolean hasCreeper = false;
        for (CosmeticItem p : equippedPets) {
            if (p != null) {
                activeCount++;
                if (p.id.equals("pet_creeper")) hasCreeper = true;
            }
        }

        if (activeCount > 0 && bufferSource != null) {
            
            boolean isFirstPerson = mc.options.getCameraType() == CameraType.FIRST_PERSON && getPhotoSlideProgress() <= 0.001f;
            EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
            int worldPackedLight = (mc.player != null && !isFullbrightActive(mc)) ? dispatcher.getPackedLightCoords(mc.player, partialTicks) : 0xF000F0;
            int slotIndex = 0;
            boolean isNewTick = (currentTick != lastAnimTick);

            // Фазы 3-кругового цикла (10800 мс = 3 круга по 3600 мс):
            // 8300..9500 мс: Крипер надувается, Эндермен тепается на голову игрока с частицами портала
            // 9500..10000 мс (ровно 0.5 сек): Взрыв крипера -> все питомцы (кроме Эндермена) умирают
            // 10000..10080 мс: Все возвращаются как от Тотема Бессмертия (TOTEM_OF_UNDYING), Эндермен тепается обратно на орбиту!
            long cycle3Ms = now % 10800L;
            boolean isPhotoActive = getPhotoSlideProgress() > 0.001f;
            boolean creeperSwelling = !isPhotoActive && hasCreeper && cycle3Ms >= 8000L && 9500L > cycle3Ms;
            boolean endermanOnHead = !isPhotoActive && hasCreeper && cycle3Ms >= 9000L && 10000L > cycle3Ms;
            boolean petsDying = !isPhotoActive && hasCreeper && cycle3Ms >= 9500L && 10000L > cycle3Ms;

            boolean justEnderToHead = hasCreeper && cycle3Ms >= 9000L && 9060L > cycle3Ms;
            boolean justExploded = hasCreeper && cycle3Ms >= 9500L && 9560L > cycle3Ms;
            boolean justTotemRevive = hasCreeper && cycle3Ms >= 10000L && 10060L > cycle3Ms;

            for (int i = 0; !(i >= 3); i++) {
                CosmeticItem petItem = equippedPets[i];
                if (petItem == null) continue;

                LivingEntity mob = CosmeticAssets.getOrCreateMobEntity(petItem);
                if (mob == null) continue;

                boolean isEnderman = petItem.id.equals("pet_enderman");
                boolean isCreeper = petItem.id.equals("pet_creeper");

                float photoSlide = getPhotoSlideProgress();
                double orbitAngle = spin + slotIndex * (Math.PI * 2.0 / activeCount);
                double bobY = Math.sin(spin * 2.5 + slotIndex) * 0.11;
                float petX = (float) (Math.cos(orbitAngle) * 0.95);
                float basePetY = (mc.player != null && mc.player.isFallFlying()) ? 0.68f : 1.42f;
                float petY = basePetY + (float) bobY;
                float petZ = (float) (Math.sin(orbitAngle) * 0.95);

                Vec3 photoToCam = null;
                if (photoSlide > 0.001f && mc.player != null) {
                    // Работает одинаково и от 1-го, и от 3-го лица: считаем позицию и полный 3D-вектор взгляда в объектив!
                    net.minecraft.client.Camera cam = mc.gameRenderer.getMainCamera();
                    Vec3 camPos = cam.getPosition();
                    double px = Mth.lerp(partialTicks, mc.player.xOld, mc.player.getX());
                    double py = Mth.lerp(partialTicks, mc.player.yOld, mc.player.getY());
                    double pz = Mth.lerp(partialTicks, mc.player.zOld, mc.player.getZ());

                    var lookF = cam.getLookVector();
                    var leftF = cam.getLeftVector();
                    var upF = cam.getUpVector();
                    Vec3 look = new Vec3(lookF.x(), lookF.y(), lookF.z()).normalize();
                    Vec3 right = new Vec3(-leftF.x(), -leftF.y(), -leftF.z()).normalize();
                    Vec3 camUp = new Vec3(upF.x(), upF.y(), upF.z()).normalize();

                    double dist = 1.45;
                    double sideOffset = (slotIndex - (activeCount - 1) * 0.5) * 0.44;
                    double downOffset = Mth.lerp(photoSlide, -1.35, -0.78) + Math.sin(spin * 3.0 + slotIndex) * 0.012;

                    Vec3 worldTarget = camPos
                            .add(look.scale(dist))
                            .add(right.scale(sideOffset))
                            .add(camUp.scale(downOffset));

                    petX = (float) (worldTarget.x - px);
                    petY = (float) (worldTarget.y - py);
                    petZ = (float) (worldTarget.z - pz);
                    photoToCam = camPos.subtract(worldTarget.add(0.0, 0.22, 0.0)).normalize();
                }

                // Медленный высокий прыжок Слайма без долгой паузы на полу (отскок сразу после касания)
                double rawJump = Math.abs(Math.sin(spin * 1.45 + slotIndex * 2.1));
                float slimeJumpPhase = (float) Math.pow(rawJump, 0.72);
                if (mob instanceof Slime) {
                    petY = 1.05f + slimeJumpPhase * 0.75f;
                }

                if (isEnderman && endermanOnHead) {
                    petX = 0.0f;
                    petY = entityHeight + (crouching ? 0.02f : 0.12f);
                    petZ = 0.0f;
                }

                mob.setOnGround(false);
                mob.setNoGravity(true);
                mob.setDeltaMovement(new Vec3(0.15, 0.05, 0.15));

                // Плавно продвигаем шаг ног на каждом тике без обнуления (никаких рывков!)
                if (isNewTick) {
                    mob.tickCount++;
                    float walkStep = (mob instanceof Parrot) ? 0.22f : 0.52f;
                    mob.walkAnimation.update(walkStep, 0.85f);

                    if (mob instanceof Parrot parrot) {
                        parrot.setOnGround(false);
                        parrot.oFlap = parrot.flap;
                        parrot.oFlapSpeed = parrot.flapSpeed;
                        parrot.flapSpeed = 0.55f;
                        parrot.flap += 0.38f;
                    } else if (mob instanceof Slime slime) {
                        slime.oSquish = slime.squish;
                        slime.squish = (slimeJumpPhase < 0.18f) ? -0.50f : (slimeJumpPhase > 0.65f ? 0.35f : 0.0f);
                    } else if (mob instanceof Creeper creeper) {
                        creeper.setSwellDir(creeperSwelling ? 1 : -1);
                        creeper.tick();
                        if (justExploded && !isFirstPerson && mc.level != null && mc.player != null) {
                            double ex = mc.player.getX() + petX;
                            double ey = mc.player.getY() + petY + 0.15;
                            double ez = mc.player.getZ() + petZ;
                            mc.level.addParticle(ParticleTypes.EXPLOSION, ex, ey, ez, 0.0, 0.0, 0.0);
                            for (int p = 0; !(p >= 8); p++) {
                                mc.level.addParticle(ParticleTypes.POOF,
                                        ex + (Math.random() - 0.5) * 0.35,
                                        ey + (Math.random() - 0.5) * 0.35,
                                        ez + (Math.random() - 0.5) * 0.35,
                                        (Math.random() - 0.5) * 0.15, Math.random() * 0.12, (Math.random() - 0.5) * 0.15);
                            }
                        }
                    } else if (mob instanceof Blaze blaze) {
                        if (!isFirstPerson && mc.level != null && mc.player != null && currentTick % 3 == 0) {
                            mc.level.addParticle(ParticleTypes.SMALL_FLAME,
                                    mc.player.getX() + petX + (Math.random() - 0.5) * 0.35,
                                    mc.player.getY() + petY + 0.10 + Math.random() * 0.3,
                                    mc.player.getZ() + petZ + (Math.random() - 0.5) * 0.35,
                                    0.0, 0.02, 0.0);
                        }
                    }

                    if (isEnderman && !isFirstPerson && mc.level != null && mc.player != null) {
                        if (justEnderToHead || justTotemRevive || (endermanOnHead && currentTick % 3 == 0)) {
                            for (int p = 0; !(p >= 8); p++) {
                                mc.level.addParticle(ParticleTypes.PORTAL,
                                        mc.player.getX() + petX + (Math.random() - 0.5) * 0.4,
                                        mc.player.getY() + petY + Math.random() * 0.5,
                                        mc.player.getZ() + petZ + (Math.random() - 0.5) * 0.4,
                                        (Math.random() - 0.5) * 0.25, (Math.random() - 0.5) * 0.25, (Math.random() - 0.5) * 0.25);
                            }
                        }
                    }

                    if (petsDying && !isEnderman && !isCreeper) {
                        mob.hurtTime = 10;
                        mob.deathTime = (int) ((cycle3Ms - 9500L) / 28L);
                    } else {
                        mob.hurtTime = 0;
                        mob.deathTime = 0;
                        if (justTotemRevive && !isEnderman && !isCreeper && !isFirstPerson && mc.level != null && mc.player != null) {
                            for (int p = 0; !(p >= 14); p++) {
                                mc.level.addParticle(ParticleTypes.TOTEM_OF_UNDYING,
                                        mc.player.getX() + petX,
                                        mc.player.getY() + petY + 0.15,
                                        mc.player.getZ() + petZ,
                                        (Math.random() - 0.5) * 0.28, Math.random() * 0.25, (Math.random() - 0.5) * 0.28);
                            }
                        }
                    }
                }

                float mobScale = Math.min(0.42f, 0.58f / Math.max(0.6f, mob.getBbHeight()));
                if (isEnderman) {
                    mobScale *= 1.55f;
                }
                if (isEnderman) {
                    mobScale *= 1.55f;
                }
                float scaleX = mobScale;
                float scaleY = mobScale;
                float scaleZ = mobScale;
                if (mob instanceof Slime) {
                    // Чем ближе к полу (slimeJumpPhase -> 0), тем сильнее Слайм раздувается (до 2.6x) и расплющивается!
                    float groundFactor = 1.0f - slimeJumpPhase;
                    float squashExpand = 1.0f + groundFactor * groundFactor * 1.65f;
                    scaleX = mobScale * squashExpand;
                    scaleZ = mobScale * squashExpand;
                    scaleY = mobScale * (1.15f - groundFactor * 0.35f);
                }

                // Добавляем живое покачивание крыльев/корпуса для Пчелы, Тихони, Аксолотля и Фантома на каждом кадре!
                float bodyRoll = 0.0f;
                float bodyPitch = 0.0f;
                if (mob instanceof Bee || mob instanceof Allay) {
                    bodyRoll = (float) Math.sin(now * 0.008 + slotIndex) * 0.11f;
                    bodyPitch = 0.12f + (float) Math.cos(now * 0.006 + slotIndex) * 0.05f;
                } else if (mob instanceof Axolotl) {
                    bodyRoll = (float) Math.sin(now * 0.005 + slotIndex) * 0.13f;
                    bodyPitch = (float) Math.cos(now * 0.005 + slotIndex) * 0.08f;
                } else if (mob instanceof Phantom) {
                    bodyPitch = (float) Math.sin(now * 0.0045 + slotIndex) * 0.14f;
                    bodyRoll = (float) Math.cos(now * 0.004 + slotIndex) * 0.10f;
                }

                poseStack.pushPose();
                poseStack.translate(petX, petY, petZ);
                float photoHeadPitch = 0.0f;
                if (photoToCam != null) {
                    // Тело стоит строго вертикально (поворот только по Yaw), чтобы не падать при взгляде вниз, а голова смотрит в камеру!
                    float yawToCam = (float) Math.atan2(photoToCam.x, photoToCam.z);
                    double horizDist = Math.sqrt(photoToCam.x * photoToCam.x + photoToCam.z * photoToCam.z);
                    photoHeadPitch = (float) Math.toDegrees(-Math.atan2(photoToCam.y, horizDist));
                    poseStack.mulPose(new Quaternionf().rotationY(yawToCam));
                } else {
                    float renderYaw = (isEnderman && endermanOnHead) ? (float) Math.toRadians(-mc.player.getYRot()) : (float) (-orbitAngle);
                    poseStack.mulPose(new Quaternionf().rotationY(renderYaw).rotateX(bodyPitch).rotateZ(bodyRoll));
                }
                poseStack.scale(scaleX, scaleY, scaleZ);

                mob.setYRot(0.0f);
                mob.yRotO = 0.0f;
                mob.yBodyRot = 0.0f;
                mob.yBodyRotO = 0.0f;
                mob.yHeadRot = 0.0f;
                mob.yHeadRotO = 0.0f;
                mob.setXRot(photoHeadPitch);
                mob.xRotO = photoHeadPitch;

                dispatcher.setRenderShadow(false);
                dispatcher.render(mob, 0.0, 0.0, 0.0, 0.0f, partialTicks, poseStack, bufferSource, worldPackedLight);
                dispatcher.setRenderShadow(true);

                // Дорисовываем 3 яруса вращающихся огненных стержней вокруг головы Ифрита (все 12 палок)
                if (petItem.id.equals("pet_blaze") && !petsDying) {
                    renderBlazeRods3D(poseStack, spin + slotIndex);
                } else if ((mob instanceof Bee || mob instanceof Allay || mob instanceof Phantom || mob instanceof Axolotl) && !petsDying) {
                    renderAnimatedLimbs3D(poseStack, mob, now, slotIndex);
                }

                poseStack.popPose();
                slotIndex++;
            }

        }

        // 3. Рендер питомца НА ПРАВОМ ПЛЕЧЕ игрока (Пчела, Попугай, Фантом, Слизень)
        if (equippedShoulderPet != null && bufferSource != null) {
            LivingEntity sMob = CosmeticAssets.getOrCreateMobEntity(equippedShoulderPet);
            if (sMob != null) {
                EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
                int shoulderLight = (mc.player != null && !isFullbrightActive(mc)) ? dispatcher.getPackedLightCoords(mc.player, partialTicks) : 0xF000F0;
                sMob.setOnGround(true);
                sMob.setNoGravity(true);
                sMob.hurtTime = 0;
                sMob.deathTime = 0;

                if (currentTick != lastAnimTick) {
                    sMob.tickCount++;
                }

                double yawRad = Math.toRadians(bodyYawDeg);
                double rightX = -Math.cos(yawRad) * 0.36;
                double rightZ = -Math.sin(yawRad) * 0.36;
                double shoulderY = (crouching ? 1.18 : 1.42);

                float sScale = (sMob instanceof Parrot) ? 0.55f
                        : (sMob instanceof Bee) ? 0.24f
                        : (sMob instanceof Phantom) ? 0.26f
                        : 0.32f;

                poseStack.pushPose();
                poseStack.translate(rightX, shoulderY, rightZ);
                poseStack.mulPose(new Quaternionf().rotationY((float) Math.toRadians(-bodyYawDeg)));
                poseStack.scale(sScale, sScale, sScale);

                sMob.setYRot(0.0f);
                sMob.yRotO = 0.0f;
                sMob.yBodyRot = 0.0f;
                sMob.yBodyRotO = 0.0f;
                sMob.yHeadRot = 0.0f;
                sMob.yHeadRotO = 0.0f;

                if (sMob instanceof Parrot parrot) {
                    parrot.setOnGround(false);
                    if (currentTick != lastAnimTick) {
                        parrot.oFlap = parrot.flap;
                        parrot.oFlapSpeed = parrot.flapSpeed;
                        parrot.flapSpeed = 0.55f;
                        parrot.flap += 0.38f;
                    }
                } else if (sMob instanceof Slime slime) {
                    slime.oSquish = 0.0f;
                    slime.squish = 0.0f;
                }

                dispatcher.setRenderShadow(false);
                dispatcher.render(sMob, 0.0, 0.0, 0.0, 0.0f, partialTicks, poseStack, bufferSource, shoulderLight);
                dispatcher.setRenderShadow(true);

                if (sMob instanceof Bee || sMob instanceof Phantom) {
                    renderAnimatedLimbs3D(poseStack, sMob, now / 3L, 99);
                }

                poseStack.popPose();
            }
        }

        if (currentTick != lastAnimTick) lastAnimTick = currentTick;
    }

    public static void renderSingleHat3D(PoseStack poseStack, CosmeticItem hat, float entityHeight, float spin) {
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Minecraft mc = Minecraft.getInstance();
        float hatLight = 0.35f + 0.65f * getWorldLightFactor(mc);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder boxBuf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = poseStack.last().pose();
        float baseY = entityHeight + 0.01f;
        float bob = (float) Math.sin(spin * 2.0f) * 0.035f;

        if (hat.id.equals("hat_tophat")) {
            // Чёрный цилиндр с широкими полями и красной лентой
            drawSolidBox(boxBuf, m, -0.36f, baseY, -0.36f, 0.36f, baseY + 0.05f, 0.36f, 0.09f, 0.09f, 0.11f, hatLight);
            drawSolidBox(boxBuf, m, -0.25f, baseY + 0.05f, -0.25f, 0.25f, baseY + 0.13f, 0.25f, 0.88f, 0.14f, 0.18f, hatLight);
            drawSolidBox(boxBuf, m, -0.24f, baseY + 0.13f, -0.24f, 0.24f, baseY + 0.44f, 0.24f, 0.09f, 0.09f, 0.11f, hatLight);
        } else if (hat.id.equals("hat_crown")) {
            // Золотая корона с зубцами и самоцветами
            drawSolidBox(boxBuf, m, -0.27f, baseY, -0.27f, 0.27f, baseY + 0.11f, 0.27f, 0.98f, 0.80f, 0.12f, hatLight);
            float[] spikes = new float[]{-0.22f, -0.04f, 0.14f};
            for (int i = 0; !(i >= spikes.length); i++) {
                float p = spikes[i];
                drawSolidBox(boxBuf, m, p, baseY + 0.11f, -0.27f, p + 0.08f, baseY + 0.22f, -0.21f, 1.00f, 0.86f, 0.18f, hatLight);
                drawSolidBox(boxBuf, m, p, baseY + 0.11f,  0.21f, p + 0.08f, baseY + 0.22f,  0.27f, 1.00f, 0.86f, 0.18f, hatLight);
                drawSolidBox(boxBuf, m, -0.27f, baseY + 0.11f, p, -0.21f, baseY + 0.22f, p + 0.08f, 1.00f, 0.86f, 0.18f, hatLight);
                drawSolidBox(boxBuf, m,  0.21f, baseY + 0.11f, p,  0.27f, baseY + 0.22f, p + 0.08f, 1.00f, 0.86f, 0.18f, hatLight);
            }
            drawSolidBox(boxBuf, m, -0.04f, baseY + 0.03f, -0.28f, 0.04f, baseY + 0.09f, -0.26f, 0.95f, 0.20f, 0.55f, 1.0f);
            drawSolidBox(boxBuf, m, -0.04f, baseY + 0.03f,  0.26f, 0.04f, baseY + 0.09f,  0.28f, 0.20f, 0.85f, 0.95f, 1.0f);
                } else if (hat.id.equals("hat_youtuber_halo")) {
            // Увеличенный объёмный красный нимб + быстрое вращение + 3D логотип YouTube
            float fastSpin = (float) ((System.currentTimeMillis() % 4500L) / 4500.0 * Math.PI * 2.0);
            float hy = baseY + 0.17f + bob;
            int segs = 24;
            float rOut = 0.36f, rIn = 0.24f;
            float ringH = 0.055f;
            for (int i = 0; !(i >= segs); i++) {
                float a1 = (float) (i * Math.PI * 2.0 / segs) + fastSpin;
                float a2 = (float) ((i + 1) * Math.PI * 2.0 / segs) + fastSpin;
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float c2 = (float) Math.cos(a2), s2 = (float) Math.sin(a2);
                addColoredQuad(boxBuf, m, c1 * rIn, hy, s1 * rIn, c1 * rOut, hy, s1 * rOut, c2 * rOut, hy, s2 * rOut, c2 * rIn, hy, s2 * rIn, 1.0f, 0.20f, 0.22f, 1.0f);
                addColoredQuad(boxBuf, m, c1 * rIn, hy + ringH, s1 * rIn, c2 * rIn, hy + ringH, s2 * rIn, c2 * rOut, hy + ringH, s2 * rOut, c1 * rOut, hy + ringH, s1 * rOut, 1.0f, 0.38f, 0.40f, 1.0f);
                addColoredQuad(boxBuf, m, c1 * rOut, hy, s1 * rOut, c1 * rOut, hy + ringH, s1 * rOut, c2 * rOut, hy + ringH, s2 * rOut, c2 * rOut, hy, s2 * rOut, 0.95f, 0.10f, 0.12f, 1.0f);
                addColoredQuad(boxBuf, m, c1 * rIn, hy, s1 * rIn, c2 * rIn, hy, s2 * rIn, c2 * rIn, hy + ringH, s2 * rIn, c1 * rIn, hy + ringH, s1 * rIn, 0.95f, 0.10f, 0.12f, 1.0f);
            }

            // Быстро вращающийся 3D-значок YouTube в центре над красным нимбом
            poseStack.pushPose();
            poseStack.translate(0.0f, hy + 0.15f, 0.0f);
            poseStack.mulPose(new Quaternionf().rotationY(-fastSpin));
            Matrix4f ym = poseStack.last().pose();

            // Красная плашка YouTube
            drawSolidBox(boxBuf, ym, -0.12f, -0.075f, -0.015f, 0.12f, 0.075f, 0.015f, 0.96f, 0.08f, 0.10f, 1.0f);
            drawSolidBox(boxBuf, ym, -0.138f, -0.054f, -0.013f, 0.138f, 0.054f, 0.013f, 0.96f, 0.08f, 0.10f, 1.0f);
            drawSolidBox(boxBuf, ym, -0.098f, -0.088f, -0.013f, 0.098f, 0.088f, 0.013f, 0.96f, 0.08f, 0.10f, 1.0f);

            // Белый треугольник Play (с обеих сторон плашки)
            drawSolidBox(boxBuf, ym, -0.032f, -0.041f, -0.019f, -0.008f, 0.041f, 0.019f, 1.0f, 1.0f, 1.0f, 1.0f);
            drawSolidBox(boxBuf, ym, -0.008f, -0.026f, -0.019f,  0.015f, 0.026f, 0.019f, 1.0f, 1.0f, 1.0f, 1.0f);
            drawSolidBox(boxBuf, ym,  0.015f, -0.012f, -0.019f,  0.039f, 0.012f, 0.019f, 1.0f, 1.0f, 1.0f, 1.0f);
            poseStack.popPose();
        } else if (hat.id.equals("hat_halo")) {
            // Светящийся парящий золотой нимб
            float hy = baseY + 0.16f + bob;
            int segs = 20;
            float rOut = 0.30f, rIn = 0.21f;
            for (int i = 0; !(i >= segs); i++) {
                float a1 = (float) (i * Math.PI * 2.0 / segs) + spin;
                float a2 = (float) ((i + 1) * Math.PI * 2.0 / segs) + spin;
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float c2 = (float) Math.cos(a2), s2 = (float) Math.sin(a2);
                addColoredQuad(boxBuf, m, c1 * rIn, hy, s1 * rIn, c1 * rOut, hy, s1 * rOut, c2 * rOut, hy, s2 * rOut, c2 * rIn, hy, s2 * rIn, 1.0f, 0.95f, 0.45f, 1.0f);
                addColoredQuad(boxBuf, m, c1 * rIn, hy + 0.04f, s1 * rIn, c2 * rIn, hy + 0.04f, s2 * rIn, c2 * rOut, hy + 0.04f, s2 * rOut, c1 * rOut, hy + 0.04f, s1 * rOut, 1.0f, 0.98f, 0.65f, 1.0f);
                addColoredQuad(boxBuf, m, c1 * rOut, hy, s1 * rOut, c1 * rOut, hy + 0.04f, s1 * rOut, c2 * rOut, hy + 0.04f, s2 * rOut, c2 * rOut, hy, s2 * rOut, 1.0f, 0.88f, 0.25f, 1.0f);
            }
        } else if (hat.id.equals("hat_straw")) {
            // Соломенная шляпа фермера-жителя (широкие рельефные поля + лента + высокая плетёная тулья)
            drawSolidBox(boxBuf, m, -0.46f, baseY - 0.02f, -0.46f, 0.46f, baseY + 0.025f, 0.46f, 0.93f, 0.79f, 0.24f, hatLight);
            // Тёмно-соломенная окантовка по краям полей (как у жителя)
            drawSolidBox(boxBuf, m, -0.47f, baseY - 0.025f, -0.47f, 0.47f, baseY + 0.01f, -0.42f, 0.76f, 0.60f, 0.15f, hatLight);
            drawSolidBox(boxBuf, m, -0.47f, baseY - 0.025f,  0.42f, 0.47f, baseY + 0.01f,  0.47f, 0.76f, 0.60f, 0.15f, hatLight);
            drawSolidBox(boxBuf, m, -0.47f, baseY - 0.025f, -0.42f, -0.42f, baseY + 0.01f, 0.42f, 0.76f, 0.60f, 0.15f, hatLight);
            drawSolidBox(boxBuf, m,  0.42f, baseY - 0.025f, -0.42f,  0.47f, baseY + 0.01f, 0.42f, 0.76f, 0.60f, 0.15f, hatLight);
            // Коричнево-красная лента у основания тульи
            drawSolidBox(boxBuf, m, -0.27f, baseY + 0.025f, -0.27f, 0.27f, baseY + 0.07f, 0.27f, 0.58f, 0.26f, 0.14f, hatLight);
            // Высокая квадратная тулья шляпы фермера
            drawSolidBox(boxBuf, m, -0.26f, baseY + 0.07f, -0.26f, 0.26f, baseY + 0.22f, 0.26f, 0.89f, 0.73f, 0.20f, hatLight);
        } else if (hat.id.equals("hat_ufo")) {
            // Парящее НЛО с голубым куполом и жёлтым лучом
            float uy = baseY + 0.18f + bob;
            drawSolidBox(boxBuf, m, -0.06f, baseY + 0.02f, -0.06f, 0.06f, uy, 0.06f, 0.98f, 0.92f, 0.35f, 0.85f);
            drawSolidBox(boxBuf, m, -0.32f, uy, -0.32f, 0.32f, uy + 0.06f, 0.32f, 0.65f, 0.72f, 0.82f, hatLight);
            drawSolidBox(boxBuf, m, -0.16f, uy + 0.06f, -0.16f, 0.16f, uy + 0.18f, 0.16f, 0.35f, 0.82f, 0.98f, 1.0f);
        } else if (hat.id.equals("hat_cap")) {
            // Синяя бейсболка с козырьком вперёд
            drawSolidBox(boxBuf, m, -0.26f, baseY, -0.26f, 0.26f, baseY + 0.14f, 0.26f, 0.16f, 0.42f, 0.92f, hatLight);
            drawSolidBox(boxBuf, m, -0.24f, baseY, -0.44f, 0.24f, baseY + 0.04f, -0.24f, 0.22f, 0.52f, 0.98f, hatLight);
        } else {
            // Неоновая ChinaHat (конус)
            float r1 = ((hat.primaryColor >> 16) & 0xFF) / 255.0f;
            float g1 = ((hat.primaryColor >> 8) & 0xFF) / 255.0f;
            float b1 = (hat.primaryColor & 0xFF) / 255.0f;
            float r2 = ((hat.secondaryColor >> 16) & 0xFF) / 255.0f;
            float g2 = ((hat.secondaryColor >> 8) & 0xFF) / 255.0f;
            float b2 = (hat.secondaryColor & 0xFF) / 255.0f;

            BufferBuilder triBuf = tess.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            int segs = 28;
            float radius = 0.44f;
            float height = 0.28f;
            float cBaseY = entityHeight + 0.04f;

            for (int i = 0; !(i >= segs); i++) {
                float a1 = (float) (i * Math.PI * 2.0 / segs) + spin;
                float a2 = (float) ((i + 1) * Math.PI * 2.0 / segs) + spin;
                float mix = 0.5f + 0.5f * (float) Math.sin(a1 * 2.0f);
                float r = Mth.lerp(mix, r1, r2) * hatLight;
                float g = Mth.lerp(mix, g1, g2) * hatLight;
                float b = Mth.lerp(mix, b1, b2) * hatLight;

                float x1 = (float) Math.cos(a1) * radius, z1 = (float) Math.sin(a1) * radius;
                float x2 = (float) Math.cos(a2) * radius, z2 = (float) Math.sin(a2) * radius;

                triBuf.addVertex(m, 0.0f, cBaseY + height, 0.0f).setColor(r, g, b, 0.85f);
                triBuf.addVertex(m, x1, cBaseY, z1).setColor(r, g, b, 0.65f);
                triBuf.addVertex(m, x2, cBaseY, z2).setColor(r, g, b, 0.65f);
            }
            MeshData tm = triBuf.build();
            if (tm != null) BufferUploader.drawWithShader(tm);
        }

        MeshData bm = boxBuf.build();
        if (bm != null) BufferUploader.drawWithShader(bm);

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void renderBlazeRods3D(PoseStack poseStack, float spin) {
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = poseStack.last().pose();

        for (int tier = 0; !(tier >= 3); tier++) {
            float rad = 0.55f + tier * 0.14f;
            float yOff = 0.95f - tier * 0.34f;
            float speed = (tier % 2 == 0 ? 1.4f : -1.1f);
            for (int r = 0; !(r >= 4); r++) {
                float ang = spin * speed + (float) (r * Math.PI * 0.5) + tier * 0.4f;
                float cx = (float) Math.cos(ang) * rad;
                float cz = (float) Math.sin(ang) * rad;
                drawSolidBox(buf, m, cx - 0.045f, yOff - 0.22f, cz - 0.045f, cx + 0.045f, yOff + 0.22f, cz + 0.045f, 1.0f, 0.78f, 0.12f, 1.0f);
            }
        }

        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.disableBlend();
    }

    private static void renderAnimatedLimbs3D(PoseStack poseStack, LivingEntity mob, long now, int seed) {
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        float flap = (float) Math.sin(now * 0.035 + seed) * 0.48f;
        float r = (mob instanceof Bee) ? 0.92f : (mob instanceof Allay) ? 0.35f : (mob instanceof Phantom) ? 0.38f : 0.96f;
        float g = (mob instanceof Bee) ? 0.96f : (mob instanceof Allay) ? 0.85f : (mob instanceof Phantom) ? 0.42f : 0.52f;
        float b = (mob instanceof Bee) ? 1.00f : (mob instanceof Allay) ? 1.00f : (mob instanceof Phantom) ? 0.65f : 0.78f;

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = poseStack.last().pose();

        float yBase = (mob instanceof Bee) ? 0.42f : (mob instanceof Allay) ? 0.48f : (mob instanceof Phantom) ? 0.28f : 0.24f;
        float span = (mob instanceof Phantom) ? 0.68f : 0.44f;

        for (int s = -1; !(s > 1); s += 2) {
            float tipY = yBase + flap * 0.32f;
            buf.addVertex(m, s * 0.12f, yBase, -0.14f).setColor(r, g, b, 0.75f);
            buf.addVertex(m, s * span, tipY, -0.16f).setColor(r, g, b, 0.45f);
            buf.addVertex(m, s * span, tipY,  0.16f).setColor(r, g, b, 0.45f);
            buf.addVertex(m, s * 0.12f, yBase,  0.14f).setColor(r, g, b, 0.75f);
        }

        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static final Map<String, List<float[]>> WING_VOXEL_CACHE = new HashMap<>();

    private static List<float[]> getWingVoxels(Minecraft mc, String fileName) {
        if (WING_VOXEL_CACHE.containsKey(fileName)) return WING_VOXEL_CACHE.get(fileName);

        List<float[]> voxels = new ArrayList<>();
        ResourceLocation tex = ResourceLocation.fromNamespaceAndPath("cubekestrel", "textures/wings/" + fileName);
        try {
            Optional<Resource> res = mc.getResourceManager().getResource(tex);
            if (res.isPresent()) {
                try (InputStream is = res.get().open(); NativeImage img = NativeImage.read(is)) {
                    int w = img.getWidth();
                    int h = img.getHeight();
                    for (int y = 0; !(y >= h); y++) {
                        for (int x = 0; !(x >= w); x++) {
                            int abgr = img.getPixelRGBA(x, y);
                            int a = (abgr >>> 24) & 0xFF;
                            if (a < 40) continue;


                            float r = (abgr & 0xFF) / 255.0f;
                            float g = ((abgr >>> 8) & 0xFF) / 255.0f;
                            float b = ((abgr >>> 16) & 0xFF) / 255.0f;

                            boolean leftEmpty  = (x == 0)     || (((img.getPixelRGBA(x - 1, y) >>> 24) & 0xFF) < 40);
                            boolean rightEmpty = (x == w - 1) || (((img.getPixelRGBA(x + 1, y) >>> 24) & 0xFF) < 40);
                            boolean topEmpty   = (y == 0)     || (((img.getPixelRGBA(x, y - 1) >>> 24) & 0xFF) < 40);
                            boolean botEmpty   = (y == h - 1) || (((img.getPixelRGBA(x, y + 1) >>> 24) & 0xFF) < 40);

                            float u0 = x / (float) w;
                            float u1 = (x + 1) / (float) w;
                            float v0 = y / (float) h;
                            float v1 = (y + 1) / (float) h;

                            voxels.add(new float[]{
                                    u0, u1, v0, v1, r, g, b,
                                    leftEmpty ? 1.0f : 0.0f,
                                    rightEmpty ? 1.0f : 0.0f,
                                    topEmpty ? 1.0f : 0.0f,
                                    botEmpty ? 1.0f : 0.0f
                            });
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        WING_VOXEL_CACHE.put(fileName, voxels);
        return voxels;
    }


    // Рендер 3D-крыльев напрямую в локальной матрице спины игрока (100% точная привязка при полёте на элитрах, виражах и приседе!)
    // Рендер 3D-шляпы прямо на кости головы humanoid.head (1-в-1 как шлем в любой позе!)
    public static void renderHatOnHeadBone(PoseStack poseStack) {
        if (equippedHat == null) return;
        Minecraft mc = Minecraft.getInstance();

        if (equippedHat.id.equals("hat_straw") || equippedHat.id.equals("hat_straw_tall")) {
            if (cachedVillagerModel == null) {
                cachedVillagerModel = new VillagerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.VILLAGER));
            }
            cachedVillagerModel.hatVisible(true);
            var headPart = cachedVillagerModel.getHead();
            headPart.xRot = 0.0f;
            headPart.yRot = 0.0f;
            headPart.zRot = 0.0f;
            headPart.skipDraw = true;

            int light = (mc.player != null && !isFullbrightActive(mc))
                    ? mc.getEntityRenderDispatcher().getPackedLightCoords(mc.player, 1.0f)
                    : 0xF000F0;
            MultiBufferSource.BufferSource bufSrc = mc.renderBuffers().bufferSource();
            VertexConsumer vc = bufSrc.getBuffer(RenderType.entityCutoutNoCull(FARMER_HAT_TEX));

            if (equippedHat.id.equals("hat_straw")) {
                // Обычная соломенная шляпа фермера, плотно сидящая на голове
                poseStack.pushPose();
                poseStack.scale(1.07f, 1.07f, 1.07f);
                poseStack.translate(0.0, 0.075, 0.0);
                headPart.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY);
                poseStack.popPose();
            } else {
                // "Модная соломенная шляпа":
                // 1) Нижняя базовая шляпа с широкими полями сидит на голове
                poseStack.pushPose();
                poseStack.translate(0.0, 0.08, 0.0);
                poseStack.translate(0.0, -0.44, 0.0);
                poseStack.scale(1.07f, 1.35f, 1.07f);
                poseStack.translate(0.0, 0.44, 0.0);
                headPart.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY);
                poseStack.popPose();

                // 2) Плотный вертикальный столб без просветов под любым углом + широкий опущенный кончик назад
                var hatPart = headPart.getChild("hat");
                var rimPart = hatPart.getChild("hat_rim");
                rimPart.visible = false;

                // Прямой ярус 1 (плотнее посажен в нижнюю шляпу, чтобы не было просвета)
                poseStack.pushPose();
                poseStack.translate(0.0, -0.18, 0.0);
                poseStack.scale(1.034f, 1.18f, 1.034f);
                headPart.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY);
                poseStack.popPose();

                // Прямой ярус 2 (глубокий перехлёст, микро-шаг 0.002f против Z-fighting)
                poseStack.pushPose();
                poseStack.translate(0.0, -0.38, 0.0);
                poseStack.scale(1.032f, 1.18f, 1.032f);
                headPart.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY);
                poseStack.popPose();

                // Прямой ярус 3 (глубокий перехлёст без щелей)
                poseStack.pushPose();
                poseStack.translate(0.0, -0.58, 0.0);
                poseStack.scale(1.030f, 1.18f, 1.030f);
                headPart.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY);
                poseStack.popPose();

                // Верхний кончик: ширина по бокам оставлена (0.68f), толщина в 2 раза уже (0.34f) и сильнее выдвинут назад (Z = 0.35)!
                poseStack.pushPose();
                poseStack.translate(0.0, -0.68, 0.35);
                poseStack.translate(0.0, -0.50, 0.0);
                poseStack.mulPose(new Quaternionf().rotationX(-1.50f));
                poseStack.translate(0.0, 0.50, 0.0);
                poseStack.scale(0.68f, 1.15f, 0.34f);
                headPart.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY);
                poseStack.popPose();

                rimPart.visible = true;
            }

            bufSrc.endBatch();
            headPart.skipDraw = false;
            return;
        }

        long now = System.currentTimeMillis();
        poseStack.mulPose(new Quaternionf().rotationX((float) Math.PI));
        float hatSpin = (now % 12000L) / 12000.0f * (float) (Math.PI * 2.0);
        renderSingleHat3D(poseStack, equippedHat, 0.50f, hatSpin);
    }

    // Рендер 3D-крыльев прямо на кости туловища humanoid.body (1-в-1 как нагрудник в любой позе!)
    public static void renderWingsOnBodyBone(PoseStack poseStack, net.minecraft.client.player.AbstractClientPlayer player, float partialTicks) {
        if (equippedWings == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (player != mc.player) return;

        boolean inAir = !player.onGround();
        boolean elytraFlying = player.isFallFlying();
        Vec3 vel = player.getDeltaMovement();
        float horizSpeed = (float) Math.sqrt(vel.x * vel.x + vel.z * vel.z) * 20.0f;
        float vertVel = (float) vel.y * 20.0f;
        if (inAir && !elytraFlying && player.fallDistance > 0.2f && vertVel >= -0.5f) {
            vertVel = -Math.min(12.0f, player.fallDistance * 2.5f);
        }

        // В кости body (0, 0, 0) — верх шеи/плеч: сдвигаем на +0.18 вниз по спине и на +0.14 назад
        poseStack.translate(0.0, 0.18, 0.14);
        poseStack.mulPose(new Quaternionf().rotationX((float) Math.PI));

        renderSingleWings3D(poseStack, equippedWings, -999.0f, player.isCrouching(), inAir, elytraFlying, 0.0f, horizSpeed, vertVel, System.currentTimeMillis());
    }

    public static void renderSingleWings3D(PoseStack poseStack, CosmeticItem wing, float bodyYawDeg, boolean crouching, boolean inAir, boolean elytraFlying, float headPitchDeg, float horizSpeed, float vertVel, long now) {
        Minecraft mc = Minecraft.getInstance();
        String fileName = wing.id.replace("wing_", "") + ".png";
        List<float[]> voxels = getWingVoxels(mc, fileName);
        if (voxels.isEmpty()) return;

        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        currentWingLight = (mc.level == null) ? 1.0f : getWorldLightFactor(mc);

        long dtMs = (lastWingFrameMs == 0L) ? 16L : Math.min(50L, Math.max(1L, now - lastWingFrameMs));
        lastWingFrameMs = now;
        float dtSec = dtMs / 1000.0f;

        smoothHorizSpeed = Mth.lerp(0.12f, smoothHorizSpeed, Mth.clamp(horizSpeed, 0.0f, 14.0f));
        smoothVertVel = Mth.lerp(0.18f, smoothVertVel, Mth.clamp(vertVel, -12.0f, 12.0f));

        float speedRatio = Mth.clamp(smoothHorizSpeed / 6.5f, 0.0f, 1.5f);
        float jumpUp = inAir ? Mth.clamp(smoothVertVel / 7.5f, 0.0f, 1.0f) : 0.0f;
        float fallDown = inAir ? Mth.clamp(-smoothVertVel / 9.0f, 0.0f, 1.2f) : 0.0f;

        float flapHz = elytraFlying ? (1.85f + speedRatio * 0.45f)
                : ((inAir ? 1.45f : 0.68f) + speedRatio * 0.70f + jumpUp * 1.25f + fallDown * 1.65f);
        wingAnimPhase += dtSec * flapHz * (float) (Math.PI * 2.0);

        float amp = elytraFlying ? 0.56f
                : ((inAir ? 0.26f : 0.14f) + speedRatio * 0.08f + jumpUp * 0.20f + fallDown * 0.14f);
        float baseBackAngle = elytraFlying ? 0.32f
                : ((inAir ? 0.28f : 0.42f) + speedRatio * 0.12f - jumpUp * 0.18f - fallDown * 0.16f);
        float flap = Mth.clamp(baseBackAngle + (float) Math.sin(wingAnimPhase) * amp, -0.14f, 0.98f);

        poseStack.pushPose();
        if (bodyYawDeg != -999.0f) {
            double yawRad = Math.toRadians(bodyYawDeg);
            if (elytraFlying && mc.player != null) {
                float yawDelta = Mth.wrapDegrees(bodyYawDeg - prevElytraYaw);
                prevElytraYaw = bodyYawDeg;
                float targetRoll = Mth.clamp(yawDelta * 3.2f, -45.0f, 45.0f);
                smoothRollDeg = Mth.lerp(0.22f, smoothRollDeg, targetRoll);

                Vec3 look = mc.player.getViewVector(1.0f).normalize();
                Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
                Vec3 right = look.cross(worldUp);
                if (right.lengthSqr() < 1.0E-4) right = new Vec3(1.0, 0.0, 0.0);
                else right = right.normalize();
                Vec3 backDir = right.cross(look).normalize();

                // Опускаем крылья ещё ниже вдоль спины (look * 0.42)
                poseStack.translate(
                        look.x * 0.42 + backDir.x * 0.14,
                        0.14 + look.y * 0.42 + backDir.y * 0.14,
                        look.z * 0.42 + backDir.z * 0.14
                );
                poseStack.mulPose(new Quaternionf().rotationY((float) Math.toRadians(-bodyYawDeg)));
                poseStack.mulPose(new Quaternionf().rotationX((float) Math.toRadians(90.0f + headPitchDeg)));
                // Вращаем крылья по оси Z (боковой крен корпуса) вместе с персонажем при виражах!
                poseStack.mulPose(new Quaternionf().rotationZ((float) Math.toRadians(smoothRollDeg)));
            } else {
                prevElytraYaw = bodyYawDeg;
                smoothRollDeg = 0.0f;
                double backX = Math.sin(yawRad) * 0.14;
                double backZ = -Math.cos(yawRad) * 0.14;
                double backY = crouching ? 1.02 : 1.28;

                poseStack.translate(backX, backY, backZ);
                poseStack.mulPose(new Quaternionf().rotationY((float) Math.toRadians(-bodyYawDeg)));
                if (crouching) {
                    poseStack.mulPose(new Quaternionf().rotationX(0.35f));
                }
                float pitchTilt = (inAir ? 0.32f : 0.16f) + speedRatio * 0.22f - jumpUp * 0.16f + fallDown * 0.24f;
                poseStack.mulPose(new Quaternionf().rotationX(pitchTilt));
            }
        }

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        Matrix4f centerMat = poseStack.last().pose();
        drawSolidBox(buf, centerMat, -0.20f, -0.22f, -0.055f, 0.20f, 0.10f, 0.005f, 0.12f, 0.08f, 0.18f, currentWingLight);
        drawSolidBox(buf, centerMat, -0.06f, -0.14f, -0.066f, 0.06f, 0.01f, -0.050f, 0.78f, 0.30f, 0.95f, currentWingLight);

        int[] sides = new int[]{-1, 1};
        for (int sIdx = 0; !(sIdx >= 2); sIdx++) {
            int side = sides[sIdx];

            poseStack.pushPose();
            poseStack.translate(side * 0.08f, 0.06f, -0.02f);
            if (elytraFlying) {
                float flyPhase = wingAnimPhase * 1.35f;
                float stroke = (float) Math.sin(flyPhase);
                float flyBeat = 0.24f - stroke * 1.08f;
                poseStack.mulPose(new Quaternionf()
                        .rotationY(side * flyBeat)
                        .rotationZ(side * 0.14f)
                        .rotationX(0.28f));
            } else {
                float windLiftZ = 0.08f + fallDown * 0.26f - jumpUp * 0.08f;
                poseStack.mulPose(new Quaternionf().rotationY(-side * flap).rotationZ(side * windLiftZ).rotationX(0.18f));
            }
            Matrix4f m = poseStack.last().pose();

            float tipBend = elytraFlying ? ((float) -Math.sin(wingAnimPhase * 1.35f - 0.85f) * 0.62f) : (fallDown * 0.22f + (float) Math.sin(wingAnimPhase - 0.55f) * (0.11f + speedRatio * 0.06f + jumpUp * 0.09f + fallDown * 0.08f));
            float spanX = 1.56f;
            float topBaseY = 0.24f;
            float heightY = 1.06f;

            for (int i = 0; !(i >= voxels.size()); i++) {
                float[] v = voxels.get(i);
                float u0 = v[0], u1 = v[1], v0 = v[2], v1 = v[3];
                float r = v[4], g = v[5], b = v[6];
                boolean leftE = v[7] > 0.5f;
                boolean rightE = v[8] > 0.5f;
                boolean topE = v[9] > 0.5f;
                boolean botE = v[10] > 0.5f;

                float uMid = (u0 + u1) * 0.5f;
                float archOffset = (float) Math.sin(uMid * Math.PI * 0.85) * 0.14f + (uMid * uMid) * tipBend;
                float zCurve = -0.06f * uMid - (uMid * uMid) * 0.12f;
                float halfThick = 0.026f * (1.0f - uMid * 0.42f);

                float xA = side * (u0 * spanX);
                float xB = side * (u1 * spanX);
                float minX = Math.min(xA, xB);
                float maxX = Math.max(xA, xB);

                float maxY = topBaseY - v0 * heightY + archOffset;
                float minY = topBaseY - v1 * heightY + archOffset;
                float minZ = zCurve - halfThick;
                float maxZ = zCurve + halfThick;

                addColoredQuad(buf, m, minX, minY, minZ, minX, maxY, minZ, maxX, maxY, minZ, maxX, minY, minZ, r, g, b, 1.00f * currentWingLight);
                addColoredQuad(buf, m, minX, minY, maxZ, maxX, minY, maxZ, maxX, maxY, maxZ, minX, maxY, maxZ, r, g, b, 0.84f * currentWingLight);

                if (topE) {
                    addColoredQuad(buf, m, minX, maxY, minZ, minX, maxY, maxZ, maxX, maxY, maxZ, maxX, maxY, minZ, r, g, b, 0.96f * currentWingLight);
                }
                if (botE) {
                    addColoredQuad(buf, m, minX, minY, minZ, maxX, minY, minZ, maxX, minY, maxZ, minX, minY, maxZ, r, g, b, 0.68f * currentWingLight);
                }
                boolean minXEmpty = (side > 0) ? leftE : rightE;
                boolean maxXEmpty = (side > 0) ? rightE : leftE;
                if (minXEmpty) {
                    addColoredQuad(buf, m, minX, minY, minZ, minX, minY, maxZ, minX, maxY, maxZ, minX, maxY, minZ, r, g, b, 0.80f * currentWingLight);
                }
                if (maxXEmpty) {
                    addColoredQuad(buf, m, maxX, minY, minZ, maxX, maxY, minZ, maxX, maxY, maxZ, maxX, minY, maxZ, r, g, b, 0.80f * currentWingLight);
                }
            }

            poseStack.popPose();
        }

        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);

        // Поверх воксельной сердцевины накладываем .png полотно, разбитое на 16 сегментов по ТОЙ ЖЕ дуге изгиба, что и воксели!
        ResourceLocation tex = ResourceLocation.fromNamespaceAndPath("cubekestrel", "textures/wings/" + fileName);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, tex);

        BufferBuilder texBuf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int segs = 16;
        float spanX = 1.56f;
        float topBaseY = 0.24f;
        float heightY = 1.06f;

        for (int sIdx = 0; !(sIdx >= 2); sIdx++) {
            int side = sides[sIdx];

            poseStack.pushPose();
            poseStack.translate(side * 0.08f, 0.06f, -0.02f);
            if (elytraFlying) {
                float flyPhase = wingAnimPhase * 1.35f;
                float stroke = (float) Math.sin(flyPhase);
                float flyBeat = 0.24f - stroke * 1.08f;
                poseStack.mulPose(new Quaternionf()
                        .rotationY(side * flyBeat)
                        .rotationZ(side * 0.14f)
                        .rotationX(0.28f));
            } else {
                float windLiftZ = 0.08f + fallDown * 0.26f - jumpUp * 0.08f;
                poseStack.mulPose(new Quaternionf().rotationY(-side * flap).rotationZ(side * windLiftZ).rotationX(0.18f));
            }
            Matrix4f m = poseStack.last().pose();

            float tipBend = elytraFlying ? ((float) -Math.sin(wingAnimPhase * 1.35f - 0.85f) * 0.62f) : (fallDown * 0.22f + (float) Math.sin(wingAnimPhase - 0.55f) * (0.11f + speedRatio * 0.06f + jumpUp * 0.09f + fallDown * 0.08f));

            for (int s = 0; !(s >= segs); s++) {
                float u0 = s / (float) segs;
                float u1 = (s + 1) / (float) segs;

                // Вычисляем точные координаты левого и правого края полоски по 1-в-1 формуле вокселей!
                float arch0 = (float) Math.sin(u0 * Math.PI * 0.85) * 0.14f + (u0 * u0) * tipBend;
                float arch1 = (float) Math.sin(u1 * Math.PI * 0.85) * 0.14f + (u1 * u1) * tipBend;

                float z0 = -0.06f * u0 - (u0 * u0) * 0.12f;
                float z1 = -0.06f * u1 - (u1 * u1) * 0.12f;

                float off0 = 0.026f * (1.0f - u0 * 0.42f) + 0.002f;
                float off1 = 0.026f * (1.0f - u1 * 0.42f) + 0.002f;

                float x0 = side * (u0 * spanX);
                float x1 = side * (u1 * spanX);

                float yTop0 = topBaseY + arch0;
                float yBot0 = topBaseY - heightY + arch0;
                float yTop1 = topBaseY + arch1;
                float yBot1 = topBaseY - heightY + arch1;

                // Заднее полотно (-Z)
                addTexWingQuad(texBuf, m, x0, yBot0, z0 - off0, x1, yBot1, z1 - off1, x1, yTop1, z1 - off1, x0, yTop0, z0 - off0, u0, u1, 1.00f);
                // Переднее полотно (+Z)
                addTexWingQuad(texBuf, m, x0, yBot0, z0 + off0, x1, yBot1, z1 + off1, x1, yTop1, z1 + off1, x0, yTop0, z0 + off0, u0, u1, 0.85f);
            }

            poseStack.popPose();
        }

        MeshData texMesh = texBuf.build();
        if (texMesh != null) BufferUploader.drawWithShader(texMesh);

        poseStack.popPose();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void addTexWingQuad(BufferBuilder buf, Matrix4f m,
                                       float x1, float y1, float z1,
                                       float x2, float y2, float z2,
                                       float x3, float y3, float z3,
                                       float x4, float y4, float z4,
                                       float u0, float u1, float shade) {
        float c = shade * currentWingLight;
        buf.addVertex(m, x1, y1, z1).setUv(u0, 0.99f).setColor(c, c, c, 1.0f);
        buf.addVertex(m, x2, y2, z2).setUv(u1, 0.99f).setColor(c, c, c, 1.0f);
        buf.addVertex(m, x3, y3, z3).setUv(u1, 0.01f).setColor(c, c, c, 1.0f);
        buf.addVertex(m, x4, y4, z4).setUv(u0, 0.01f).setColor(c, c, c, 1.0f);
    }

    private static void drawSolidBox(BufferBuilder buf, Matrix4f m,
                                     float x1, float y1, float z1,
                                     float x2, float y2, float z2,
                                     float r, float g, float b, float light) {
        addColoredQuad(buf, m, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1, r, g, b, 1.00f * light);
        addColoredQuad(buf, m, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, r, g, b, 0.84f * light);
        addColoredQuad(buf, m, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1, r, g, b, 0.96f * light);
        addColoredQuad(buf, m, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, r, g, b, 0.68f * light);
        addColoredQuad(buf, m, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1, r, g, b, 0.80f * light);
        addColoredQuad(buf, m, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2, r, g, b, 0.80f * light);
    }

    private static void addColoredQuad(BufferBuilder buf, Matrix4f m,
                                       float x1, float y1, float z1,
                                       float x2, float y2, float z2,
                                       float x3, float y3, float z3,
                                       float x4, float y4, float z4,
                                       float r, float g, float b, float shade) {
        buf.addVertex(m, x1, y1, z1).setColor(Math.min(1.0f, r * shade), Math.min(1.0f, g * shade), Math.min(1.0f, b * shade), 1.0f);
        buf.addVertex(m, x2, y2, z2).setColor(Math.min(1.0f, r * shade), Math.min(1.0f, g * shade), Math.min(1.0f, b * shade), 1.0f);
        buf.addVertex(m, x3, y3, z3).setColor(Math.min(1.0f, r * shade), Math.min(1.0f, g * shade), Math.min(1.0f, b * shade), 1.0f);
        buf.addVertex(m, x4, y4, z4).setColor(Math.min(1.0f, r * shade), Math.min(1.0f, g * shade), Math.min(1.0f, b * shade), 1.0f);
    }
}
