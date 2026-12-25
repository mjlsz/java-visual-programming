package cn.javacn.editor.ui;

import cn.javacn.editor.i18n.I18n;

import javax.swing.*;
import javax.swing.plaf.FontUIResource;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

/**
 * 界面字体、绘图与通用小工具。
 */
public final class Ui {

    public static final String UI_FONT_FAMILY = pickFamily(
            "Microsoft YaHei UI", "Microsoft YaHei", "PingFang SC", "Noto Sans CJK SC", "SimHei", Font.SANS_SERIF);

    public static final String EDITOR_FONT_FAMILY = pickFamily(
            "JetBrains Mono", "Cascadia Mono", "Cascadia Code", "Consolas", "Sarasa Mono SC", Font.MONOSPACED);

    public static final int UI_SIZE = 13;

    private Ui() {
    }

    private static String pickFamily(String... names) {
        try {
            List<String> available = new ArrayList<>();
            for (String name : GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()) {
                available.add(name);
            }
            for (String name : names) {
                if (available.contains(name)) {
                    return name;
                }
            }
        } catch (Throwable ignored) {
            // 字体环境异常时退回逻辑字体
        }
        return Font.SANS_SERIF;
    }

    public static Font uiFont(int style, float size) {
        return new Font(UI_FONT_FAMILY, style, Math.round(size));
    }

    public static Font uiFont(int style) {
        return uiFont(style, UI_SIZE);
    }

    public static Font editorFont(int style, float size) {
        return new Font(EDITOR_FONT_FAMILY, style, Math.round(size));
    }

