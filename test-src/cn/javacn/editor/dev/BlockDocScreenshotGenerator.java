package cn.javacn.editor.dev;

import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.ui.BlocksFrame;

import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 生成 README 使用的无外部叠加层截图（直接绘制窗口 Swing 内容）。
 */
public final class BlockDocScreenshotGenerator {

    public static void main(String[] args) {
        try {
            Files.createDirectories(Path.of("screenshots"));
            generate("zh", false, "screenshots/zh-sample.png", "screenshots/zh-code.png");
            generate("en", false, "screenshots/en-sample.png", "screenshots/en-code.png");
            generate("zh", true, "screenshots/zh-dark.png", null);
            System.out.println("doc screenshots generated");
            System.exit(0);
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }

    private static void generate(String language, boolean dark, String file, String codeFile) throws Exception {
        BlocksFrame[] holder = new BlocksFrame[1];
        SwingUtilities.invokeAndWait(() -> {
            AppSettings settings = new AppSettings();
            settings.setLanguage(language);
            settings.setDarkTheme(dark);
            settings.setWindowBoundsValid(false);
            settings.setWindowMaximized(false);
            settings.setShowPalette(true);
            settings.setShowCode(true);
            settings.setShowOutput(true);
            settings.setPaletteWidth(300);
            settings.setCodeWidth(380);
            settings.setOutputHeight(208);
            settings.save();
            BlocksFrame frame = new BlocksFrame(settings);
            frame.setVisible(true);
            holder[0] = frame;
        });
        BlocksFrame frame = holder[0];
        Thread.sleep(1400);
        SwingUtilities.invokeAndWait(() -> {
            try {
                Method method = BlocksFrame.class.getDeclaredMethod("openSampleProgram");
                method.setAccessible(true);
                method.invoke(frame);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(1000);
        capture(frame, file);
        if (codeFile != null) {
            SwingUtilities.invokeAndWait(() -> {
                try {
                    Method method = BlocksFrame.class.getDeclaredMethod("enterCodeMode");
                    method.setAccessible(true);
                    method.invoke(frame);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            Thread.sleep(700);
            capture(frame, codeFile);
        }
        SwingUtilities.invokeAndWait(frame::dispose);
        Thread.sleep(300);
    }

    private static void capture(BlocksFrame frame, String file) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                JRootPane root = frame.getRootPane();
                int width = root.getWidth();
                int height = root.getHeight();
                BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = image.createGraphics();
                g.setColor(frame.getContentPane().getBackground());
                g.fillRect(0, 0, width, height);
                root.printAll(g);
                g.dispose();
                File target = new File(file);
                javax.imageio.ImageIO.write(image, "png", target);
                System.out.println("screenshot " + target.getAbsolutePath() + " " + width + "x" + height);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }
}
