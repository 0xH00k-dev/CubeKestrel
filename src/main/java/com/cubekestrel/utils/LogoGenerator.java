package com.cubekestrel.utils;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;

public class LogoGenerator implements PreLaunchEntrypoint {
    private static ResourceLocation logoTextureId = null;
    public static final File ICON_FILE = FabricLoader.getInstance()
            .getConfigDir().resolve("cubekestrel/icon.png").toFile();

    @Override
    public void onPreLaunch() {
        ensureIconFileGenerated();
        injectIconPathIntoModContainer();
    }

    public static void ensureIconFileGenerated() {
        try {
            if (!ICON_FILE.exists()) {
                ICON_FILE.getParentFile().mkdirs();
                BufferedImage img = renderLogo512();
                ImageIO.write(img, "PNG", ICON_FILE);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @SuppressWarnings("unchecked")
    private static void injectIconPathIntoModContainer() {
        try {
            ModContainer container = FabricLoader.getInstance().getModContainer("cubekestrel").orElse(null);
            if (container == null) return;

            // Добавляем папку config/cubekestrel в rootPaths контейнера мода, чтобы fabric.mod.json ("icon": "icon.png") находил её на диске!
            Field rootPathsField = container.getClass().getDeclaredField("rootPaths");
            rootPathsField.setAccessible(true);
            List<Path> paths = (List<Path>) rootPathsField.get(container);
            Path configSubDir = ICON_FILE.getParentFile().toPath();
            if (!paths.contains(configSubDir)) {
                java.util.List<Path> mutablePaths = new java.util.ArrayList<>(paths);
                mutablePaths.add(configSubDir);
                rootPathsField.set(container, mutablePaths);
            }
        } catch (Throwable ignored) {
        }
    }

    public static ResourceLocation getOrGenerateLogo() {
        if (logoTextureId != null) return logoTextureId;

        ensureIconFileGenerated();
        Minecraft mc = Minecraft.getInstance();
        try {
            NativeImage image;
            if (ICON_FILE.exists()) {
                try (FileInputStream fis = new FileInputStream(ICON_FILE)) {
                    image = NativeImage.read(fis);
                }
            } else {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                ImageIO.write(renderLogo512(), "PNG", baos);
                image = NativeImage.read(new ByteArrayInputStream(baos.toByteArray()));
            }

            DynamicTexture dynTex = new DynamicTexture(image);
            logoTextureId = mc.getTextureManager().register("cubekestrel_logo", dynTex);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return logoTextureId;
    }

    private static BufferedImage renderLogo512() {
        BufferedImage img = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();

        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        Color bgCol = new Color(0x08, 0x0A, 0x0F);
        Color ring1Col = new Color(0x15, 0x1E, 0x30);
        Color ring2Col = new Color(0x1F, 0x2D, 0x47);
        Color cyanCol = new Color(0x00, 0xF0, 0xFF);
        Color redCol = new Color(0xEF, 0x44, 0x44);
        Color boxBgCol = new Color(0x11, 0x15, 0x20);

        g.setColor(bgCol);
        g.fill(new Ellipse2D.Double(20, 20, 472, 472));

        g.setColor(ring1Col);
        g.setStroke(new BasicStroke(6f));
        g.draw(new Ellipse2D.Double(24, 24, 464, 464));

        g.setColor(ring2Col);
        g.setStroke(new BasicStroke(2f));
        g.draw(new Ellipse2D.Double(44, 44, 424, 424));

        int dx = 65;
        int dy = 55;

        // 1. Задний план: правая стойка и правая нижняя дуга
        g.setColor(cyanCol);
        g.setStroke(new BasicStroke(18f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        g.drawLine(235 + dx, 85 + dy, 235 + dx, 245 + dy);

        g.setColor(bgCol);
        g.fill(new Ellipse2D.Double(221 + dx, 65 + dy, 28, 28));
        g.setColor(cyanCol);
        g.setStroke(new BasicStroke(6f));
        g.draw(new Ellipse2D.Double(221 + dx, 65 + dy, 28, 28));

        g.setStroke(new BasicStroke(18f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(142 + dx, 196 + dy, 98, 98, 270, 90, Arc2D.OPEN));

        // 2. Средний план: плашка 340x120 с надписью 0xH00k-dev по центру, повёрнутая на -6°
        int boxW = 340;
        int boxH = 120;
        double centerX = 256.0;
        double centerY = 150.0 + dy + boxH / 2.0;

        Graphics2D gBox = (Graphics2D) g.create();
        gBox.rotate(Math.toRadians(-6.0), centerX, centerY);

        int bx = (int) (centerX - boxW / 2.0);
        int by = (int) (centerY - boxH / 2.0);

        gBox.setColor(boxBgCol);
        gBox.fill(new RoundRectangle2D.Double(bx + 10, by + 10, boxW - 20, boxH - 20, 32, 32));
        gBox.setColor(redCol);
        gBox.setStroke(new BasicStroke(4f));
        gBox.draw(new RoundRectangle2D.Double(bx + 10, by + 10, boxW - 20, boxH - 20, 32, 32));

        Font mainFont;
        try {
            File fontFile = new File("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf");
            mainFont = fontFile.exists()
                    ? Font.createFont(Font.TRUETYPE_FONT, fontFile).deriveFont(Font.BOLD, 38f)
                    : new Font("SansSerif", Font.BOLD, 38);
        } catch (Exception ex) {
            mainFont = new Font("SansSerif", Font.BOLD, 38);
        }

        gBox.setFont(mainFont);
        FontMetrics fm = gBox.getFontMetrics();
        String label = "0xH00k-dev";
        int textX = bx + (boxW - fm.stringWidth(label)) / 2;
        int textY = by + (boxH - fm.getHeight()) / 2 + fm.getAscent();

        gBox.setColor(cyanCol);
        gBox.drawString(label, textX, textY);
        gBox.dispose();

        // 3. Передний план: левая дуга и левая стойка со стрелкой
        g.setColor(bgCol);
        g.setStroke(new BasicStroke(26f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(138 + dx, 192 + dy, 106, 106, 180, 90, Arc2D.OPEN));
        g.drawLine(147 + dx, 245 + dy, 147 + dx, 195 + dy);

        g.setColor(cyanCol);
        g.setStroke(new BasicStroke(18f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(142 + dx, 196 + dy, 98, 98, 180, 90, Arc2D.OPEN));
        g.drawLine(147 + dx, 245 + dy, 147 + dx, 195 + dy);

        Path2D arrow = new Path2D.Double();
        arrow.moveTo(123 + dx, 203 + dy);
        arrow.lineTo(147 + dx, 167 + dy);
        arrow.lineTo(171 + dx, 203 + dy);
        arrow.closePath();
        g.fill(arrow);

        g.dispose();
        return img;
    }
}
