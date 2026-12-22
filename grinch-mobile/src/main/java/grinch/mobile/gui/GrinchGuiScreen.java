package grinch.mobile.gui;

import grinch.mobile.GrinchMod;
import grinch.mobile.module.Category;
import grinch.mobile.module.Module;
import grinch.mobile.module.ModuleManager;
import grinch.mobile.module.impl.HudModule;
import grinch.mobile.setting.Setting;
import grinch.mobile.util.Palette;
import grinch.mobile.util.Render;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Touch-friendly ClickGUI. Big rows and buttons, tap to select a module,
 * tap the switch to enable it, drag to scroll, drag sliders.
 */
public final class GrinchGuiScreen extends Screen {
    private static final int TOP_BAR = 34;
    private static final int PAD = 8;
    private static final int ROW_H = 40;
    private static final int ROW_GAP = 4;

    private static final int[] COLOR_CYCLE = {
        0xFF9B6BFF, 0xFF55E0FF, 0xFF4ADE80, 0xFFFACC15, 0xFFFF7A30, 0xFFF87171,
        0xFFFF5CD6, 0xFFB57BFF, 0xFFFFFFFF, 0xFF55E07F, 0xFFE8E6E3, 0xFF9A96A0
    };

    private final ModuleManager modules;
    private Category category = Category.BASE_FINDING;
    private Module selected;
    private int listScroll = 0;
    private int settingsScroll = 0;

    // interaction state
    private int pressZone = 0; // 1 = module list, 2 = settings panel
    private double pressX, pressY;
    private int pressScroll;
    private boolean pressDragged;
    private Module pressModule;
    private boolean pressTogglePill;
    private Setting pressSetting;
    private int pressAction = 0; // 1 = toggle module, 2 = bind, 3 = bool, 4 = enum, 5 = color, 6 = string
    private int draggingSlider = -1;
    private float sliderX, sliderW;
    private Setting editingSetting;
    private boolean capturingBind;

    // layout cache (set in render and used for hit testing)
    private int sidebarW, listX, listY, listW, listH, panelX, panelY, panelW, panelH;
    private int settingsY;

    public GrinchGuiScreen(ModuleManager modules) {
        super(Component.literal("Grinch Mobile"));
        this.modules = modules;
        List<Module> first = modules.byCategory(category);
        this.selected = first.isEmpty() ? null : first.get(0);
    }

    private static int accent() {
        return Palette.hueColor(HudModule.hue());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        GrinchMod.get().config().save();
        if (this.minecraft != null) this.minecraft.setScreen(null);
    }

    private static String fit(String text, int maxWidth) {
        if (Render.textWidth(text) <= maxWidth) return text;
        String cut = text;
        while (cut.length() > 1 && Render.textWidth(cut + "...") > maxWidth) cut = cut.substring(0, cut.length() - 1);
        return cut + "...";
    }

