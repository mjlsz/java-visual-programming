package cn.javacn.editor.dev;

import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;

/**
 * 从外部进程驱动已打包应用的辅助工具：截图、点击窗口、按 F5 并再次截图。
 */
public final class ExternalUiHelper {

    public static void main(String[] args) throws Exception {
        if (args.length < 6 || ("run".equals(args[0]) && args.length < 7)) {
            System.err.println("usage: capture|run x y w h before.png [after.png]");
            System.exit(2);
        }
        String mode = args[0];
        int x = Integer.parseInt(args[1]);
        int y = Integer.parseInt(args[2]);
        int w = Integer.parseInt(args[3]);
        int h = Integer.parseInt(args[4]);
        Rectangle bounds = new Rectangle(x, y, w, h);
        Robot robot = new Robot();
        robot.setAutoDelay(30);
        save(robot.createScreenCapture(bounds), args[5]);
        if ("run".equals(mode)) {
            robot.mouseMove(x + w / 2, y + h / 2);
            robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
            Thread.sleep(500);
            robot.keyPress(KeyEvent.VK_F5);
            robot.keyRelease(KeyEvent.VK_F5);
            Thread.sleep(5000);
            save(robot.createScreenCapture(bounds), args[6]);
        }
        System.exit(0);
    }

    private static void save(java.awt.image.BufferedImage image, String name) throws Exception {
        File file = new File(name);
        javax.imageio.ImageIO.write(image, "png", file);
        System.out.println("saved " + file);
    }
}
