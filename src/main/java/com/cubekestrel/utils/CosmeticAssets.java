package com.cubekestrel.utils;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CosmeticAssets {

    public enum Type { HAT, PET, SHOULDER, WING }

    public static class CosmeticItem {
        public final String id;
        public final String name;
        public final Type type;
        public final int primaryColor;
        public final int secondaryColor;
        public final EntityType<?> mobType;
        public final ItemStack iconStack;

        public CosmeticItem(String id, String name, Type type, int pCol, int sCol, EntityType<?> mobType, ItemStack icon) {
            this.id = id;
            this.name = name;
            this.type = type;
            this.primaryColor = pCol;
            this.secondaryColor = sCol;
            this.mobType = mobType;
            this.iconStack = icon;
        }
        private static final Map<String, String> EN_NAMES = new HashMap<>();
        static {
            EN_NAMES.put("hat_china", "ChinaHat (Neon)");
            EN_NAMES.put("hat_tophat", "Top Hat");
            EN_NAMES.put("hat_crown", "Golden Crown");
            EN_NAMES.put("hat_halo", "Halo");
            EN_NAMES.put("hat_youtuber_halo", "YouTuber Halo");
            EN_NAMES.put("hat_straw", "Straw Hat");
            EN_NAMES.put("hat_straw_tall", "Tall Straw Hat");
            EN_NAMES.put("hat_ufo", "UFO Saucer");
            EN_NAMES.put("hat_cap", "Blue Cap");
            EN_NAMES.put("pet_allay", "Allay");
            EN_NAMES.put("pet_bee", "Bee");
            EN_NAMES.put("pet_axolotl", "Axolotl");
            EN_NAMES.put("pet_parrot", "Parrot");
            EN_NAMES.put("pet_creeper", "Mini Creeper");
            EN_NAMES.put("pet_enderman", "Mini Enderman");
            EN_NAMES.put("pet_blaze", "Blaze");
            EN_NAMES.put("pet_phantom", "Phantom");
            EN_NAMES.put("pet_wolf", "Wolf");
            EN_NAMES.put("pet_wither_skel", "Wither Skeleton");
            EN_NAMES.put("pet_golem", "Mini Golem");
            EN_NAMES.put("pet_slime", "Slime");
            EN_NAMES.put("shoulder_bee", "Mini Bee (Shoulder)");
            EN_NAMES.put("shoulder_parrot", "Parrot (Shoulder)");
            EN_NAMES.put("shoulder_phantom", "Mini Phantom (Shoulder)");
            EN_NAMES.put("shoulder_slime", "Mini Slime (Shoulder)");
            EN_NAMES.put("wing_dragon", "Void Tentacles");
            EN_NAMES.put("wing_angel", "Angel Wings");
            EN_NAMES.put("wing_cyber", "Cyber Wings");
            EN_NAMES.put("wing_phoenix", "Phoenix Wings");
        }

        public String getDisplayName() {
            if (I18nHelper.isRussian()) return name;
            return EN_NAMES.getOrDefault(id, name);
        }
    }

    public static final List<CosmeticItem> HATS = new ArrayList<>();
    public static final List<CosmeticItem> PETS = new ArrayList<>();
    public static final List<CosmeticItem> SHOULDER_PETS = new ArrayList<>();
    public static final List<CosmeticItem> WINGS = new ArrayList<>();
    private static final Map<String, LivingEntity> ENTITY_CACHE = new HashMap<>();

    static {
        // 4 вида 3D-шляп с ванильными иконками предметов
        HATS.add(new CosmeticItem("hat_china",  "ChinaHat (Неон)",  Type.HAT, 0xA855F7, 0xEC4899, null, new ItemStack(Items.AMETHYST_SHARD)));
        HATS.add(new CosmeticItem("hat_tophat", "Цилиндр",          Type.HAT, 0x18181B, 0xEF4444, null, new ItemStack(Items.NETHERITE_HELMET)));
        HATS.add(new CosmeticItem("hat_crown",  "Золотая корона",   Type.HAT, 0xFACC15, 0xEC4899, null, new ItemStack(Items.GOLDEN_HELMET)));
        HATS.add(new CosmeticItem("hat_halo",   "Нимб",             Type.HAT, 0xFEF08A, 0xF59E0B, null, new ItemStack(Items.GLOWSTONE_DUST)));
        HATS.add(new CosmeticItem("hat_youtuber_halo", "Нимб Ютубера", Type.HAT, 0xEF4444, 0xFFFFFF, null, new ItemStack(Items.REDSTONE_BLOCK)));
        HATS.add(new CosmeticItem("hat_straw",      "Соломенная шляпа",        Type.HAT, 0xEAB308, 0xEF4444, null, new ItemStack(Items.WHEAT)));
        HATS.add(new CosmeticItem("hat_straw_tall", "Модная соломенная шляпа", Type.HAT, 0xFACC15, 0xD97706, null, new ItemStack(Items.HAY_BLOCK)));
        HATS.add(new CosmeticItem("hat_ufo",    "Тарелка НЛО",      Type.HAT, 0x94A3B8, 0x38BDF8, null, new ItemStack(Items.BEACON)));
        HATS.add(new CosmeticItem("hat_cap",    "Синяя кепка",      Type.HAT, 0x2563EB, 0x60A5FA, null, new ItemStack(Items.DIAMOND_HELMET)));

        // 12 настоящих 3D-мобов из Minecraft в роли мини-питомцев!
        PETS.add(new CosmeticItem("pet_allay", "Тихоня (Allay)", Type.PET, 0xFF00E5FF, 0xFFFFFFFF, EntityType.ALLAY, new ItemStack(Items.ALLAY_SPAWN_EGG)));
        PETS.add(new CosmeticItem("pet_bee", "Пчела", Type.PET, 0xFFFACC15, 0xFF18181B, EntityType.BEE, new ItemStack(Items.BEE_SPAWN_EGG)));
        PETS.add(new CosmeticItem("pet_axolotl", "Аксолотль", Type.PET, 0xFFF472B6, 0xFFFCE7F3, EntityType.AXOLOTL, new ItemStack(Items.AXOLOTL_SPAWN_EGG)));
        PETS.add(new CosmeticItem("pet_parrot", "Попугай", Type.PET, 0xFFEF4444, 0xFF3B82F6, EntityType.PARROT, new ItemStack(Items.PARROT_SPAWN_EGG)));
        PETS.add(new CosmeticItem("pet_creeper", "Мини-Крипер", Type.PET, 0xFF22C55E, 0xFF14532D, EntityType.CREEPER, new ItemStack(Items.CREEPER_SPAWN_EGG)));
        PETS.add(new CosmeticItem("pet_enderman", "Мини-Эндермен", Type.PET, 0xFFA855F7, 0xFF18181B, EntityType.ENDERMAN, new ItemStack(Items.ENDERMAN_SPAWN_EGG)));
        PETS.add(new CosmeticItem("pet_blaze", "Ифрит (Blaze)", Type.PET, 0xFFF97316, 0xFFFDE047, EntityType.BLAZE, new ItemStack(Items.BLAZE_SPAWN_EGG)));
        PETS.add(new CosmeticItem("pet_phantom", "Фантом", Type.PET, 0xFF6366F1, 0xFF10B981, EntityType.PHANTOM, new ItemStack(Items.PHANTOM_SPAWN_EGG)));
        PETS.add(new CosmeticItem("pet_wolf", "Волк", Type.PET, 0xFFE5E7EB, 0xFFEF4444, EntityType.WOLF, new ItemStack(Items.WOLF_SPAWN_EGG)));
        PETS.add(new CosmeticItem("pet_wither_skel", "Визер-скелет", Type.PET, 0xFF27272A, 0xFF71717A, EntityType.WITHER_SKELETON, new ItemStack(Items.WITHER_SKELETON_SPAWN_EGG)));
        PETS.add(new CosmeticItem("pet_golem", "Мини-Голем", Type.PET, 0xFFD4D4D8, 0xFF22C55E, EntityType.IRON_GOLEM, new ItemStack(Items.IRON_GOLEM_SPAWN_EGG)));
        PETS.add(new CosmeticItem("pet_slime", "Слизень", Type.PET, 0xFF4ADE80, 0xFF16A34A, EntityType.SLIME, new ItemStack(Items.SLIME_SPAWN_EGG)));
        // 4 питомца специально для слота "На плече"
        SHOULDER_PETS.add(new CosmeticItem("shoulder_bee", "Мини-Пчела (на плечо)", Type.SHOULDER, 0xFFFACC15, 0xFF18181B, EntityType.BEE, new ItemStack(Items.BEE_SPAWN_EGG)));
        SHOULDER_PETS.add(new CosmeticItem("shoulder_parrot", "Попугай (на плечо)", Type.SHOULDER, 0xFFEF4444, 0xFF3B82F6, EntityType.PARROT, new ItemStack(Items.PARROT_SPAWN_EGG)));
        SHOULDER_PETS.add(new CosmeticItem("shoulder_phantom", "Мини-Фантом (на плечо)", Type.SHOULDER, 0xFF6366F1, 0xFF10B981, EntityType.PHANTOM, new ItemStack(Items.PHANTOM_SPAWN_EGG)));
        SHOULDER_PETS.add(new CosmeticItem("shoulder_slime", "Мини-Слизень (на плечо)", Type.SHOULDER, 0xFF4ADE80, 0xFF16A34A, EntityType.SLIME, new ItemStack(Items.SLIME_SPAWN_EGG)));
        // 4 вида анимированных 3D-крыльев за спиной
        WINGS.add(new CosmeticItem("wing_dragon", "Щупальца Бездны", Type.WING, 0xFF7E22CE, 0xFFD946EF, null, new ItemStack(Items.DRAGON_BREATH)));
        WINGS.add(new CosmeticItem("wing_angel", "Крылья Ангела", Type.WING, 0xFFFFFFFF, 0xFFFDE047, null, new ItemStack(Items.FEATHER)));
        WINGS.add(new CosmeticItem("wing_cyber", "Кибер-крылья", Type.WING, 0xFF00E5FF, 0xFF3B82F6, null, new ItemStack(Items.NETHER_STAR)));
        WINGS.add(new CosmeticItem("wing_phoenix", "Крылья Феникса", Type.WING, 0xFFEF4444, 0xFFFACC15, null, new ItemStack(Items.BLAZE_POWDER)));
    }

    public static LivingEntity getOrCreateMobEntity(CosmeticItem item) {
        if (item == null || item.mobType == null) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;

        LivingEntity cached = ENTITY_CACHE.get(item.id);
        if (cached != null && cached.level() == mc.level) {
            return cached;
        }
        Entity created = item.mobType.create(mc.level);
        if (created instanceof LivingEntity living) {
            if (living instanceof Mob mob) mob.setNoAi(true);
            ENTITY_CACHE.put(item.id, living);
            return living;
        }
        return null;
    }
}
