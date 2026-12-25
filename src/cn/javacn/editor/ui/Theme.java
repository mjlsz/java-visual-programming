package cn.javacn.editor.ui;

import java.awt.Color;

/**
 * 编辑器配色方案。所有界面颜色集中在这里，方便统一换肤。
 */
public final class Theme {

    public final boolean dark;

    public final Color window;
    public final Color toolbar;
    public final Color surface;
    public final Color sidebar;
    public final Color panelHeader;
    public final Color border;
    public final Color borderStrong;
    public final Color text;
    public final Color textSecondary;
    public final Color muted;
    public final Color accent;
    public final Color accentHover;
    public final Color accentPressed;
    public final Color accentSoft;
    public final Color onAccent;
    public final Color hover;
    public final Color pressed;

    public final Color editorBg;
    public final Color editorFg;
    public final Color editorLine;
    public final Color editorGutterBg;
    public final Color editorGutterFg;
    public final Color editorGutterCurrent;
    public final Color selection;
    public final Color caret;
    public final Color bracketBg;

    public final Color error;
    public final Color errorBg;
    public final Color warning;
    public final Color warningBg;
    public final Color success;
    public final Color successBg;
    public final Color info;

    public final Color consoleBg;
    public final Color consoleFg;
    public final Color consoleInfo;

    public final Color tabStripBg;
    public final Color tabActiveBg;
    public final Color tabInactiveHover;
    public final Color scrollThumb;
    public final Color scrollTrack;

    public final Color syntaxKeyword;
    public final Color syntaxType;
    public final Color syntaxMethod;
    public final Color syntaxString;
    public final Color syntaxNumber;
    public final Color syntaxComment;
    public final Color syntaxAnnotation;
    public final Color syntaxConstant;

    public final Color welcomeStart;
    public final Color welcomeEnd;

    private Theme(boolean dark, Palette p) {
        this.dark = dark;
        this.window = p.window;
        this.toolbar = p.toolbar;
        this.surface = p.surface;
        this.sidebar = p.sidebar;
        this.panelHeader = p.panelHeader;
        this.border = p.border;
        this.borderStrong = p.borderStrong;
        this.text = p.text;
        this.textSecondary = p.textSecondary;
        this.muted = p.muted;
        this.accent = p.accent;
        this.accentHover = p.accentHover;
        this.accentPressed = p.accentPressed;
        this.accentSoft = p.accentSoft;
        this.onAccent = p.onAccent;
        this.hover = p.hover;
        this.pressed = p.pressed;
        this.editorBg = p.editorBg;
        this.editorFg = p.editorFg;
        this.editorLine = p.editorLine;
        this.editorGutterBg = p.editorGutterBg;
        this.editorGutterFg = p.editorGutterFg;
        this.editorGutterCurrent = p.editorGutterCurrent;
        this.selection = p.selection;
        this.caret = p.caret;
        this.bracketBg = p.bracketBg;
        this.error = p.error;
        this.errorBg = p.errorBg;
        this.warning = p.warning;
        this.warningBg = p.warningBg;
        this.success = p.success;
        this.successBg = p.successBg;
        this.info = p.info;
        this.consoleBg = p.consoleBg;
        this.consoleFg = p.consoleFg;
        this.consoleInfo = p.consoleInfo;
        this.tabStripBg = p.tabStripBg;
        this.tabActiveBg = p.tabActiveBg;
        this.tabInactiveHover = p.tabInactiveHover;
        this.scrollThumb = p.scrollThumb;
        this.scrollTrack = p.scrollTrack;
        this.syntaxKeyword = p.syntaxKeyword;
        this.syntaxType = p.syntaxType;
        this.syntaxMethod = p.syntaxMethod;
        this.syntaxString = p.syntaxString;
        this.syntaxNumber = p.syntaxNumber;
        this.syntaxComment = p.syntaxComment;
        this.syntaxAnnotation = p.syntaxAnnotation;
        this.syntaxConstant = p.syntaxConstant;
        this.welcomeStart = p.welcomeStart;
        this.welcomeEnd = p.welcomeEnd;
    }

    public static Theme light() {
        return new Theme(false, new Palette());
    }