    private void computeLayout() {
        sidebarW = Math.max(88, Math.min(144, Math.round(width * 0.17f)));
        listX = sidebarW + PAD;
        listY = TOP_BAR + PAD;
        int remaining = width - listX - PAD * 2;
        listW = Math.max(130, Math.min(268, Math.round(remaining * 0.42f)));
        panelX = listX + listW + PAD;
        panelW = Math.max(140, width - panelX - PAD);
        int contentH = height - TOP_BAR - PAD * 2;
        listH = contentH;
        panelY = listY;
        panelH = contentH;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        computeLayout();
        int accent = accent();
        g.fill(0, 0, width, height, 0xE8101016);

        // ---- top bar
        Render.fill(g, 0, 0, width, TOP_BAR, Palette.BG1);
        Render.fill(g, 0, TOP_BAR - 2, width, TOP_BAR, Palette.OUTLINE);
        Render.fill(g, 12, 9, 16, 25, accent);
        Render.textShadow(g, "GRINCH", 22, 8, Palette.TEXT);
        Render.textShadow(g, "MOBILE " + GrinchMod.VERSION, 22 + Render.textWidth("GRINCH") + 6, 8, Palette.TEXT_DIM);
        String hint = "Tap a module to select  -  Tap the switch to toggle";
        int hintW = Render.textWidth(hint);
        int hintX = (width - hintW) / 2;
        if (hintX > 230 && hintX + hintW < width - 90) {
            Render.text(g, hint, hintX, 12, Palette.TEXT_DIM);
        }
        // Done button
        int doneW = 64, doneH = 22, doneX = width - doneW - 10, doneY = 6;
        boolean overDone = mouseX >= doneX && mouseX <= doneX + doneW && mouseY >= doneY && mouseY <= doneY + doneH;
        Render.fill(g, doneX, doneY, doneX + doneW, doneY + doneH, overDone ? accent : Palette.BG3);
        Render.outline(g, doneX, doneY, doneW, doneH, accent, 1f);
        Render.textCentered(g, "DONE", doneX + doneW / 2f, doneY + 7, overDone ? Palette.BG0 : Palette.TEXT);

        // ---- sidebar
        int tabY = TOP_BAR + PAD;
        int tabH = 46, tabW = sidebarW - 12;
        for (Category c : Category.values()) {
            boolean active = c == category;
            boolean hover = mouseX >= 6 && mouseX <= 6 + tabW && mouseY >= tabY && mouseY <= tabY + tabH;
            Render.fill(g, 6, tabY, 6 + tabW, tabY + tabH, active ? Palette.BG3 : (hover ? Palette.BG2 : Palette.BG1));
            if (active) {
                Render.fill(g, 6, tabY, 9, tabY + tabH, accent);
                Render.outline(g, 6, tabY, tabW, tabH, Palette.alpha(accent, 150), 1f);
            } else {
                Render.outline(g, 6, tabY, tabW, tabH, Palette.OUTLINE, 1f);
            }
            int count = modules.byCategory(c).size();
            Render.text(g, c.label, 16, tabY + 9, active ? Palette.TEXT : Palette.TEXT_DIM);
            Render.text(g, count + " modules", 16, tabY + 24, active ? accent : Palette.TEXT_DIM);
            tabY += tabH + 6;
        }
        Render.text(g, "Grinch Mobile", 10, height - 30, Palette.TEXT_DIM);
        Render.text(g, "Java port - Mojo OK", 10, height - 18, Palette.TEXT_DIM);

        // ---- module list
        Render.fill(g, listX, listY, listX + listW, listY + listH, Palette.BG1);
        Render.outline(g, listX, listY, listW, listH, Palette.OUTLINE, 1f);
        List<Module> shown = modules.byCategory(category);
        int totalRows = shown.size() * (ROW_H + ROW_GAP) + ROW_GAP;
        int maxListScroll = Math.max(0, totalRows - listH);
        listScroll = Math.max(0, Math.min(maxListScroll, listScroll));
        g.enableScissor(listX + 1, listY + 1, listX + listW - 1, listY + listH - 1);
        int rowY = listY + ROW_GAP - listScroll;
        for (Module m : shown) {
            boolean sel = m == selected;
            boolean hover = mouseX >= listX && mouseX <= listX + listW && mouseY >= rowY && mouseY <= rowY + ROW_H;
            Render.fill(g, listX + ROW_GAP, rowY, listX + listW - ROW_GAP, rowY + ROW_H, sel ? Palette.BG3 : (hover ? Palette.BG2 : Palette.BG1));
            if (m.isEnabled()) Render.fill(g, listX + ROW_GAP, rowY, listX + ROW_GAP + 3, rowY + ROW_H, accent);
            if (sel) Render.outline(g, listX + ROW_GAP, rowY, listW - ROW_GAP * 2, ROW_H, accent, 1f);
            int pillW = 46, pillH = 22, pillX = listX + listW - ROW_GAP - pillW - 6, pillY = rowY + (ROW_H - pillH) / 2;
            Render.text(g, fit(m.name, pillX - (listX + ROW_GAP + 12)), listX + ROW_GAP + 12, rowY + 8, m.isEnabled() ? Palette.TEXT : Palette.TEXT_DIM);
            String sub = m.isEnabled() ? "enabled" : "disabled";
            Render.text(g, sub, listX + ROW_GAP + 12, rowY + 22, m.isEnabled() ? accent : Palette.TEXT_DIM);
            Render.fill(g, pillX, pillY, pillX + pillW, pillY + pillH, m.isEnabled() ? accent : Palette.BG3);
            Render.outline(g, pillX, pillY, pillW, pillH, m.isEnabled() ? accent : Palette.OUTLINE, 1f);
            int knob = 18, knobX = m.isEnabled() ? pillX + pillW - knob - 2 : pillX + 2;
            Render.fill(g, knobX, pillY + 2, knobX + knob, pillY + pillH - 2, m.isEnabled() ? Palette.BG0 : Palette.TEXT_DIM);
            rowY += ROW_H + ROW_GAP;
        }
        g.disableScissor();
        if (maxListScroll > 0) {
            int trackH = listH - 8;
            int thumbH = Math.max(24, trackH * listH / totalRows);
            int thumbY = listY + 4 + (int) ((trackH - thumbH) * (listScroll / (float) maxListScroll));
            Render.fill(g, listX + listW - 4, listY + 4, listX + listW - 1, listY + listH - 4, Palette.BG3);
            Render.fill(g, listX + listW - 4, thumbY, listX + listW - 1, thumbY + thumbH, accent);
        }

        // ---- settings panel
        Render.fill(g, panelX, panelY, panelX + panelW, panelY + panelH, Palette.BG1);
        Render.outline(g, panelX, panelY, panelW, panelH, Palette.OUTLINE, 1f);
        renderPanel(g, mouseX, mouseY, accent);

        // bind capture / string editing banner
        if (capturingBind) {
            banner(g, "Press any key to bind (Esc cancels)", accent);
        } else if (editingSetting != null) {
            banner(g, "Typing value - Enter to finish, Esc to cancel", accent);
        }
    }

