package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.i18n.I18n;
import cn.javacn.editor.ui.BlocksFrame;

import javax.swing.SwingUtilities;
import java.awt.Robot;
import java.io.File;
import java.lang.reflect.Method;

/**
 * 英文冷启动、英文示例程序和窄窗口检查。
 */
public final class BlockEnglishColdProbe {

    private static BlocksFrame frame;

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
        BlocksFrame[] holder = new BlocksFrame[1];
        SwingUtilities.invokeAndWait(() -> {
            AppSettings settings = new AppSettings();
            settings.setLanguage("en");
            settings.setDarkTheme(false);
            settings.setWindowBoundsValid(false);
            settings.setShowPalette(true);
            settings.setShowCode(true);
            settings.setShowOutput(true);
            settings.setPaletteWidth(280);
            settings.setCodeWidth(360);
            settings.setOutputHeight(200);
            settings.save();
            BlocksFrame created = new BlocksFrame(settings);
            created.setVisible(true);
            holder[0] = created;
        });
        frame = holder[0];
        Thread.sleep(1400);
        assertTrue(I18n.getLanguage() == I18n.Language.EN, "冷启动语言应为英文");
        assertTrue(frame.getTitle().equals("Untitled Block Program - Java Visual Programming"),
                "英文冷启动标题不正确：" + frame.getTitle());
        assertTrue("File".equals(frame.getJMenuBar().getMenu(0).getText()), "英文菜单不正确");
        assertTrue(frame.getCanvas().getRoot().body.get(0).input("value").field("value").equals("Hello, world!"),
                "英文初始程序应为 Hello, world!");
        capture(robot, "blocks-10-english-cold.png");

        SwingUtilities.invokeAndWait(() -> {
            try {
                Method method = BlocksFrame.class.getDeclaredMethod("openSampleProgram");
                method.setAccessible(true);
                method.invoke(frame);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(700);
        Block root = frame.getCanvas().getRoot();
        assertTrue(root.body.size() == 5, "英文示例程序应有 5 个顶层积木");
        assertTrue("What is your name?".equals(root.body.get(0).field("prompt")), "英文示例提示语应为英文");
        capture(robot, "blocks-11-english-sample.png");

        // 最小窗口宽度检查
        SwingUtilities.invokeAndWait(() -> {
            frame.setSize(1180, 680);
            frame.validate();
        });
        Thread.sleep(800);
        capture(robot, "blocks-12-english-narrow.png");
        System.out.println("english cold probe passed");
        SwingUtilities.invokeAndWait(() -> {
            for (java.awt.Window window : java.awt.Window.getWindows()) {
                window.dispose();
            }
        });
        System.exit(0);
    }

    private static void capture(Robot robot, String name) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            frame.setAlwaysOnTop(true);
            frame.toFront();
        });
        Thread.sleep(400);
        File target = new File("build/screens/" + name);
        javax.imageio.ImageIO.write(robot.createScreenCapture(frame.getBounds()), "png", target);
        System.out.println("screenshot " + target);
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
