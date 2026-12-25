package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.ui.BlocksFrame;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Point;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.lang.reflect.Field;
import java.util.List;

/**
 * 验证双击积木面板中的语句积木会追加到主程序末尾。
 */
public final class BlockDoubleClickProbe {

    public static void main(String[] args) {
        try {
            run();
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }

    private static void run() throws Exception {
        Robot robot = new Robot();
        robot.setAutoDelay(30);
        BlocksFrame[] holder = new BlocksFrame[1];
        SwingUtilities.invokeAndWait(() -> {
            AppSettings settings = new AppSettings();
            settings.setLanguage("zh");
            settings.setDarkTheme(false);
            settings.setWindowBoundsValid(false);
            settings.setShowPalette(true);
            settings.setShowCode(true);
            settings.setShowOutput(true);
            settings.setPaletteWidth(300);
            settings.setCodeWidth(380);
            settings.setOutputHeight(200);
            settings.save();
            BlocksFrame created = new BlocksFrame(settings);
            created.setVisible(true);
            holder[0] = created;
        });
        BlocksFrame frame = holder[0];
        Thread.sleep(1400);
        SwingUtilities.invokeAndWait(() -> {
            frame.setAlwaysOnTop(true);
            frame.toFront();
        });
        Object palette = field(frame, "palette");
        @SuppressWarnings("unchecked")
        List<Component> items = (List<Component>) (List<?>) field(palette, "items");
        Component printItem = null;
        for (Component item : items) {
            if (field(item, "type") == BlockType.PRINT) {
                printItem = item;
                break;
            }
        }
        if (printItem == null) {
            throw new IllegalStateException("palette print item not found");
        }
        Point[] center = new Point[1];
        Component finalPrintItem = printItem;
        SwingUtilities.invokeAndWait(() -> {
            Point origin = finalPrintItem.getLocationOnScreen();
            center[0] = new Point(origin.x + finalPrintItem.getWidth() / 2,
                    origin.y + finalPrintItem.getHeight() / 2);
        });
        robot.mouseMove(center[0].x, center[0].y);
        for (int i = 0; i < 2; i++) {
            robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
            Thread.sleep(80);
        }
        Thread.sleep(700);
        if (frame.getCanvas().getRoot().body.size() != 2
                || frame.getCanvas().getRoot().body.get(1).type != BlockType.PRINT) {
            throw new AssertionError("double-click should append a print block to main program");
        }
        System.out.println("double-click palette append passed");
        SwingUtilities.invokeAndWait(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
        });
        System.exit(0);
    }

    private static Object field(Object target, String name) {
        try {
            Class<?> type = target.getClass();
            while (type != null) {
                try {
                    Field field = type.getDeclaredField(name);
                    field.setAccessible(true);
                    return field.get(target);
                } catch (NoSuchFieldException e) {
                    type = type.getSuperclass();
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        throw new IllegalStateException("field not found: " + name);
    }
}