    private void banner(GuiGraphics g, String text, int accent) {
        int w = Render.textWidth(text) + 28;
        int x = (width - w) / 2, y = height - 44;
        Render.fill(g, x, y, x + w, y + 24, Palette.BG3);
        Render.outline(g, x, y, w, 24, accent, 1f);
        Render.textCentered(g, text, width / 2f, y + 8, Palette.TEXT);
    }

    private void renderPanel(GuiGraphics g, int mouseX, int mouseY, int accent) {
        if (selected == null) {
            Render.textCentered(g, "Select a module", panelX + panelW / 2f, panelY + 20, Palette.TEXT_DIM);
            return;
        }
        int innerX = panelX + 10;
        int innerW = panelW - 20;
        int y = panelY + 9;

        // header
        Render.textShadow(g, selected.name, innerX, y, Palette.TEXT);
        Render.text(g, selected.category.label + (selected.favorite ? "  *" : ""), innerX + innerW - Render.textWidth(selected.category.label + "  *"), y + 1, accent);
        y += 14;
        // wrapped description
        for (String line : wrap(selected.description, innerW)) {
            Render.text(g, line, innerX, y, Palette.TEXT_DIM);
            y += 10;
        }
        y += 4;

        // big enable button
        int enableH = 34;
        boolean on = selected.isEnabled();
        boolean hoverEnable = mouseX >= innerX && mouseX <= innerX + innerW && mouseY >= y && mouseY <= y + enableH;
        Render.fill(g, innerX, y, innerX + innerW, y + enableH, on ? Palette.alpha(accent, hoverEnable ? 230 : 180) : (hoverEnable ? Palette.BG3 : Palette.BG2));
        Render.outline(g, innerX, y, innerW, enableH, on ? accent : Palette.OUTLINE, 1f);
        Render.textCentered(g, on ? "ENABLED  -  tap to disable" : "DISABLED  -  tap to enable", innerX + innerW / 2f, y + 12, on ? Palette.BG0 : Palette.TEXT);
        y += enableH + 5;

        // bind button
        int bindH = 26;
        String bindText = capturingBind ? "Press a key..." : "Bind: " + Module.keyName(selected.getBindKey());
        Render.fill(g, innerX, y, innerX + innerW, y + bindH, Palette.BG2);
        Render.outline(g, innerX, y, innerW, bindH, Palette.OUTLINE, 1f);
        Render.textCentered(g, bindText, innerX + innerW / 2f, y + 8, Palette.TEXT);
        y += bindH + 8;

        Render.fill(g, innerX, y, innerX + innerW, y + 1, Palette.OUTLINE);
        y += 5;
        Render.text(g, "SETTINGS (" + selected.settings.size() + ")", innerX, y, Palette.TEXT_DIM);
        y += 12;
        settingsY = y;
        int viewTop = settingsY;
        int viewBottom = panelY + panelH - 6;
        int viewH = Math.max(10, viewBottom - viewTop);

        // measure total height
        int total = 0;
        for (Setting s : selected.settings) total += settingRowHeight(s) + 4;
        int maxScroll = Math.max(0, total - viewH);
        settingsScroll = Math.max(0, Math.min(maxScroll, settingsScroll));

        Render.fill(g, panelX + 2, viewTop - 2, panelX + panelW - 2, viewTop - 1, Palette.BG2);
        g.enableScissor(panelX + 1, viewTop, panelX + panelW - 1, viewBottom);
        int sy = viewTop - settingsScroll;
        for (int idx = 0; idx < selected.settings.size(); idx++) {
            Setting s = selected.settings.get(idx);
            int h = settingRowHeight(s);
            drawSetting(g, s, idx, innerX, sy, innerW, h, mouseX, mouseY, accent);
            sy += h + 4;
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int trackH = viewH - 4;
            int thumbH = Math.max(20, trackH * viewH / total);
            int thumbY = viewTop + 2 + (int) ((trackH - thumbH) * (settingsScroll / (float) maxScroll));
            Render.fill(g, panelX + panelW - 4, viewTop + 2, panelX + panelW - 1, viewBottom - 2, Palette.BG3);
            Render.fill(g, panelX + panelW - 4, thumbY, panelX + panelW - 1, thumbY + thumbH, accent);
        }
    }