    public static Theme dark() {
        return new Theme(true, new Palette() {{
            window = c(0x0B1220);
            toolbar = c(0x0F172A);
            surface = c(0x111827);
            sidebar = c(0x0D1424);
            panelHeader = c(0x0F172A);
            border = c(0x243044);
            borderStrong = c(0x334155);
            text = c(0xE5E7EB);
            textSecondary = c(0x94A3B8);
            muted = c(0x64748B);
            accent = c(0x3B82F6);
            accentHover = c(0x60A5FA);
            accentPressed = c(0x2563EB);
            accentSoft = c(0x1E3A5F);
            onAccent = c(0xFFFFFF);
            hover = c(0x1B2638);
            pressed = c(0x28364D);
            editorBg = c(0x0F172A);
            editorFg = c(0xE2E8F0);
            editorLine = c(0x15243B);
            editorGutterBg = c(0x0B1220);
            editorGutterFg = c(0x475569);
            editorGutterCurrent = c(0x93C5FD);
            selection = c(0x264F78);
            caret = c(0x93C5FD);
            bracketBg = c(0x1E3A5F);
            error = c(0xF87171);
            errorBg = c(0x2A1416);
            warning = c(0xFBBF24);
            warningBg = c(0x2A2110);
            success = c(0x4ADE80);
            successBg = c(0x11281B);
            info = c(0x60A5FA);
            consoleBg = c(0x0A1120);
            consoleFg = c(0xDCE3EE);
            consoleInfo = c(0x7C8DA6);
            tabStripBg = c(0x0B1220);
            tabActiveBg = c(0x0F172A);
            tabInactiveHover = c(0x162033);
            scrollThumb = c(0x2C3B52);
            scrollTrack = c(0x0B1220);
            syntaxKeyword = c(0xC084FC);
            syntaxType = c(0x5EEAD4);
            syntaxMethod = c(0x93C5FD);
            syntaxString = c(0x86EFAC);
            syntaxNumber = c(0xFDBA74);
            syntaxComment = c(0x64748B);
            syntaxAnnotation = c(0xFBBF24);
            syntaxConstant = c(0xFB923C);
            welcomeStart = c(0x0F1B30);
            welcomeEnd = c(0x0B1220);
        }});
    }

    /**
     * 可修改的调色板，浅色为默认值，深色只覆盖需要变化的颜色。
     */
    private static class Palette {
        Color window = c(0xF3F5F9);
        Color toolbar = c(0xFFFFFF);
        Color surface = c(0xFFFFFF);
        Color sidebar = c(0xF8FAFC);
        Color panelHeader = c(0xFFFFFF);
        Color border = c(0xE2E8F0);
        Color borderStrong = c(0xCBD5E1);
        Color text = c(0x1E293B);
        Color textSecondary = c(0x64748B);
        Color muted = c(0x94A3B8);
        Color accent = c(0x2563EB);
        Color accentHover = c(0x1D4ED8);
        Color accentPressed = c(0x1E40AF);
        Color accentSoft = c(0xEAF2FF);
        Color onAccent = c(0xFFFFFF);
        Color hover = c(0xF1F5F9);
        Color pressed = c(0xE2E8F0);
        Color editorBg = c(0xFFFFFF);
        Color editorFg = c(0x1E293B);
        Color editorLine = c(0xF3F7FF);
        Color editorGutterBg = c(0xF8FAFC);
        Color editorGutterFg = c(0xA3B0C2);
        Color editorGutterCurrent = c(0x2563EB);
        Color selection = c(0xCFE0FF);
        Color caret = c(0x1D4ED8);
        Color bracketBg = c(0xE0ECFF);
        Color error = c(0xDC2626);
        Color errorBg = c(0xFEF2F2);
        Color warning = c(0xD97706);
        Color warningBg = c(0xFFF7E6);
        Color success = c(0x15803D);
        Color successBg = c(0xECFDF3);
        Color info = c(0x2563EB);
        Color consoleBg = c(0xFFFFFF);
        Color consoleFg = c(0x1E293B);
        Color consoleInfo = c(0x64748B);
        Color tabStripBg = c(0xF3F5F9);
        Color tabActiveBg = c(0xFFFFFF);
        Color tabInactiveHover = c(0xE8EEF6);
        Color scrollThumb = c(0xC7D2E2);
        Color scrollTrack = c(0xF1F5F9);
        Color syntaxKeyword = c(0x6D28D9);
        Color syntaxType = c(0x0F766E);
        Color syntaxMethod = c(0x1D4ED8);
        Color syntaxString = c(0x15803D);
        Color syntaxNumber = c(0xB45309);
        Color syntaxComment = c(0x7C8A9D);
        Color syntaxAnnotation = c(0xB45309);
        Color syntaxConstant = c(0xC2410C);
        Color welcomeStart = c(0xF7FAFF);
        Color welcomeEnd = c(0xEAF2FF);
    }

    private static Color c(int rgb) {
        return new Color(rgb);
    }
}
