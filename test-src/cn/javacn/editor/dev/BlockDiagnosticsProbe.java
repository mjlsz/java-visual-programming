package cn.javacn.editor.dev;

import cn.javacn.editor.core.AppInfo;
import cn.javacn.editor.core.AppLog;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.i18n.I18n;
import cn.javacn.editor.ui.BlocksFrame;

import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.datatransfer.DataFlavor;

/**
 * 验证“帮助”菜单中的日志与诊断入口，以及复制诊断信息写入剪贴板的内容。
 */
public final class BlockDiagnosticsProbe {

    public static void main(String[] args) {
        try {
            run();
            System.out.println("diagnostics UI probe passed");
            System.exit(0);
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }

    private static void run() throws Exception {
        BlocksFrame[] holder = new BlocksFrame[1];
        SwingUtilities.invokeAndWait(() -> {
            AppSettings settings = new AppSettings();
            settings.setLanguage("zh");
            settings.setDarkTheme(false);
            settings.setWindowBoundsValid(false);
            settings.save();
            BlocksFrame frame = new BlocksFrame(settings);
            frame.setVisible(true);
            holder[0] = frame;
        });
        BlocksFrame frame = holder[0];
        Thread.sleep(1200);
        JMenuItem openLogs = findMenuItem(frame.getJMenuBar(), I18n.t("blocks.menu.help.openLogs"));
        JMenuItem copyDiagnostics = findMenuItem(frame.getJMenuBar(), I18n.t("blocks.menu.help.copyDiagnostics"));
        if (openLogs == null || copyDiagnostics == null) {
            throw new AssertionError("Help menu should contain log and diagnostics actions");
        }
        SwingUtilities.invokeAndWait(() -> copyDiagnostics.doClick(0));
        String clipboard = readClipboard();
        if (!clipboard.contains(AppInfo.VERSION) || !clipboard.contains("Log file:")
                || !clipboard.contains(AppLog.file().toString())) {
            throw new AssertionError("diagnostics clipboard content is incomplete: " + clipboard);
        }
        SwingUtilities.invokeAndWait(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
        });
    }

    private static String readClipboard() throws Exception {
        String[] value = new String[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                value[0] = (String) Toolkit.getDefaultToolkit().getSystemClipboard()
                        .getData(DataFlavor.stringFlavor);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        return value[0] == null ? "" : value[0];
    }

    private static JMenuItem findMenuItem(JMenuBar menuBar, String text) {
        if (menuBar == null) {
            return null;
        }
        for (int i = 0; i < menuBar.getMenuCount(); i++) {
            JMenuItem found = findMenuItem(menuBar.getMenu(i), text);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static JMenuItem findMenuItem(JMenu menu, String text) {
        if (menu == null) {
            return null;
        }
        for (Component component : menu.getMenuComponents()) {
            if (!(component instanceof JMenuItem item)) {
                continue;
            }
            if (text.equals(item.getText())) {
                return item;
            }
            if (item instanceof JMenu submenu) {
                JMenuItem found = findMenuItem(submenu, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
