package cn.javacn.editor.dev;

import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.core.AppInfo;
import cn.javacn.editor.i18n.I18n;
import cn.javacn.editor.ui.BlocksFrame;

import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * 验证“关于”对话框显示作者小雨与 QQ。
 */
public final class BlockAuthorProbe {

    public static void main(String[] args) {
        try {
            run();
            System.out.println("author about probe passed");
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
        SwingUtilities.invokeLater(() -> {
            try {
                Method method = BlocksFrame.class.getDeclaredMethod("showAbout");
                method.setAccessible(true);
                method.invoke(frame);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        JDialog dialog = null;
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline && dialog == null) {
            for (Window window : Window.getWindows()) {
                if (window instanceof JDialog candidate && candidate.isShowing()) {
                    dialog = candidate;
                    break;
                }
            }
            Thread.sleep(100);
        }
        if (dialog == null) {
            throw new AssertionError("about dialog did not appear");
        }
        List<String> labels = new ArrayList<>();
        JDialog finalDialog = dialog;
        SwingUtilities.invokeAndWait(() -> collectLabels(finalDialog.getContentPane(), labels));
        String text = String.join("\n", labels);
        if (!text.contains("小雨") || !text.contains("1472477891") || !text.contains("GPL-3.0")
                || !text.contains(AppInfo.VERSION)) {
            throw new AssertionError("about dialog should show author, QQ, GPL-3.0 and version, labels: " + labels);
        }
        System.out.println("about author: " + I18n.t("blocks.about.author"));
        SwingUtilities.invokeAndWait(finalDialog::dispose);
        Thread.sleep(200);
        SwingUtilities.invokeAndWait(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
        });
    }

    private static void collectLabels(Component component, List<String> labels) {
        if (component instanceof JLabel label && label.getText() != null && !label.getText().isBlank()) {
            labels.add(label.getText());
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                collectLabels(child, labels);
            }
        }
    }
}