    private static int settingRowHeight(Setting s) {
        return switch (s.type) {
            case FLOAT, INT -> 42;
            case BOOL, ENUM, COLOR, STRING -> 32;
        };
    }

    private void drawSetting(GuiGraphics g, Setting s, int idx, int x, int y, int w, int h, int mouseX, int mouseY, int accent) {
        boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        Render.fill(g, x, y, x + w, y + h, hover ? Palette.BG2 : Palette.BG1);
        Render.outline(g, x, y, w, h, Palette.alpha(Palette.OUTLINE, hover ? 255 : 140), 1f);

        switch (s.type) {
            case BOOL -> {
                Render.text(g, fit(s.name, w - 66), x + 8, y + 11, Palette.TEXT);
                int pillW = 44, pillH = 20, px = x + w - pillW - 6, py = y + 6;
                Render.fill(g, px, py, px + pillW, py + pillH, s.boolValue ? accent : Palette.BG3);
                Render.outline(g, px, py, pillW, pillH, s.boolValue ? accent : Palette.OUTLINE, 1f);
                int knob = 16, kx = s.boolValue ? px + pillW - knob - 2 : px + 2;
                Render.fill(g, kx, py + 2, kx + knob, py + pillH - 2, s.boolValue ? Palette.BG0 : Palette.TEXT_DIM);
            }
            case FLOAT, INT -> {
                Render.text(g, fit(s.name, w - 70), x + 8, y + 6, Palette.TEXT);
                Render.textRight(g, s.displayValue(), x + w - 8, y + 6, accent);
                float tx = x + 8, tw = w - 16, ty = y + 24, th = 12;
                Render.fill(g, tx, ty, tx + tw, ty + th, Palette.BG3);
                float t = s.type == Setting.Type.FLOAT ? s.normalized() : (s.max > s.min ? (s.intValue - s.min) / (s.max - s.min) : 0f);
                Render.fill(g, tx, ty, tx + tw * t, ty + th, Palette.alpha(accent, 200));
                Render.fill(g, tx + Math.max(0, tw * t - 3), ty - 3, tx + Math.min(tw, tw * t + 3), ty + th + 3, Palette.TEXT);
            }
            case ENUM -> {
                Render.text(g, fit(s.name, w - 100), x + 8, y + 11, Palette.TEXT);
                int bw = Math.max(72, Math.min(120, w / 2 - 6)), bx = x + w - bw - 6, by = y + 5, bh = 22;
                Render.fill(g, bx, by, bx + bw, by + bh, Palette.BG3);
                Render.outline(g, bx, by, bw, bh, Palette.OUTLINE, 1f);
                Render.textCentered(g, fit(s.displayValue(), bw - 12), bx + bw / 2f, by + 7, accent);
            }
            case COLOR -> {
                Render.text(g, fit(s.name, w - 92), x + 8, y + 11, Palette.TEXT);
                int bw = 78, bx = x + w - bw - 6, by = y + 5, bh = 22;
                Render.fill(g, bx, by, bx + bw, by + bh, Palette.opaque(s.colorValue));
                Render.outline(g, bx, by, bw, bh, Palette.TEXT, 1f);
                String hex = String.format("#%06X", s.colorValue & 0xFFFFFF);
                Render.textCentered(g, hex, bx + bw / 2f, by + 7, luminance(s.colorValue) > 140 ? Palette.BLACK : Palette.WHITE);
            }
            case STRING -> {
                Render.text(g, fit(s.name, w / 2 - 8), x + 8, y + 11, Palette.TEXT);
                int bw = w / 2 + 12, bx = x + w - bw - 6, by = y + 5, bh = 22;
                boolean editing = editingSetting == s;
                Render.fill(g, bx, by, bx + bw, by + bh, editing ? Palette.BG3 : Palette.BG2);
                Render.outline(g, bx, by, bw, bh, editing ? accent : Palette.OUTLINE, 1f);
                String text = s.stringValue == null ? "" : s.stringValue;
                if (text.isEmpty() && !editing) text = "(tap to type)";
                if (editing) text = text + "_";
                Render.text(g, fit(text, bw - 10), bx + 5, by + 7, s.stringValue.isEmpty() && !editing ? Palette.TEXT_DIM : Palette.TEXT);
            }
        }
    }

