package cn.javacn.editor.dev;

import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.ui.BlocksFrame;

import javax.swing.SwingUtilities;
import java.awt.event.WindowEvent;

/**
 * 检查未修改程序时关闭窗口是否会正常退出。
 */
public final class BlockCloseProbe {

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AppSettings settings = new AppSettings();
            settings.setLanguage("zh");
            settings.setDarkTheme(false);
            settings.setWindowBoundsValid(false);
            settings.setShowPalette(true);
            settings.setShowCode(true);
            settings.setShowOutput(true);
            settings.save();
            BlocksFrame frame = new BlocksFrame(settings);
            frame.setVisible(true);
        });
        Thread.sleep(1500);
        System.out.println("CLEAN_CLOSE_DISPATCH");
        System.out.flush();
        SwingUtilities.invokeAndWait(() -> {
            for (java.awt.Window window : java.awt.Window.getWindows()) {
                if (window instanceof BlocksFrame frame) {
                    frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING));
                }
            }
        });
        Thread.sleep(3000);
        System.out.println("STILL_ALIVE_AFTER_CLOSE");
        System.out.flush();
        System.exit(2);
    }
}
