package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.BlockFactory;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.ui.BlocksFrame;

import javax.swing.JDialog;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.lang.reflect.Method;

/**
 * 验证程序有未保存修改时点击窗口关闭按钮会弹出保存确认，而不是毫无反应。
 */
public final class BlockDirtyCloseProbe {

    private static BlocksFrame frame;

    public static void main(String[] args) {
        try {
            run();
            System.out.println("dirty close probe passed");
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
            settings.setShowPalette(true);
            settings.setShowCode(true);
            settings.setShowOutput(true);
            settings.save();
            BlocksFrame created = new BlocksFrame(settings);
            created.setVisible(true);
            holder[0] = created;
        });
        frame = holder[0];
        Thread.sleep(1400);
        SwingUtilities.invokeAndWait(() -> {
            frame.getCanvas().setRoot(BlockFactory.newSampleProgram());
            try {
                Method changed = BlocksFrame.class.getDeclaredMethod("onBlocksChanged");
                changed.setAccessible(true);
                changed.invoke(frame);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        if (!frame.getTitle().startsWith("● ")) {
            throw new AssertionError("program should be dirty before close: " + frame.getTitle());
        }
        SwingUtilities.invokeLater(() -> frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING)));
        JDialog dialog = null;
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline && dialog == null) {
            for (Window window : Window.getWindows()) {
                if (window instanceof JDialog candidate && candidate.isShowing()) {
                    dialog = candidate;
                    break;
                }
            }
            Thread.sleep(80);
        }
        if (dialog == null) {
            throw new AssertionError("closing a dirty program did not show the save confirmation dialog");
        }
        System.out.println("save prompt shown: " + dialog.getTitle());
        JDialog toClose = dialog;
        SwingUtilities.invokeAndWait(() -> {
            toClose.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            toClose.dispose();
        });
        Thread.sleep(700);
        if (!frame.isVisible() || !frame.isDisplayable()) {
            throw new AssertionError("cancelling the save prompt should keep the window open");
        }
        SwingUtilities.invokeAndWait(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
        });
    }
}