    public static Color alpha(Color color, int a) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), a);
    }

    public static Color alpha(Color color, float ratio) {
        return alpha(color, Math.round(255 * ratio));
    }

    public static Color mix(Color a, Color b, float ratio) {
        float r = Math.max(0f, Math.min(1f, ratio));
        return new Color(
                Math.round(a.getRed() * (1 - r) + b.getRed() * r),
                Math.round(a.getGreen() * (1 - r) + b.getGreen() * r),
                Math.round(a.getBlue() * (1 - r) + b.getBlue() * r));
    }

    public static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        return g2;
    }

    public static void fillRound(Graphics2D g2, double x, double y, double w, double h, double radius, Color color) {
        g2.setColor(color);
        g2.fill(new RoundRectangle2D.Double(x, y, w, h, radius, radius));
    }

    /**
     * 设置全局 Swing 字体。系统文件选择器、确认框等原生组件的文案由 JDK 根据当前 Locale 本地化。
     */
    public static void installGlobalFonts() {
        FontUIResource font = new FontUIResource(uiFont(Font.PLAIN, UI_SIZE));
        UIManager.put("defaultFont", font);
        String[] keys = {
                "Label.font", "Button.font", "ToggleButton.font", "RadioButton.font", "CheckBox.font",
                "ComboBox.font", "List.font", "Menu.font", "MenuItem.font", "MenuBar.font", "PopupMenu.font",
                "Table.font", "TableHeader.font", "TextArea.font", "TextField.font", "PasswordField.font",
                "TextPane.font", "EditorPane.font", "FormattedTextField.font", "Spinner.font", "TabbedPane.font",
                "TitledBorder.font", "Tree.font", "ToolTip.font", "OptionPane.messageFont", "OptionPane.buttonFont",
                "ToolBar.font", "CheckBoxMenuItem.font", "RadioButtonMenuItem.font", "InternalFrame.titleFont",
                "FileChooser.font"
        };
        for (String key : keys) {
            UIManager.put(key, font);
        }
    }

    /**
     * 去掉系统默认的粗体菜单结构，给自绘组件提供一致的基础。
     */
    public static void applyUiDefaults(Theme theme) {
        UIManager.put("ToolTip.background", theme.dark ? theme.surface : new Color(0x1E293B));
        UIManager.put("ToolTip.foreground", theme.dark ? theme.text : Color.WHITE);
        UIManager.put("ToolTip.font", new FontUIResource(uiFont(Font.PLAIN, 12)));
        UIManager.put("ToolTip.border", BorderFactory.createEmptyBorder(6, 9, 6, 9));
    }

    public static BufferedImage toBufferedImage(Image image) {
        if (image instanceof BufferedImage) {
            return (BufferedImage) image;
        }
        int w = Math.max(1, image.getWidth(null));
        int h = Math.max(1, image.getHeight(null));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = out.createGraphics();
        g2.drawImage(image, 0, 0, null);
        g2.dispose();
        return out;
    }

    /**
     * 让系统文件选择器也使用中文资源包。某些外观实现会忽略 UIManager 的文字设置。
     */
    public static JFileChooser fileChooser(Theme theme, java.io.File directory, String title) {
        JFileChooser chooser = new JFileChooser();
        chooser.setLocale(I18n.locale());
        chooser.setDialogTitle(title);
        if (directory != null && directory.isDirectory()) {
            chooser.setCurrentDirectory(directory);
        }
        chooser.setFont(uiFont(Font.PLAIN, UI_SIZE));
        chooser.updateUI();
        return chooser;
    }

    /**
     * 在系统文件管理器中打开目录。优先使用 Desktop API，失败时按平台回退。
     */
    public static void openDirectory(Path directory) throws IOException {
        if (directory == null) {
            throw new IOException("directory is null");
        }
        Path normalized = directory.toAbsolutePath().normalize();
        Files.createDirectories(normalized);
        if (Desktop.isDesktopSupported()) {
            Desktop desktop = Desktop.getDesktop();
            if (desktop.isSupported(Desktop.Action.OPEN)) {
                desktop.open(normalized.toFile());
                return;
            }
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String[] command;
        if (os.contains("win")) {
            command = new String[]{"explorer.exe", normalized.toString()};
        } else if (os.contains("mac")) {
            command = new String[]{"open", normalized.toString()};
        } else {
            command = new String[]{"xdg-open", normalized.toString()};
        }
        new ProcessBuilder(command).start();
    }

    public static void paintEmptyState(Graphics2D g2, Rectangle bounds, Color dotColor, Color textColor, String text) {
        g2.setFont(uiFont(Font.PLAIN, 12));
        FontMetrics fm = g2.getFontMetrics();
        int tw = fm.stringWidth(text);
        int total = tw + 16;
        int x = bounds.x + (bounds.width - total) / 2;
        int y = bounds.y + bounds.height / 2;
        g2.setColor(dotColor);
        g2.fillOval(x, y - 4, 8, 8);
        g2.setColor(textColor);
        g2.drawString(text, x + 16, y + fm.getAscent() / 2 - 2);
    }

    /**
     * 给滚动面板更换扁平滚动条，并统一尺寸与滚动步长。
     */
    public static void styleScrollBars(JScrollPane scrollPane, Theme theme) {
        JScrollBar vertical = scrollPane.getVerticalScrollBar();
        vertical.setUI(new FlatScrollBarUI(theme));
        vertical.setPreferredSize(new Dimension(11, 0));
        vertical.setUnitIncrement(18);
        vertical.setOpaque(false);
        JScrollBar horizontal = scrollPane.getHorizontalScrollBar();
        horizontal.setUI(new FlatScrollBarUI(theme));
        horizontal.setPreferredSize(new Dimension(0, 11));
        horizontal.setUnitIncrement(18);
        horizontal.setOpaque(false);
        scrollPane.setCorner(ScrollPaneConstants.LOWER_RIGHT_CORNER, null);
    }

    /**
     * 递归把组件字体统一成界面字体（不覆盖编辑器区域自行设置的字体）。
     */
    public static void applyFontRecursively(Component component) {
        if (component == null) {
            return;
        }
        if (component instanceof JMenuBar || component instanceof JPopupMenu) {
            return;
        }
        Font font = component.getFont();
        if (font != null && !(component instanceof javax.swing.text.JTextComponent)) {
            component.setFont(uiFont(font.getStyle(), UI_SIZE));
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                applyFontRecursively(child);
            }
        }
    }

    /**
     * 按钮类组件的默认配置。
     */
    public static void prepButton(AbstractButton button, Theme theme) {
        button.setFont(uiFont(Font.PLAIN, UI_SIZE));
        button.setFocusPainted(false);
        button.setBackground(theme.surface);
        button.setForeground(theme.text);
    }

    public static void setFontDeep(Container root, Font font) {
        for (Component c : root.getComponents()) {
            if (c instanceof Container) {
                setFontDeep((Container) c, font);
            }
            if (c.getFont() != null) {
                c.setFont(font);
            }
        }
    }

    /**
     * 读取打包在程序里的应用图标。
     */
    public static BufferedImage loadAppImage() {
        try (InputStream in = Ui.class.getResourceAsStream("/icons/app.png")) {
            if (in == null) {
                return null;
            }
            return ImageIO.read(in);
        } catch (IOException e) {
            return null;
        }
    }

    public static ImageIcon loadAppIcon(int size) {
        BufferedImage source = loadAppImage();
        if (source == null) {
            return null;
        }
        BufferedImage scaled = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = scaled.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.drawImage(source, 0, 0, size, size, null);
        g2.dispose();
        return new ImageIcon(scaled);
    }
}