    private static int luminance(int argb) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        return (r * 299 + g * 587 + b * 114) / 1000;
    }

    private static List<String> wrap(String text, int maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) return lines;
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (Render.textWidth(candidate) > maxWidth && !line.isEmpty()) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (!line.isEmpty()) lines.add(line.toString());
        return lines;
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        computeLayout();
        double mx = event.x(), my = event.y();
        int accent = accent();
        pressZone = 0;
        pressDragged = false;
        draggingSlider = -1;
        pressModule = null;
        pressSetting = null;
        pressAction = 0;

        // done button
        int doneW = 64, doneX = width - doneW - 10, doneY = 6;
        if (mx >= doneX && mx <= doneX + doneW && my >= doneY && my <= doneY + 22) {
            onClose();
            return true;
        }
        // category tabs
        int tabY = TOP_BAR + PAD;
        int tabH = 46, tabW = sidebarW - 12;
        for (Category c : Category.values()) {
            if (mx >= 6 && mx <= 6 + tabW && my >= tabY && my <= tabY + tabH) {
                if (category != c) {
                    category = c;
                    listScroll = 0;
                    List<Module> list = modules.byCategory(c);
                    selected = list.isEmpty() ? null : list.get(0);
                    settingsScroll = 0;
                    editingSetting = null;
                    capturingBind = false;
                }
                return true;
            }
            tabY += tabH + 6;
        }

        if (mx < sidebarW) return true;

        // module list
        if (mx >= listX && mx <= listX + listW && my >= listY && my <= listY + listH) {
            int rowY = listY + ROW_GAP - listScroll;
            for (Module m : modules.byCategory(category)) {
                if (my >= rowY && my <= rowY + ROW_H) {
                    pressZone = 1;
                    pressX = mx;
                    pressY = my;
                    pressScroll = listScroll;
                    pressModule = m;
                    int pillX = listX + listW - ROW_GAP - 46 - 6;
                    pressTogglePill = mx >= pillX - 4;
                    return true;
                }
                rowY += ROW_H + ROW_GAP;
            }
            // empty area: drag to scroll
            pressZone = 1;
            pressX = mx;
            pressY = my;
            pressScroll = listScroll;
            pressModule = null;
            return true;
        }

        // settings panel
        if (mx >= panelX && mx <= panelX + panelW && my >= panelY && my <= panelY + panelH) {
            if (selected == null) return true;
            int innerX = panelX + 10;
            int innerW = panelW - 20;

            // header area: enable button & bind button geometry must match renderPanel
            int y = panelY + 9 + 14;
            y += wrap(selected.description, innerW).size() * 10 + 4;
            int enableH = 34;
            if (my >= y && my <= y + enableH && mx >= innerX && mx <= innerX + innerW) {
                pressZone = 2;
                pressAction = 1;
                pressX = mx;
                pressY = my;
                return true;
            }
            y += enableH + 5;
            int bindH = 26;
            if (my >= y && my <= y + bindH && mx >= innerX && mx <= innerX + innerW) {
                pressZone = 2;
                pressAction = 2;
                pressX = mx;
                pressY = my;
                return true;
            }
            y += bindH + 8 + 1 + 5 + 12;
            int viewTop = y;
            int viewBottom = panelY + panelH - 6;
            if (my >= viewTop && my <= viewBottom && mx >= innerX && mx <= innerX + innerW) {
                int sy = viewTop - settingsScroll;
                for (int idx = 0; idx < selected.settings.size(); idx++) {
                    Setting s = selected.settings.get(idx);
                    int h = settingRowHeight(s);
                    if (my >= sy && my <= sy + h) {
                        pressSetting = s;
                        pressX = mx;
                        pressY = my;
                        pressScroll = settingsScroll;
                        if (s.type == Setting.Type.FLOAT || s.type == Setting.Type.INT) {
                            draggingSlider = idx;
                            sliderX = innerX + 8;
                            sliderW = innerW - 16;
                            pressZone = 2;
                            applySlider(s, mx);
                        } else {
                            pressZone = 2;
                            pressAction = switch (s.type) {
                                case BOOL -> 3;
                                case ENUM -> 4;
                                case COLOR -> 5;
                                case STRING -> 6;
                                default -> 0;
                            };
                        }
                        return true;
                    }
                    sy += h + 4;
                }
            }
            pressZone = 2;
            pressX = mx;
            pressY = my;
            pressScroll = settingsScroll;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void applySlider(Setting s, double mx) {
        float t = (float) ((mx - sliderX) / Math.max(1f, sliderW));
        t = Math.max(0f, Math.min(1f, t));
        if (s.type == Setting.Type.FLOAT) {
            s.setFromNormalized(t);
        } else {
            s.intValue = Math.round(s.min + t * (s.max - s.min));
        }
        GrinchMod.get().config().scheduleSave();
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        double mx = event.x(), my = event.y();
        if (draggingSlider >= 0 && selected != null && draggingSlider < selected.settings.size()) {
            applySlider(selected.settings.get(draggingSlider), mx);
            return true;
        }
        if (pressZone != 0) {
            if (Math.abs(my - pressY) > 8) pressDragged = true;
            int delta = (int) (pressY - my);
            if (pressZone == 1) {
                listScroll = Math.max(0, pressScroll + delta);
            } else if (pressZone == 2) {
                settingsScroll = Math.max(0, pressScroll + delta);
            }
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingSlider >= 0) {
            draggingSlider = -1;
            pressZone = 0;
            return true;
        }
        if (pressZone != 0 && !pressDragged) {
            int zone = pressZone;
            int action = pressAction;
            Module module = pressModule;
            boolean pill = pressTogglePill;
            Setting setting = pressSetting;
            pressZone = 0;
            pressAction = 0;
            pressSetting = null;
            pressModule = null;
            if (zone == 1 && module != null) {
                if (pill) {
                    module.toggle();
                } else {
                    if (selected != module) settingsScroll = 0;
                    selected = module;
                    editingSetting = null;
                    capturingBind = false;
                }
                return true;
            }
            if (zone == 2 && selected != null) {
                editingSetting = null;
                if (action == 1) {
                    selected.toggle();
                } else if (action == 2) {
                    capturingBind = true;
                } else if (setting != null) {
                    handleSettingTap(setting, action);
                }
                GrinchMod.get().config().scheduleSave();
                return true;
            }
        }
        pressZone = 0;
        pressAction = 0;
        pressModule = null;
        pressSetting = null;
        return super.mouseReleased(event);
    }

    private void handleSettingTap(Setting s, int action) {
        switch (action) {
            case 3 -> s.boolValue = !s.boolValue;
            case 4 -> s.cycleEnum(1);
            case 5 -> {
                int idx = 0;
                for (int i = 0; i < COLOR_CYCLE.length; i++) {
                    if (COLOR_CYCLE[i] == (s.colorValue | 0xFF000000)) {
                        idx = (i + 1) % COLOR_CYCLE.length;
                        break;
                    }
                }
                s.colorValue = COLOR_CYCLE[idx];
            }
            case 6 -> {
                String old = s.stringValue == null ? "" : s.stringValue;
                editingSetting = s;
                s.stringValue = old;
            }
            default -> {
            }
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= listX && mouseX <= listX + listW && mouseY >= listY && mouseY <= listY + listH) {
            listScroll -= (int) Math.round(scrollY * 30);
            return true;
        }
        if (mouseX >= panelX && mouseX <= panelX + panelW && mouseY >= panelY && mouseY <= panelY + panelH) {
            settingsScroll -= (int) Math.round(scrollY * 30);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (capturingBind && selected != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                selected.setBindKey(0);
            } else {
                selected.setBindKey(key);
            }
            capturingBind = false;
            return true;
        }
        if (editingSetting != null) {
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                String v = editingSetting.stringValue == null ? "" : editingSetting.stringValue;
                if (!v.isEmpty()) editingSetting.stringValue = v.substring(0, v.length() - 1);
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
                editingSetting = null;
                GrinchMod.get().config().scheduleSave();
                return true;
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (editingSetting != null) {
            if (event.isAllowedChatCharacter()) {
                String v = editingSetting.stringValue == null ? "" : editingSetting.stringValue;
                if (v.length() < 128) editingSetting.stringValue = v + event.codepointAsString();
            }
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        return capturingBind || editingSetting != null || super.keyReleased(event);
    }
}
