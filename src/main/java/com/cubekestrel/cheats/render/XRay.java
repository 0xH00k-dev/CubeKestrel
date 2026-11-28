package com.cubekestrel.cheats.render;

import com.cubekestrel.BooleanSetting;
import com.cubekestrel.CheatModule;
import com.cubekestrel.NumberSetting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class XRay extends CheatModule {

    public static class OreEntry {
        public final String id, nameRu, nameEn;
        public final ItemStack icon;
        public final int defaultColor;
        public boolean enabled;
        public int color;

        public OreEntry(String id, String nameRu, String nameEn, ItemStack icon, int defaultColor, boolean enabled) {
            this.id = id;
            this.nameRu = nameRu;
            this.nameEn = nameEn;
            this.icon = icon;
            this.defaultColor = defaultColor;
            this.enabled = enabled;
            this.color = defaultColor;
        }
    }

    public static class FoundOre {
        public final BlockPos pos;
        public final int rgb;

        public FoundOre(BlockPos pos, int rgb) {
            this.pos = pos;
            this.rgb = rgb;
        }
    }

    public static final List<OreEntry> ORES = new ArrayList<>();
    private static final Map<String, OreEntry> ORE_BY_ID = new LinkedHashMap<>();

    static {
        addOre(new OreEntry("diamond",  "Алмазы",            "Diamond",          new ItemStack(Items.DIAMOND),        0x00E5FF, true));
        addOre(new OreEntry("debris",   "Древние обломки",   "Ancient Debris",   new ItemStack(Items.ANCIENT_DEBRIS), 0xD97706, true));
        addOre(new OreEntry("emerald",  "Изумруды",          "Emerald",          new ItemStack(Items.EMERALD),        0x22C55E, true));
        addOre(new OreEntry("gold",     "Золото",            "Gold",             new ItemStack(Items.GOLD_INGOT),     0xFACC15, true));
        addOre(new OreEntry("iron",     "Железо",            "Iron",             new ItemStack(Items.IRON_INGOT),     0xE5D3B3, false));
        addOre(new OreEntry("redstone", "Редстоун",          "Redstone",         new ItemStack(Items.REDSTONE),       0xEF4444, false));
        addOre(new OreEntry("lapis",    "Лазурит",           "Lapis Lazuli",     new ItemStack(Items.LAPIS_LAZULI),   0x3B82F6, false));
        addOre(new OreEntry("coal",     "Уголь",             "Coal",             new ItemStack(Items.COAL),           0x52525B, false));
        addOre(new OreEntry("chests",   "Спавнеры / Сундуки","Spawners / Chests",new ItemStack(Items.CHEST),          0xC084FC, true));
    }

    private static void addOre(OreEntry e) {
        ORES.add(e);
        ORE_BY_ID.put(e.id, e);
    }

    private final NumberSetting range = addSetting(new NumberSetting("Радиус сканера", 10.0, 70.0, 36.0, 2.0));
    private final NumberSetting fillAlpha = addSetting(new NumberSetting("Прозрачность заливки", 0.05, 0.65, 0.2, 0.05));

    private volatile List<FoundOre> foundOres = Collections.emptyList();
    private final AtomicBoolean scanning = new AtomicBoolean(false);
    private long lastScanMs = 0L;

    public XRay() {
        super("XRay", "Подсветка руд и сундуков сквозь стены", "Highlight ores & chests through walls");
    }

    @Override
    public void onDisable() {
        foundOres = Collections.emptyList();
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.level == null) {
            foundOres = Collections.emptyList();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastScanMs < 450L) return;
        if (!scanning.compareAndSet(false, true)) return;
        lastScanMs = now;

        final Level level = mc.level;
        final BlockPos center = mc.player.blockPosition();
        final int r = (int) range.getValue();

        Thread t = new Thread(() -> {
            try {
                List<FoundOre> results = new ArrayList<>();
                int minY = Math.max(level.getMinBuildHeight(), center.getY() - r);
                int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + r);
                int rSq = r * r;
                BlockPos.MutableBlockPos mPos = new BlockPos.MutableBlockPos();

                for (int x = center.getX() - r; x <= center.getX() + r; x++) {
                    int dx = x - center.getX();
                    for (int z = center.getZ() - r; z <= center.getZ() + r; z++) {
                        int dz = z - center.getZ();
                        int xzSq = dx * dx + dz * dz;
                        if (xzSq > rSq) continue;
                        for (int y = minY; y <= maxY; y++) {
                            int dy = y - center.getY();
                            if (xzSq + dy * dy > rSq) continue;
                            mPos.set(x, y, z);
                            BlockState state = level.getBlockState(mPos);
                            if (state.isAir()) continue;
                            int col = matchBlockColor(state.getBlock());
                            if (col == 0) continue;
                            results.add(new FoundOre(mPos.immutable(), col));
                            if (results.size() >= 1800) break;
                        }
                        if (results.size() >= 1800) break;
                    }
                    if (results.size() >= 1800) break;
                }
                foundOres = results;
            } catch (Exception ignored) {
            } finally {
                scanning.set(false);
            }
        }, "CubeKestrel-XRay-Scanner");
        t.setDaemon(true);
        t.start();
    }

    private static boolean isExposed(Level level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            BlockState adj = level.getBlockState(pos.relative(dir));
            if (adj.isAir() || !adj.isSolidRender(level, pos.relative(dir))) return true;
        }
        return false;
    }

    private static int matchBlockColor(Block b) {
        OreEntry dia = ORE_BY_ID.get("diamond"), deb = ORE_BY_ID.get("debris"), eme = ORE_BY_ID.get("emerald");
        OreEntry gol = ORE_BY_ID.get("gold"), iro = ORE_BY_ID.get("iron"), red = ORE_BY_ID.get("redstone");
        OreEntry lap = ORE_BY_ID.get("lapis"), coa = ORE_BY_ID.get("coal"), che = ORE_BY_ID.get("chests");
        if (dia.enabled && (b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE)) return 0xFF000000 | dia.color;
        if (deb.enabled && b == Blocks.ANCIENT_DEBRIS) return 0xFF000000 | deb.color;
        if (eme.enabled && (b == Blocks.EMERALD_ORE || b == Blocks.DEEPSLATE_EMERALD_ORE)) return 0xFF000000 | eme.color;
        if (gol.enabled && (b == Blocks.GOLD_ORE || b == Blocks.DEEPSLATE_GOLD_ORE || b == Blocks.NETHER_GOLD_ORE)) return 0xFF000000 | gol.color;
        if (iro.enabled && (b == Blocks.IRON_ORE || b == Blocks.DEEPSLATE_IRON_ORE)) return 0xFF000000 | iro.color;
        if (red.enabled && (b == Blocks.REDSTONE_ORE || b == Blocks.DEEPSLATE_REDSTONE_ORE)) return 0xFF000000 | red.color;
        if (lap.enabled && (b == Blocks.LAPIS_ORE || b == Blocks.DEEPSLATE_LAPIS_ORE)) return 0xFF000000 | lap.color;
        if (coa.enabled && (b == Blocks.COAL_ORE || b == Blocks.DEEPSLATE_COAL_ORE)) return 0xFF000000 | coa.color;
        if (che.enabled && (b == Blocks.SPAWNER || b == Blocks.CHEST || b == Blocks.TRAPPED_CHEST || b == Blocks.BARREL || b == Blocks.ENDER_CHEST)) return 0xFF000000 | che.color;
        return 0;
    }

    public void renderXRay(PoseStack matrices, Vec3 camPos) {
        if (!isEnabled()) return;
        List<FoundOre> list = foundOres;
        if (list.isEmpty()) return;

        float fAlpha = (float) fillAlpha.getValue();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        matrices.pushPose();
        matrices.translate(-camPos.x, -camPos.y, -camPos.z);
        Matrix4f m = matrices.last().pose();
        Tesselator tess = Tesselator.getInstance();

        BufferBuilder fillBuf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (FoundOre ore : list) {
            float r = ((ore.rgb >> 16) & 0xFF) / 255.0f, g = ((ore.rgb >> 8) & 0xFF) / 255.0f, b = (ore.rgb & 0xFF) / 255.0f;
            addFilledBox(fillBuf, m, ore.pos, r, g, b, fAlpha);
        }
        MeshData fillMesh = fillBuf.build();
        if (fillMesh != null) { BufferUploader.reset(); BufferUploader.drawWithShader(fillMesh); BufferUploader.reset(); }

        RenderSystem.lineWidth(1.6f);
        BufferBuilder lineBuf = tess.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        for (FoundOre ore : list) {
            float r = ((ore.rgb >> 16) & 0xFF) / 255.0f, g = ((ore.rgb >> 8) & 0xFF) / 255.0f, b = (ore.rgb & 0xFF) / 255.0f;
            addOutlineBox(lineBuf, m, ore.pos, r, g, b, 0.92f);
        }
        MeshData lineMesh = lineBuf.build();
        if (lineMesh != null) { BufferUploader.reset(); BufferUploader.drawWithShader(lineMesh); BufferUploader.reset(); }

        matrices.popPose();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void addFilledBox(BufferBuilder b, Matrix4f m, BlockPos p, float r, float g, float bl, float a) {
        float x1 = p.getX() + 0.005f, y1 = p.getY() + 0.005f, z1 = p.getZ() + 0.005f;
        float x2 = p.getX() + 0.995f, y2 = p.getY() + 0.995f, z2 = p.getZ() + 0.995f;
        b.addVertex(m, x1, y1, z1).setColor(r, g, bl, a); b.addVertex(m, x2, y1, z1).setColor(r, g, bl, a);
        b.addVertex(m, x2, y1, z2).setColor(r, g, bl, a); b.addVertex(m, x1, y1, z2).setColor(r, g, bl, a);
        b.addVertex(m, x1, y2, z2).setColor(r, g, bl, a); b.addVertex(m, x2, y2, z2).setColor(r, g, bl, a);
        b.addVertex(m, x2, y2, z1).setColor(r, g, bl, a); b.addVertex(m, x1, y2, z1).setColor(r, g, bl, a);
        b.addVertex(m, x1, y1, z1).setColor(r, g, bl, a); b.addVertex(m, x1, y2, z1).setColor(r, g, bl, a);
        b.addVertex(m, x2, y2, z1).setColor(r, g, bl, a); b.addVertex(m, x2, y1, z1).setColor(r, g, bl, a);
        b.addVertex(m, x2, y1, z2).setColor(r, g, bl, a); b.addVertex(m, x2, y2, z2).setColor(r, g, bl, a);
        b.addVertex(m, x1, y2, z2).setColor(r, g, bl, a); b.addVertex(m, x1, y1, z2).setColor(r, g, bl, a);
        b.addVertex(m, x1, y1, z2).setColor(r, g, bl, a); b.addVertex(m, x1, y2, z2).setColor(r, g, bl, a);
        b.addVertex(m, x1, y2, z1).setColor(r, g, bl, a); b.addVertex(m, x1, y1, z1).setColor(r, g, bl, a);
        b.addVertex(m, x2, y1, z1).setColor(r, g, bl, a); b.addVertex(m, x2, y2, z1).setColor(r, g, bl, a);
        b.addVertex(m, x2, y2, z2).setColor(r, g, bl, a); b.addVertex(m, x2, y1, z2).setColor(r, g, bl, a);
    }

    private static void addOutlineBox(BufferBuilder b, Matrix4f m, BlockPos p, float r, float g, float bl, float a) {
        float x1 = p.getX() + 0.004f, y1 = p.getY() + 0.004f, z1 = p.getZ() + 0.004f;
        float x2 = p.getX() + 0.996f, y2 = p.getY() + 0.996f, z2 = p.getZ() + 0.996f;
        ln(b, m, x1, y1, z1, x2, y1, z1, r, g, bl, a); ln(b, m, x2, y1, z1, x2, y1, z2, r, g, bl, a);
        ln(b, m, x2, y1, z2, x1, y1, z2, r, g, bl, a); ln(b, m, x1, y1, z2, x1, y1, z1, r, g, bl, a);
        ln(b, m, x1, y2, z1, x2, y2, z1, r, g, bl, a); ln(b, m, x2, y2, z1, x2, y2, z2, r, g, bl, a);
        ln(b, m, x2, y2, z2, x1, y2, z2, r, g, bl, a); ln(b, m, x1, y2, z2, x1, y2, z1, r, g, bl, a);
        ln(b, m, x1, y1, z1, x1, y2, z1, r, g, bl, a); ln(b, m, x2, y1, z1, x2, y2, z1, r, g, bl, a);
        ln(b, m, x2, y1, z2, x2, y2, z2, r, g, bl, a); ln(b, m, x1, y1, z2, x1, y2, z2, r, g, bl, a);
    }

    private static void ln(BufferBuilder b, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float bl, float a) {
        b.addVertex(m, x1, y1, z1).setColor(r, g, bl, a);
        b.addVertex(m, x2, y2, z2).setColor(r, g, bl, a);
    }
}
