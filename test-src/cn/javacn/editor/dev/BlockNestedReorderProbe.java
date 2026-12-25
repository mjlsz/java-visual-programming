package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockFactory;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.ui.BlocksFrame;
import cn.javacn.editor.ui.BlockRenderer;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.io.File;
import java.lang.reflect.Field;
import java.util.List;

/**
 * 验证嵌套拖放（把打印积木拖进重复积木）以及已有语句积木的拖动重排。
 */
public final class BlockNestedReorderProbe {

    private static Robot robot;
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
        robot = new Robot();
        robot.setAutoDelay(20);
        BlocksFrame[] holder = new BlocksFrame[1];
        invokeAndWait(() -> {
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
        frame = holder[0];
        Thread.sleep(1400);
        activate();

        invokeAndWait(() -> frame.getCanvas().addStatementToMain(BlockFactory.newBlock(BlockType.REPEAT)));
        Thread.sleep(600);
        Block repeat = findRootChild(BlockType.REPEAT);
        assertTrue(repeat != null, "主程序应包含重复积木");

        // 从面板拖入打印积木，放进重复积木的空循环体
        Component printItem = findPaletteItem(BlockType.PRINT);
        Point press = centerOnScreen(printItem);
        Point bodyPoint = repeatBodyPoint();
        drag(press, bodyPoint);
        Thread.sleep(700);
        assertTrue(repeat.body.size() == 1 && repeat.body.get(0).type == BlockType.PRINT,
                "打印积木应被拖入重复积木的循环体");
        System.out.println("nested drop ok");

        // 把重复积木拖到主程序顶部，验证已有积木的重排
        Point header = repeatHeaderPoint();
        Point top = rootTopDropPoint();
        drag(header, top);
        Thread.sleep(700);
        assertTrue(frame.getCanvas().getRoot().body.get(0).type == BlockType.REPEAT,
                "重复积木应被移动到主程序顶部");
        assertTrue(frame.getCanvas().getRoot().body.get(1).type == BlockType.PRINT,
                "原有打印积木应留在主程序中");
        assertTrue(frame.getCanvas().getRoot().body.get(0).body.size() == 1,
                "移动重复积木时其内部积木应一起移动");
        System.out.println("statement reorder ok");

        // 取消选择并留一张截图
        invokeAndWait(() -> frame.getCanvas().select(null));
        Thread.sleep(300);
        activate();
        File target = new File("build/screens/blocks-05-nested-reorder-zh.png");
        javax.imageio.ImageIO.write(robot.createScreenCapture(frame.getBounds()), "png", target);
        System.out.println("screenshot " + target);
        System.out.println("nested/reorder probe passed");
        disposeAll();
        System.exit(0);
    }

    private static Block findRootChild(BlockType type) {
        for (Block child : frame.getCanvas().getRoot().body) {
            if (child.type == type) {
                return child;
            }
        }
        return null;
    }

    private static Point repeatBodyPoint() throws Exception {
        Point[] result = new Point[1];
        invokeAndWait(() -> {
            BlockRenderer.BlockLayout layout = layout();
            BlockRenderer.BlockLayout repeatLayout = childLayout(layout, BlockType.REPEAT);
            Rectangle area = repeatLayout.bodyStack.dropArea;
            result[0] = canvasScreenPoint(area.x + area.width / 2, area.y + area.height / 2);
        });
        return result[0];
    }

    private static Point repeatHeaderPoint() throws Exception {
        Point[] result = new Point[1];
        invokeAndWait(() -> {
            BlockRenderer.BlockLayout layout = layout();
            BlockRenderer.BlockLayout repeatLayout = childLayout(layout, BlockType.REPEAT);
            result[0] = canvasScreenPoint(repeatLayout.x + 4, repeatLayout.y + 22);
        });
        return result[0];
    }

    private static Point rootTopDropPoint() throws Exception {
        Point[] result = new Point[1];
        invokeAndWait(() -> {
            BlockRenderer.BlockLayout layout = layout();
            Rectangle area = layout.bodyStack.dropArea;
            result[0] = canvasScreenPoint(area.x + area.width / 2, area.y + 3);
        });
        return result[0];
    }

    private static BlockRenderer.BlockLayout layout() {
        try {
            return (BlockRenderer.BlockLayout) getField(frame.getCanvas(), "layout");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static BlockRenderer.BlockLayout childLayout(BlockRenderer.BlockLayout layout, BlockType type) {
        for (BlockRenderer.BlockLayout child : layout.bodyStack.children) {
            if (child.block.type == type) {
                return child;
            }
        }
        throw new IllegalStateException("child layout not found: " + type);
    }

    private static Point canvasScreenPoint(int x, int y) {
        try {
            Point origin = frame.getCanvas().getLocationOnScreen();
            return new Point(origin.x + x, origin.y + y);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static Component findPaletteItem(BlockType type) throws Exception {
        Object palette = getField(frame, "palette");
        @SuppressWarnings("unchecked")
        List<Component> items = (List<Component>) (List<?>) getField(palette, "items");
        for (Component item : items) {
            if (getField(item, "type") == type) {
                return item;
            }
        }
        throw new IllegalStateException("Palette item not found: " + type);
    }

    private static Point centerOnScreen(Component component) throws Exception {
        Point[] result = new Point[1];
        invokeAndWait(() -> {
            Point origin = component.getLocationOnScreen();
            result[0] = new Point(origin.x + component.getWidth() / 2, origin.y + component.getHeight() / 2);
        });
        return result[0];
    }

    private static void drag(Point from, Point to) throws Exception {
        robot.mouseMove(from.x, from.y);
        Thread.sleep(150);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        Thread.sleep(150);
        for (int i = 1; i <= 12; i++) {
            robot.mouseMove(from.x + (to.x - from.x) * i / 12, from.y + (to.y - from.y) * i / 12);
            Thread.sleep(30);
        }
        Thread.sleep(200);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        Thread.sleep(150);
    }

    private static void activate() throws Exception {
        invokeAndWait(() -> {
            frame.setAlwaysOnTop(true);
            frame.toFront();
            frame.requestFocus();
        });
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
