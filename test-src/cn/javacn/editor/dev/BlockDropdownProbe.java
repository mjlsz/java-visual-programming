package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockFactory;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.ui.BlocksFrame;
import cn.javacn.editor.ui.BlockRenderer;

import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.MenuElement;
import javax.swing.MenuSelectionManager;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.io.File;
import java.lang.reflect.Field;

/**
 * 验证“如果…否则”条件中真/假下拉菜单的显示、选择与代码预览更新。
 */
public final class BlockDropdownProbe {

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
        robot.setAutoDelay(20);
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
        frame = holder[0];
        Thread.sleep(1400);
        SwingUtilities.invokeAndWait(() -> {
            frame.setAlwaysOnTop(true);
            frame.toFront();
            frame.getCanvas().addStatementToMain(BlockFactory.newBlock(BlockType.IF_ELSE));
        });
        Thread.sleep(700);

        // 找到 if 条件的布尔值下拉字段
        Point[] fieldPoint = new Point[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                BlockRenderer.BlockLayout layout = (BlockRenderer.BlockLayout) getField(frame.getCanvas(), "layout");
                BlockRenderer.BlockLayout ifLayout = layout.bodyStack.children.get(1);
                BlockRenderer.BlockLayout boolLayout = ifLayout.slots.get(0).child;
                Rectangle rect = boolLayout.fields.get(0).rect;
                Point origin = frame.getCanvas().getLocationOnScreen();
                fieldPoint[0] = new Point(origin.x + rect.x + rect.width / 2, origin.y + rect.y + rect.height / 2);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        robot.mouseMove(fieldPoint[0].x, fieldPoint[0].y);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        Thread.sleep(600);

        // 截图记录下拉菜单打开状态
        File target = new File("build/screens/blocks-06-dropdown-zh.png");
        javax.imageio.ImageIO.write(robot.createScreenCapture(frame.getBounds()), "png", target);
        System.out.println("screenshot " + target);

        // 直接在打开的下拉菜单里点击“假”
        boolean[] clicked = new boolean[1];
        SwingUtilities.invokeAndWait(() -> {
            MenuElement[] path = MenuSelectionManager.defaultManager().getSelectedPath();
            System.out.println("menu path length=" + path.length);
            for (MenuElement element : path) {
                if (element instanceof JPopupMenu popup) {
                    for (Component component : popup.getComponents()) {
                        if (component instanceof JMenuItem item && "假".equals(item.getText())) {
                            item.doClick();
                            clicked[0] = true;
                            return;
                        }
                    }
                }
            }
        });
        assertTrue(clicked[0], "应找到并点击“假”菜单项");
        Thread.sleep(600);
        Block ifBlock = frame.getCanvas().getRoot().body.get(1);
        assertTrue("false".equals(ifBlock.input("condition").field("value")), "下拉选择应写回布尔值 false");
        assertTrue(frame.getCodeEditor().getText().contains("toBool(Boolean.FALSE)"),
                "代码预览应反映条件变化");
        System.out.println("dropdown probe passed");
        SwingUtilities.invokeAndWait(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
        });
        System.exit(0);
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

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
