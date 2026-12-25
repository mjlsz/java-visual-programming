package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.ui.BlocksFrame;

import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 检查新增积木都出现在积木面板中，并生成一张滚动到底部的检查截图。
 */
public final class BlockPaletteSmoke {

    public static void main(String[] args) {
        try {
            run();
            System.out.println("palette smoke passed");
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
            settings.setPaletteWidth(300);
            settings.setCodeWidth(380);
            settings.setOutputHeight(200);
            settings.save();
            BlocksFrame frame = new BlocksFrame(settings);
            frame.setVisible(true);
            holder[0] = frame;
        });
        BlocksFrame frame = holder[0];
        Thread.sleep(1500);
        Object toolbar = field(frame, "toolbar");
        System.out.println("toolbarFullPreferredWidth=" + field(frame, "toolbarFullPreferredWidth")
                + " toolbarWidth=" + ((Component) toolbar).getWidth()
                + " compact=" + field(frame, "toolbarCompact"));
        Object palette = field(frame, "palette");
        @SuppressWarnings("unchecked")
        List<Component> items = (List<Component>) field(palette, "items");
        int maxWidth = 0;
        String widest = "";
        Set<BlockType> present = new HashSet<>();
        for (Component item : items) {
            if (item.getPreferredSize().width > maxWidth) {
                maxWidth = item.getPreferredSize().width;
                widest = String.valueOf(field(item, "type"));
            }
            present.add((BlockType) field(item, "type"));
            System.out.println(field(item, "type") + " -> " + item.getPreferredSize().width);
        }
        Component paletteComponent = (Component) palette;
        System.out.println("palette items=" + items.size() + " widest=" + widest + " maxItemWidth=" + maxWidth
                + " paletteWidth=" + paletteComponent.getWidth());
        if (maxWidth > paletteComponent.getWidth() - 18) {
            throw new AssertionError("a palette item is wider than the palette: " + maxWidth);
        }
        for (BlockType required : new BlockType[]{BlockType.FOR_LOOP, BlockType.BREAK, BlockType.CONTINUE,
                BlockType.CUSTOM_STATEMENT, BlockType.CUSTOM_EXPRESSION}) {
            if (!present.contains(required)) {
                throw new AssertionError("palette is missing " + required);
            }
        }
        SwingUtilities.invokeAndWait(() -> {
            try {
                JScrollPane scroll = (JScrollPane) field(palette, "scroll");
                scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum());
                frame.validate();
                frame.repaint();
                Thread.sleep(300);
                capture(frame, "build/screens/palette-bottom.png");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        SwingUtilities.invokeAndWait(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
        });
    }

    private static void capture(BlocksFrame frame, String path) throws Exception {
        JRootPane root = frame.getRootPane();
        BufferedImage image = new BufferedImage(root.getWidth(), root.getHeight(),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(frame.getContentPane().getBackground());
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        root.printAll(g);
        g.dispose();
        File target = new File(path).getAbsoluteFile();
        target.getParentFile().mkdirs();
        javax.imageio.ImageIO.write(image, "png", target);
        System.out.println("screenshot " + target);
    }

    private static Object field(Object target, String name) throws Exception {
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
}
