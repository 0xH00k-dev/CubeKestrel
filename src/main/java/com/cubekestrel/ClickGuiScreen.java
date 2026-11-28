package com.cubekestrel;

import com.mojang.blaze3d.platform.InputConstants;
import com.cubekestrel.cheats.visual.Cosmetics;
import com.cubekestrel.utils.CosmeticsScreen;
import com.cubekestrel.cheats.render.XRay;
import com.cubekestrel.cheats.render.XRay;
import com.cubekestrel.utils.PromoManager;
import com.cubekestrel.utils.XRayScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL33;

import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import com.cubekestrel.cheats.misc.FriendAdder;
import com.cubekestrel.utils.FriendManager;
import java.util.ArrayList;
import java.util.Set;

public class ClickGuiScreen extends Screen {
    private int programId = -1;
    private int vaoId = -1;
    private int vboId = -1;

    private final long startTime = System.currentTimeMillis();
    private static int mode = 3;

    public static int getThemeMode() { return mode; }
    public static void setThemeMode(int m) { mode = m; }
    private static int activeTab = 6;

    private static final String[] TAB_CATEGORIES = {"Combat", "Render", "Movement", "Misc", "Visual"};

    private String promoInput = "";
    private boolean promoInputFocused = true;
    private String expandedRewardId = null;
    private boolean transferExpanded = false;
    private long copiedFeedbackMs = 0L;
    private String copiedFeedbackText = "";

    private CheatModule bindingModule = null;
    private final Set<CheatModule> expandedModules = new HashSet<>();

    private NumberSetting draggingSetting = null;
    private int dragSliderX = 0;
    private int dragSliderWidth = 0;
    private int scrollOffset = 0;

    public ClickGuiScreen() {
        super(Component.literal("CubeKestrel Menu"));
    }

    @Override
    protected void init() {
        if (programId == -1) {
            initShader();
        }
    }

    private void initShader() {
        String vshSource = loadResource("assets/cubekestrel/shaders/menu.vsh");
        String fshSource = loadResource("assets/cubekestrel/shaders/menu.fsh");

        int vsh = compileShader(GL33.GL_VERTEX_SHADER, vshSource);
        int fsh = compileShader(GL33.GL_FRAGMENT_SHADER, fshSource);

        programId = GL33.glCreateProgram();
        GL33.glAttachShader(programId, vsh);
        GL33.glAttachShader(programId, fsh);
        GL33.glLinkProgram(programId);

        GL33.glDeleteShader(vsh);
        GL33.glDeleteShader(fsh);

        float[] vertices = {
            -1.0f, -1.0f,
             1.0f, -1.0f,
            -1.0f,  1.0f,
             1.0f,  1.0f
        };

        vaoId = GL33.glGenVertexArrays();
        vboId = GL33.glGenBuffers();

        GL33.glBindVertexArray(vaoId);
        GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, vboId);

        FloatBuffer buffer = BufferUtils.createFloatBuffer(vertices.length);
        buffer.put(vertices).flip();
        GL33.glBufferData(GL33.GL_ARRAY_BUFFER, buffer, GL33.GL_STATIC_DRAW);

        int posAttrib = GL33.glGetAttribLocation(programId, "in_vert");
        GL33.glEnableVertexAttribArray(posAttrib);
        GL33.glVertexAttribPointer(posAttrib, 2, GL33.GL_FLOAT, false, 0, 0);

        GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, 0);
        GL33.glBindVertexArray(0);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (this.minecraft == null || programId == -1) return;

        if (draggingSetting != null && dragSliderWidth > 0) {
            double percent = (double) (mouseX - dragSliderX) / (double) dragSliderWidth;
            percent = Math.max(0.0, Math.min(1.0, percent));
            double newValue = draggingSetting.getMin() + percent * (draggingSetting.getMax() - draggingSetting.getMin());
            draggingSetting.setValue(newValue);
        }

        int fbWidth = this.minecraft.getWindow().getWidth();
        int fbHeight = this.minecraft.getWindow().getHeight();
        double scale = this.minecraft.getWindow().getGuiScale();

        float rawMouseX = (float) (mouseX * scale);
        float rawMouseY = (float) (fbHeight - (mouseY * scale));
        float elapsedTime = (System.currentTimeMillis() - startTime) / 1000.0f;

        graphics.flush();
        com.mojang.blaze3d.vertex.BufferUploader.reset();

        GL33.glUseProgram(programId);
        GL33.glUniform1f(GL33.glGetUniformLocation(programId, "Time"), elapsedTime);
        GL33.glUniform2f(GL33.glGetUniformLocation(programId, "Resolution"), (float) fbWidth, (float) fbHeight);
        GL33.glUniform2f(GL33.glGetUniformLocation(programId, "Mouse"), rawMouseX, rawMouseY);
        GL33.glUniform1i(GL33.glGetUniformLocation(programId, "Mode"), mode);
        GL33.glUniform1i(GL33.glGetUniformLocation(programId, "ActiveTab"), activeTab);

        GL33.glEnable(GL33.GL_BLEND);
        GL33.glBlendFunc(GL33.GL_SRC_ALPHA, GL33.GL_ONE_MINUS_SRC_ALPHA);

        GL33.glBindVertexArray(vaoId);
        GL33.glDrawArrays(GL33.GL_TRIANGLE_STRIP, 0, 4);
        GL33.glBindVertexArray(0);
        GL33.glUseProgram(0);

        // Сбрасываем кэш VAO/шейдера Blaze3D после прямого вызова OpenGL, чтобы шапка CUBEKESTREL и подсказки не пропадали!
        com.mojang.blaze3d.vertex.BufferUploader.reset();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        // Шапка главного окна
        int winX1 = (int) ((fbWidth * 0.05) / scale);
        int winY1 = (int) ((fbHeight * 0.05) / scale);
        int winX2 = (int) ((fbWidth * 0.95) / scale);
        int headerH = (int) (44.0 / scale);

        net.minecraft.resources.ResourceLocation logoTex = com.cubekestrel.utils.LogoGenerator.getOrGenerateLogo();
        int titleOffsetX = 12;
        if (logoTex != null) {
            int iconSize = Math.max(18, headerH - 6);
            graphics.blit(logoTex, winX1 + 10, winY1 + (headerH - iconSize) / 2, 0, 0, iconSize, iconSize, iconSize, iconSize);
            titleOffsetX = 10 + iconSize + 8;
        }
        graphics.drawString(this.font, "CUBEKESTREL", winX1 + titleOffsetX, winY1 + (headerH - 8) / 2, 0xFFE01A26, true);
        String hint = "LMB: Toggle | Arrow / RMB: Settings";
        graphics.drawString(this.font, hint, winX2 - this.font.width(hint) - 12, winY1 + (headerH - 8) / 2, 0xFF9E9EA6, false);
        graphics.flush();

        if (activeTab >= 0 && activeTab < 5) {
            renderModules(graphics, mouseX, mouseY, fbWidth, fbHeight, scale);
        } else if (activeTab == 5) {
            renderPromocodeTab(graphics, mouseX, mouseY, fbWidth, fbHeight, scale);
        }
    }

    private void renderModules(GuiGraphics graphics, int mouseX, int mouseY, int W, int H, double scale) {
        List<CheatModule> modules = CheatRegistry.getByCategory(TAB_CATEGORIES[activeTab]);

        double marginX = W * 0.05;
        double marginY = H * 0.05;
        double sidebarX = marginX + 170.0;

        int contentX = (int) ((sidebarX + 10.0) / scale);
        int contentTop = (int) ((marginY + 44.0 + 16.0) / scale);
        int contentBottom = (int) ((H - marginY - 16.0) / scale);
        int contentWidth = (int) ((W - marginX - 24.0) / scale) - contentX;

        graphics.enableScissor(contentX, contentTop, contentX + contentWidth, contentBottom);

        int modY = contentTop - scrollOffset;

        for (CheatModule mod : modules) {
            if (mod instanceof com.cubekestrel.cheats.render.HUD) continue;
            List<NumberSetting> settings = mod.getSettings();
            List<BooleanSetting> bools = mod.getBoolSettings();
            boolean isExpanded = expandedModules.contains(mod);

            int headerCardH = 36;
            int expandedH = isExpanded ? getExpandedHeight(mod, bools.size(), settings.size()) : 0;
            int totalCardH = headerCardH + expandedH;

            boolean hovered = isInside(mouseX, mouseY, contentX, modY, contentWidth, headerCardH)
                    && mouseY >= contentTop && mouseY <= contentBottom;

            int cardBg = mod.isEnabled() ? 0xE6261115 : (hovered ? 0xE6222229 : 0xE616161B);
            graphics.fill(contentX, modY, contentX + contentWidth, modY + headerCardH, cardBg);

            if (isExpanded) {
                graphics.fill(contentX, modY + headerCardH, contentX + contentWidth, modY + totalCardH, 0xE6121216);
                graphics.fill(contentX + 8, modY + headerCardH, contentX + contentWidth - 8, modY + headerCardH + 1, 0xFF2D2D36);
            }

            graphics.renderOutline(contentX, modY, contentWidth, totalCardH, mod.isEnabled() ? 0xFFE01A26 : 0xFF2E2E38);

            if (mod.isEnabled()) {
                graphics.fill(contentX, modY, contentX + 3, modY + totalCardH, 0xFFE01A26);
            }

            graphics.drawString(this.font, mod.getName(), contentX + 12, modY + 7, mod.isEnabled() ? 0xFFFFFFFF : 0xFFD8D8DF, false);
            graphics.drawString(this.font, mod.getDescription(), contentX + 12, modY + 20, 0xFF9E9EA6, false);

            // Стрелка разворота справа
            String arrow = isExpanded ? "▲" : "▼";
            int arrowBoxX = contentX + contentWidth - 26;
            boolean arrowHover = isInside(mouseX, mouseY, arrowBoxX, modY + 4, 22, 28);
            if (arrowHover) {
                graphics.fill(arrowBoxX, modY + 4, arrowBoxX + 22, modY + 32, 0x25FFFFFF);
            }
            graphics.drawString(this.font, arrow, arrowBoxX + 7, modY + 14, isExpanded ? 0xFFE01A26 : 0xFF9E9EA6, false);

            if (isExpanded) {
                int curY = modY + headerCardH + 6;

                // 1. Бинд клавиши (всегда на английском)
                String keyName = (bindingModule == mod)
                        ? "Press key..."
                        : (mod.getKey() == GLFW.GLFW_KEY_UNKNOWN ? "None" : getEnglishKeyName(mod.getKey()));

                graphics.drawString(this.font, "Bind:", contentX + 14, curY + 4, 0xFF9E9EA6, false);
                int bindBtnW = this.font.width(keyName) + 12;
                int bindBtnX = contentX + contentWidth - bindBtnW - 12;
                boolean bindHover = isInside(mouseX, mouseY, bindBtnX, curY, bindBtnW, 16);

                graphics.fill(bindBtnX, curY, bindBtnX + bindBtnW, curY + 16, (bindingModule == mod || bindHover) ? 0x35E01A26 : 0xFF202026);
                graphics.renderOutline(bindBtnX, curY, bindBtnW, 16, bindingModule == mod ? 0xFFE01A26 : 0xFF383842);
                graphics.drawString(this.font, keyName, bindBtnX + 6, curY + 4, bindingModule == mod ? 0xFFE01A26 : 0xFFFFFFFF, false);
                curY += 22;

                // 2. BooleanSetting
                for (BooleanSetting bool : bools) {
                    boolean bHover = isInside(mouseX, mouseY, contentX + 12, curY, contentWidth - 24, 18);
                    if (bHover) {
                        graphics.fill(contentX + 12, curY, contentX + contentWidth - 12, curY + 18, 0x15FFFFFF);
                    }
                    graphics.drawString(this.font, bool.getDisplayName(), contentX + 14, curY + 5, 0xFFD8D8DF, false);

                    String stateStr = bool.getValue() ? "ON" : "OFF";
                    int stateCol = bool.getValue() ? 0xFFE01A26 : 0xFF787882;
                    graphics.drawString(this.font, stateStr, contentX + contentWidth - this.font.width(stateStr) - 14, curY + 5, stateCol, false);
                    curY += 22;
                }

                // 3. NumberSetting (ползунки)
                for (NumberSetting num : settings) {
                    String valStr = String.valueOf(num.getValue());

                    graphics.drawString(this.font, num.getDisplayName(), contentX + 14, curY + 2, 0xFFD8D8DF, false);
                    graphics.drawString(this.font, valStr, contentX + contentWidth - this.font.width(valStr) - 14, curY + 2, 0xFFE01A26, false);

                    int sliderW = Math.min(130, contentWidth / 2);
                    int sliderX = contentX + contentWidth - sliderW - 14;
                    int sliderY = curY + 14;
                    int sliderH = 2;

                    double percent = (num.getValue() - num.getMin()) / (num.getMax() - num.getMin());
                    percent = Math.max(0.0, Math.min(1.0, percent));
                    int fillW = (int) (sliderW * percent);

                    graphics.fill(sliderX, sliderY, sliderX + sliderW, sliderY + sliderH, 0xFF2A2A32);
                    graphics.fill(sliderX, sliderY, sliderX + fillW, sliderY + sliderH, 0xFFE01A26);
                    graphics.fill(sliderX + fillW - 2, sliderY - 2, sliderX + fillW + 2, sliderY + sliderH + 2, 0xFFFFFFFF);
                    curY += 24;
                }


                if (mod instanceof XRay) {
                    int obW = contentWidth - 28;
                    int obX = contentX + 14;
                    boolean obHov = isInside(mouseX, mouseY, obX, curY, obW, 18);
                    graphics.fill(obX, curY, obX + obW, curY + 18, obHov ? 0xFFE01A26 : 0xFF22222A);
                    graphics.renderOutline(obX, curY, obW, 18, 0xFF3A3A46);
                    String obLbl = com.cubekestrel.utils.I18nHelper.tr("Выбрать руды и цвета...", "Configure Ores & Colors...");
                    graphics.drawString(this.font, obLbl, obX + (obW - this.font.width(obLbl)) / 2, curY + 5, 0xFFFFFFFF, false);
                    curY += 24;
                }
                if (mod instanceof FriendAdder) {
                    List<String> friends = new ArrayList<>(FriendManager.getList());
                    int clearBtnW = contentWidth - 28;
                    int clearBtnX = contentX + 14;
                    boolean clearHover = isInside(mouseX, mouseY, clearBtnX, curY, clearBtnW, 18);

                    graphics.fill(clearBtnX, curY, clearBtnX + clearBtnW, curY + 18, clearHover ? 0x45E01A26 : 0xFF202026);
                    graphics.renderOutline(clearBtnX, curY, clearBtnW, 18, 0xFFE01A26);
                    String clearText = "Clear all friends (" + friends.size() + ")";
                    graphics.drawString(this.font, clearText, clearBtnX + (clearBtnW - this.font.width(clearText)) / 2, curY + 5, 0xFFFFFFFF, false);
                    curY += 22;

                    if (friends.isEmpty()) {
                        graphics.drawString(this.font, com.cubekestrel.utils.I18nHelper.tr("Список друзей пуст", "Friend list is empty"), contentX + 14, curY + 4, 0xFF787882, false);
                        curY += 18;
                    } else {
                        for (String friend : friends) {
                            int delW = 20;
                            int delX = contentX + contentWidth - delW - 14;
                            boolean delHover = isInside(mouseX, mouseY, delX, curY, delW, 16);

                            graphics.drawString(this.font, "• " + friend, contentX + 16, curY + 4, 0xFFD8D8DF, false);
                            graphics.fill(delX, curY, delX + delW, curY + 16, delHover ? 0xFFE01A26 : 0xFF282832);
                            graphics.drawString(this.font, "X", delX + 7, curY + 4, 0xFFFFFFFF, false);
                            curY += 20;
                        }
                    }
                }
            }

            modY += totalCardH + 8;
        }

        graphics.disableScissor();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.minecraft == null) return super.mouseClicked(mouseX, mouseY, button);

        int W = this.minecraft.getWindow().getWidth();
        int H = this.minecraft.getWindow().getHeight();
        double scale = this.minecraft.getWindow().getGuiScale();

        double mx = mouseX * scale;
        double glY = H - (mouseY * scale);

        double marginX = W * 0.05;
        double marginY = H * 0.05;
        double winMinX = marginX;
        double winMinY = marginY;
        double winMaxY = H - marginY;
        double headerY = winMaxY - 44.0;
        double sidebarX = winMinX + 170.0;

        // 1. Клик по левым вкладкам (0..6: 5 = PROMOCODE, 6 = THEMES)
        if (button == 0) {
            double tabH = 42.0;
            for (int i = 0; i < 7; i++) {
                double yTop = (i == 5) ? (winMinY + 12.0 + tabH * 2.0 + 6.0)
                        : (i == 6) ? (winMinY + 12.0 + tabH)
                        : (headerY - 12.0 - i * (tabH + 6.0));
                double yBot = yTop - tabH;
                if ((winMinX + 10.0) <= mx && mx <= (sidebarX - 10.0) && yBot <= glY && glY <= yTop) {
                    activeTab = i;
                    scrollOffset = 0;
                    bindingModule = null;
                    if (i == 5) {
                        promoInputFocused = true;
                        PromoManager.ensureLoaded();
                    }
                    return true;
                }
            }
        }

        // 2. Вкладка PROMOCODE (5)
        if (activeTab == 5 && button == 0 && handlePromocodeClick(mouseX, mouseY, W, H, scale)) {
            return true;
        }

        // 3. Вкладка THEMES (6)
        if (activeTab == 6 && button == 0) {
            double contentMinX = sidebarX + 24.0;
            double contentMaxY = headerY - 24.0;
            double itemH = 46.0;
            double gap = 10.0;
            double listW = 340.0;

            for (int c = 0; c < 4; c++) {
                double yTop = contentMaxY - c * (itemH + gap);
                if (contentMinX <= mx && mx <= (contentMinX + listW) && (yTop - itemH) <= glY && glY <= yTop) {
                    mode = c;
                    ConfigManager.save();
                    return true;
                }
            }
        }

        // 3. Вкладки модулей (0..4)
        if (activeTab >= 0 && activeTab < 5) {
            int contentX = (int) ((sidebarX + 10.0) / scale);
            int contentTop = (int) ((marginY + 44.0 + 16.0) / scale);
            int contentBottom = (int) ((H - marginY - 16.0) / scale);
            int contentWidth = (int) ((W - marginX - 24.0) / scale) - contentX;

            if (mouseY < contentTop || mouseY > contentBottom) {
                return super.mouseClicked(mouseX, mouseY, button);
            }

            List<CheatModule> modules = CheatRegistry.getByCategory(TAB_CATEGORIES[activeTab]);
            int modY = contentTop - scrollOffset;

            for (CheatModule mod : modules) {
                List<NumberSetting> settings = mod.getSettings();
                List<BooleanSetting> bools = mod.getBoolSettings();
                boolean isExpanded = expandedModules.contains(mod);

                int headerCardH = 36;
                if (button == 1 && mod instanceof Cosmetics && mouseX >= contentX && mouseX <= contentX + contentWidth && mouseY >= modY && mouseY <= modY + headerCardH) {
                    this.minecraft.setScreen(new CosmeticsScreen());
                    return true;
                }
                int expandedH = isExpanded ? getExpandedHeight(mod, bools.size(), settings.size()) : 0;
                int totalCardH = headerCardH + expandedH;

                // Клик по шапке карточки модуля
                if (isInside(mouseX, mouseY, contentX, modY, contentWidth, headerCardH)) {
                    int arrowBoxX = contentX + contentWidth - 26;
                    if (button == 1 || isInside(mouseX, mouseY, arrowBoxX, modY + 4, 22, 28)) {
                        if (isExpanded) expandedModules.remove(mod);
                        else expandedModules.add(mod);
                        return true;
                    } else if (button == 0) {
                        mod.toggle();
                        return true;
                    }
                }

                // Клик по настройкам внутри раскрытой карточки
                if (isExpanded && button == 0) {
                    int curY = modY + headerCardH + 6;

                    // Кнопка бинда
                    String keyName = (bindingModule == mod)
                            ? "Нажмите клавишу..."
                            : (mod.getKey() == GLFW.GLFW_KEY_UNKNOWN ? "Нет" : InputConstants.getKey(mod.getKey(), 0).getDisplayName().getString().toUpperCase());
                    int bindBtnW = this.font.width(keyName) + 12;
                    int bindBtnX = contentX + contentWidth - bindBtnW - 12;

                    if (isInside(mouseX, mouseY, bindBtnX, curY, bindBtnW, 16)) {
                        bindingModule = (bindingModule == mod) ? null : mod;
                        return true;
                    }
                    curY += 22;

                    // BooleanSetting
                    for (BooleanSetting bool : bools) {
                        if (isInside(mouseX, mouseY, contentX + 12, curY, contentWidth - 24, 18)) {
                            bool.toggle();
                            return true;
                        }
                        curY += 22;
                    }

                    // NumberSetting (ползунки)
                    for (NumberSetting num : settings) {
                        int sliderW = Math.min(130, contentWidth / 2);
                        int sliderX = contentX + contentWidth - sliderW - 14;
                        int sliderY = curY + 10;
                        if (isInside(mouseX, mouseY, sliderX - 4, sliderY, sliderW + 8, 12)) {
                            draggingSetting = num;
                            dragSliderX = sliderX;
                            dragSliderWidth = sliderW;
                            double percent = Math.max(0.0, Math.min(1.0, (mouseX - sliderX) / (double) sliderW));
                            num.setValue(num.getMin() + percent * (num.getMax() - num.getMin()));
                            return true;
                        }
                        curY += 24;
                    }


                    if (mod instanceof XRay) {
                        int obW = contentWidth - 28;
                        int obX = contentX + 14;
                        if (isInside(mouseX, mouseY, obX, curY, obW, 18) && this.minecraft != null) {
                            this.minecraft.setScreen(new XRayScreen(this));
                            return true;
                        }
                        curY += 24;
                    }
                    if (mod instanceof FriendAdder) {
                        List<String> friends = new ArrayList<>(FriendManager.getList());
                        int clearBtnW = contentWidth - 28;
                        int clearBtnX = contentX + 14;

                        if (isInside(mouseX, mouseY, clearBtnX, curY, clearBtnW, 18)) {
                            FriendManager.clear();
                            if (this.minecraft.player != null) {
                                this.minecraft.player.sendSystemMessage(Component.literal("§c[Friend] §fFriend list cleared."));
                            }
                            return true;
                        }
                        curY += 22;

                        if (friends.isEmpty()) {
                            curY += 18;
                        } else {
                            for (String friend : friends) {
                                int delW = 20;
                                int delX = contentX + contentWidth - delW - 14;
                                if (isInside(mouseX, mouseY, delX, curY, delW, 16)) {
                                    FriendManager.removeFriend(friend);
                                    if (this.minecraft.player != null) {
                                        this.minecraft.player.sendSystemMessage(Component.literal("§c[Friend] §fRemoved friend: §e" + friend));
                                    }
                                    return true;
                                }
                                curY += 20;
                            }
                        }
                    }
                }

                modY += totalCardH + 8;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && draggingSetting != null) {
            draggingSetting = null;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (activeTab >= 0 && activeTab < 4) {
            scrollOffset = Math.max(0, scrollOffset - (int) (verticalAmount * 20));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (bindingModule != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                bindingModule.setKey(GLFW.GLFW_KEY_UNKNOWN);
            } else {
                bindingModule.setKey(keyCode);
            }
            bindingModule = null;
            return true;
        }
        if (activeTab == 5 && promoInputFocused) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (!promoInput.isEmpty()) promoInput = promoInput.substring(0, promoInput.length() - 1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                PromoManager.activateAsync(promoInput);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_V && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && this.minecraft != null) {
                String clip = this.minecraft.keyboardHandler.getClipboard();
                if (clip != null) {
                    promoInput += clip.replaceAll("[^A-Za-z0-9_-]", "").toUpperCase();
                    if (promoInput.length() > 32) promoInput = promoInput.substring(0, 32);
                }
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (activeTab == 5 && promoInputFocused) {
            if ((codePoint >= 'a' && codePoint <= 'z') || (codePoint >= 'A' && codePoint <= 'Z')
                    || (codePoint >= '0' && codePoint <= '9') || codePoint == '-' || codePoint == '_') {
                if (promoInput.length() < 32) promoInput += Character.toUpperCase(codePoint);
                return true;
            }
        }
        return super.charTyped(codePoint, modifiers);
    }

    private void renderPromocodeTab(GuiGraphics g, int mouseX, int mouseY, int W, int H, double scale) {
        PromoManager.ensureLoaded();
        if (PromoManager.consumeClearInputRequest()) {
            promoInput = "";
        }
        int contentX = (int) ((W * 0.05 + 180.0) / scale);
        int contentTop = (int) ((H * 0.05 + 62.0) / scale);
        int contentBottom = (int) ((H * 0.95 - 18.0) / scale);
        int contentWidth = Math.min(480, (int) ((W * 0.95 - 24.0) / scale) - contentX);

        int y = contentTop;
        g.drawString(this.font, "PROMOCODE ACTIVATION", contentX, y, 0xFFFFFFFF, false);
        y += 14;

        int btnW = 104, inputW = Math.max(140, contentWidth - btnW - 8), boxH = 22;
        g.fill(contentX, y, contentX + inputW, y + boxH, 0xFF141419);
        g.renderOutline(contentX, y, inputW, boxH, promoInputFocused ? 0xFFE01A26 : 0xFF2E2E38);

        boolean blink = ((System.currentTimeMillis() / 500L) % 2L) == 0L;
        String disp = promoInput.isEmpty()
                ? (promoInputFocused ? (blink ? "|" : "") : "Enter code or Ctrl+V...")
                : (promoInput + (promoInputFocused && blink ? "|" : ""));
        g.drawString(this.font, disp, contentX + 8, y + 7, promoInput.isEmpty() && !promoInputFocused ? 0xFF6E6E7A : 0xFFFFFFFF, false);

        int btnX = contentX + inputW + 8;
        boolean btnHover = isInside(mouseX, mouseY, btnX, y, btnW, boxH);
        g.fill(btnX, y, btnX + btnW, y + boxH, PromoManager.isBusy() ? 0xFF3A3A44 : (btnHover ? 0xFFFF2432 : 0xFFE01A26));
        String btnLbl = PromoManager.isBusy() ? "CHECKING..." : "ACTIVATE";
        g.drawString(this.font, btnLbl, btnX + (btnW - this.font.width(btnLbl)) / 2, y + 7, 0xFFFFFFFF, false);
        y += boxH + 8;

        g.drawString(this.font, PromoManager.getStatusMessage(), contentX, y, PromoManager.isStatusError() ? 0xFFFF5555 : 0xFF4ADE80, false);
        y += 18;

        if (System.currentTimeMillis() - copiedFeedbackMs < 2000L && !copiedFeedbackText.isEmpty()) {
            g.drawString(this.font, copiedFeedbackText, contentX, y - 4, 0xFFFACC15, false);
        }

        y += 6;
        g.drawString(this.font, "MY REWARDS (click to reveal promocode):", contentX, y, 0xFFB8B8C4, false);
        y += 14;

        List<PromoManager.UnlockedReward> rewards = PromoManager.getUnlockedRewards();
        if (rewards.isEmpty()) {
            g.fill(contentX, y, contentX + contentWidth, y + 24, 0xAA121217);
            g.renderOutline(contentX, y, contentWidth, 24, 0xFF262630);
            g.drawString(this.font, "No activated rewards yet", contentX + 10, y + 8, 0xFF787885, false);
            y += 30;
        } else {
            for (PromoManager.UnlockedReward r : rewards) {
                boolean isOpen = r.rewardId.equals(expandedRewardId);
                int cardH = isOpen ? 44 : 24;
                boolean hover = isInside(mouseX, mouseY, contentX, y, contentWidth, 24);
                g.fill(contentX, y, contentX + contentWidth, y + cardH, hover ? 0xCC1B1B24 : 0xAA131319);
                g.renderOutline(contentX, y, contentWidth, cardH, isOpen ? 0xFFE01A26 : 0xFF2B2B36);
                g.fill(contentX, y, contentX + 3, y + cardH, 0xFFE01A26);
                g.drawString(this.font, r.rewardName, contentX + 10, y + 8, 0xFFFFFFFF, false);
                g.drawString(this.font, isOpen ? "▲" : "▼", contentX + contentWidth - 16, y + 8, 0xFF9E9EA8, false);
                if (isOpen) {
                    g.drawString(this.font, "Promocode: " + r.promoCode, contentX + 10, y + 27, 0xFFFACC15, false);
                    int copyW = 74, copyX = contentX + contentWidth - copyW - 8, copyY = y + 24;
                    boolean cHov = isInside(mouseX, mouseY, copyX, copyY, copyW, 16);
                    g.fill(copyX, copyY, copyX + copyW, copyY + 16, cHov ? 0xFFE01A26 : 0xFF252530);
                    g.drawString(this.font, "Copy", copyX + (copyW - this.font.width("Copy")) / 2, copyY + 4, 0xFFFFFFFF, false);
                }
                y += cardH + 6;
            }
        }

        String tr = PromoManager.getTransferCode();
        int trBoxH = 44, trY = Math.max(y + 10, contentBottom - trBoxH);
        g.fill(contentX, trY, contentX + contentWidth, trY + trBoxH, 0xCC121218);
        g.renderOutline(contentX, trY, contentWidth, trBoxH, 0xFF2E2E3A);
        g.drawString(this.font, "TRANSFER CODE (for nickname change):", contentX + 10, trY + 7, 0xFF9E9EA8, false);
        if (tr == null || tr.isEmpty()) {
            g.drawString(this.font, "Appears after activating a promocode", contentX + 10, trY + 23, 0xFF6E6E7A, false);
        } else {
            g.drawString(this.font, tr, contentX + 10, trY + 23, 0xFF38BDF8, false);
            int reqW = 126, reqX = contentX + contentWidth - reqW - 10, reqY = trY + 19;
            boolean rHov = isInside(mouseX, mouseY, reqX, reqY, reqW, 18);
            g.fill(reqX, reqY, reqX + reqW, reqY + 18, rHov ? 0xFFE01A26 : 0xFF242430);
            String reqLbl = "Request Transfer";


            g.drawString(this.font, reqLbl, reqX + (reqW - this.font.width(reqLbl)) / 2, reqY + 5, 0xFFFFFFFF, false);
        }
    }

    private boolean handlePromocodeClick(double mouseX, double mouseY, int W, int H, double scale) {
        int contentX = (int) ((W * 0.05 + 180.0) / scale);
        int contentTop = (int) ((H * 0.05 + 62.0) / scale);
        int contentBottom = (int) ((H * 0.95 - 18.0) / scale);
        int contentWidth = Math.min(480, (int) ((W * 0.95 - 24.0) / scale) - contentX);

        int y = contentTop + 14, btnW = 104, inputW = Math.max(140, contentWidth - btnW - 8), boxH = 22;
        if (isInside(mouseX, mouseY, contentX, y, inputW, boxH)) {
            promoInputFocused = true;
            return true;
        }
        if (isInside(mouseX, mouseY, contentX + inputW + 8, y, btnW, boxH)) {
            promoInputFocused = true;
            PromoManager.activateAsync(promoInput);
            return true;
        }

        y += boxH + 46;
        List<PromoManager.UnlockedReward> rewards = PromoManager.getUnlockedRewards();
        if (rewards.isEmpty()) {
            y += 30;
        } else {
            for (PromoManager.UnlockedReward r : rewards) {
                boolean isOpen = r.rewardId.equals(expandedRewardId);
                int cardH = isOpen ? 44 : 24;
                if (isOpen && this.minecraft != null && isInside(mouseX, mouseY, contentX + contentWidth - 82, y + 24, 74, 16)) {
                    this.minecraft.keyboardHandler.setClipboard(r.promoCode);
                    copiedFeedbackText = "Promocode copied!";
                    copiedFeedbackMs = System.currentTimeMillis();
                    return true;
                }
                if (isInside(mouseX, mouseY, contentX, y, contentWidth, 24)) {
                    expandedRewardId = isOpen ? null : r.rewardId;
                    return true;
                }
                y += cardH + 6;
            }
        }

        String tr = PromoManager.getTransferCode();
        if (tr != null && !tr.isEmpty() && this.minecraft != null) {
            y += 6;
            if (transferExpanded && isInside(mouseX, mouseY, contentX + contentWidth - 82, y + 24, 74, 16)) {
                this.minecraft.keyboardHandler.setClipboard(tr);
                copiedFeedbackText = "Transfer Code copied!";
                copiedFeedbackMs = System.currentTimeMillis();
                return true;
            }
            if (isInside(mouseX, mouseY, contentX, y, contentWidth, 24)) {
                transferExpanded = !transferExpanded;
                return true;
            }
        }
        promoInputFocused = false;
        return false;
    }

    private int getExpandedHeight(CheatModule mod, int boolCount, int numCount) {
        int h = 26 + (boolCount * 22) + (numCount * 24);
        if (mod instanceof FriendAdder) {
            int friendsCount = FriendManager.getList().size();
            h += 24 + (friendsCount == 0 ? 18 : friendsCount * 20);
        }
        if (mod instanceof XRay) {
            h += 24;
        }
        return h;
    }

    private String getEnglishKeyName(int keyCode) {
        String raw = InputConstants.getKey(keyCode, 0).getName();
        String cleaned = raw.replace("key.keyboard.", "")
                .replace("key.mouse.", "MOUSE_")
                .replace("left.", "L")
                .replace("right.", "R")
                .replace(".", "_")
                .toUpperCase();
        return cleaned.isEmpty() ? "KEY_" + keyCode : cleaned;
    }

    private boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX <= (x + width) && mouseY >= y && mouseY <= (y + height);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        ConfigManager.save();
        draggingSetting = null;
        bindingModule = null;
        if (programId != -1) {
            GL33.glDeleteProgram(programId);
            GL33.glDeleteVertexArrays(vaoId);
            GL33.glDeleteBuffers(vboId);
            programId = -1;
        }
        super.removed();
    }

    private int compileShader(int type, String source) {
        int shader = GL33.glCreateShader(type);
        GL33.glShaderSource(shader, source);
        GL33.glCompileShader(shader);
        if (GL33.glGetShaderi(shader, GL33.GL_COMPILE_STATUS) == GL33.GL_FALSE) {
            throw new RuntimeException("Shader compile error: " + GL33.glGetShaderInfoLog(shader));
        }
        return shader;
    }

    private String loadResource(String path) {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream(path)) {
            if (is == null) throw new RuntimeException("Shader not found: " + path);
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
