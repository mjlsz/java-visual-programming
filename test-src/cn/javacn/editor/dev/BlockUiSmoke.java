package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockFactory;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.ui.BlockCanvas;
import cn.javacn.editor.ui.BlockPalette;
import cn.javacn.editor.ui.BlocksFrame;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 开发用积木界面冒烟测试。第一阶段先检查真实窗口启动、初始代码预览和截图。
 */
public final class BlockUiSmoke {

    private static final Path SCREEN_DIR = Path.of("build", "screens");

    private BlockUiSmoke() {
    }

    public static void main(String[] args) {
        try {
            run();
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }

    private static void run() throws Exception {
        Files.createDirectories(SCREEN_DIR);
        Robot robot = new Robot();
        BlocksFrame[] holder = new BlocksFrame[1];
        invokeAndWait(() -> {
            AppSettings settings = new AppSettings();
            settings.setLanguage("zh");
            settings.setDarkTheme(false);
            settings.setWindowBoundsValid(false);
            settings.setWindowMaximized(false);
            settings.setShowPalette(true);
            settings.setShowCode(true);
            settings.setShowOutput(true);
            settings.setPaletteWidth(280);
            settings.setCodeWidth(360);
            settings.setOutputHeight(220);
            settings.setLastFolder("");
            settings.setLastDirectory("");
            settings.clearRecent();
            settings.setEditorFontSize(15);
            settings.save();
            BlocksFrame frame = new BlocksFrame(settings);
            frame.setVisible(true);
            holder[0] = frame;
        });
        BlocksFrame frame = holder[0];
        activate(frame);
        Thread.sleep(1600);
        capture(robot, frame, "blocks-01-initial-zh.png");
        String title = frame.getTitle();
        assertTrue(title.contains("未命名积木程序") && title.contains("Java 图形化编程"), "窗口标题不正确：" + title);
        String code = frame.getCodeEditor().getText();
        assertTrue(code.contains("public class Main"), "代码预览缺少 Main 类");
        assertTrue(code.contains("你好，世界！"), "初始积木程序应打印中文问候");
        assertTrue(frame.getCanvas().getRoot().body.size() == 1, "初始程序应包含一个打印积木");
        System.out.println("Block UI initial smoke passed, title=" + title);
        disposeAll();
        System.exit(0);
    }

    private static void activate(BlocksFrame frame) throws Exception {
        invokeAndWait(() -> {
            frame.setAlwaysOnTop(true);
            frame.toFront();
            frame.requestFocus();
        });
    }

    private static void capture(Robot robot, Window window, String name) throws Exception {
        invokeAndWait(() -> {
            window.setAlwaysOnTop(true);
            window.toFront();
        });
        Thread.sleep(400);
        BufferedImage image = robot.createScreenCapture(window.getBounds());
        File target = SCREEN_DIR.resolve(name).toFile();
        javax.imageio.ImageIO.write(image, "png", target);
        System.out.println("screenshot " + target + " " + image.getWidth() + "x" + image.getHeight());
    }

    private static void disposeAll() throws Exception {
        invokeAndWait(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
        });
    }

    private static Object getField(Object target, String name) throws Exception {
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
        throw new NoSuchFieldException(name);
    }

    private static void invokeAndWait(Runnable runnable) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            runnable.run();
            return;
        }
        SwingUtilities.invokeAndWait(runnable);
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
