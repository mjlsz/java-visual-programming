package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.ui.BlockCanvas;
import cn.javacn.editor.ui.BlockPalette;
import cn.javacn.editor.ui.BlockRenderer;
import cn.javacn.editor.ui.BlocksFrame;

import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/**
 * 真实鼠标拖拽交互测试：积木面板拖入语句、表达式填入插槽、字段编辑与撤销重做。
 */
public final class BlockInteractionProbe {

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
        Thread.sleep(1500);
        activate();

        BlockCanvas canvas = frame.getCanvas();
        System.out.println("initial title=" + frame.getTitle());

        // 1. 把“弹窗显示”语句积木从面板拖到主程序末尾
        Component showDialogItem = findPaletteItem(BlockType.SHOW_DIALOG);
        scrollPaletteItemIntoView(showDialogItem);
        Point press = centerOnScreen(showDialogItem);
        Point statementDrop = statementDropPoint();
        drag(press, statementDrop);
        Thread.sleep(700);
        assertTrue(canvas.getRoot().body.size() == 2, "拖入语句积木后主程序应有两块积木");
        assertTrue(canvas.getRoot().body.get(1).type == BlockType.SHOW_DIALOG, "第二块应为弹窗显示积木");
        System.out.println("statement drop ok; dirty=" + frame.isProgramDirty());

        // 2. 把“变量”表达式积木拖入弹窗显示积木的值插槽
        Component varGetItem = findPaletteItem(BlockType.VAR_GET);
        scrollPaletteItemIntoView(varGetItem);
        Point slotPoint = showDialogSlotPoint();
        drag(centerOnScreen(varGetItem), slotPoint);
        Thread.sleep(700);
        Block showDialog = canvas.getRoot().body.get(1);
        assertTrue(showDialog.input("value") != null
                && showDialog.input("value").type == BlockType.VAR_GET, "值插槽应被变量积木替换");
        assertTrue(frame.getCodeEditor().getText().contains("vars.get(\"x\")"), "代码预览应使用变量引用");
        System.out.println("expression drop ok");

        // 3. 点击打印积木里的文本字段，键入 abc 并回车
        Point fieldPoint = printValueFieldPoint();
        robot.mouseMove(fieldPoint.x, fieldPoint.y);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        Thread.sleep(500);
        JTextField editor = (JTextField) getField(canvas, "fieldEditor");
        assertTrue(editor != null, "点击文本字段应打开编辑框");
        assertTrue(editor.isFocusOwner(), "字段编辑框应获得键盘焦点");
        requireScreenshot("blocks-04-field-editing.png");
        // 测试环境启用了中文输入法，Robot 键入会进入候选词组合。
        // 这里直接设置文本并触发编辑框的“回车”动作，验证提交路径。
        invokeAndWait(() -> {
            JTextField activeEditor = (JTextField) getFieldUnchecked(canvas, "fieldEditor");
            activeEditor.setText("abc");
            activeEditor.postActionEvent();
        });
        Thread.sleep(700);
        assertTrue(canvas.getRoot().body.get(0).input("value").field("value").equals("abc"),
                "字段编辑应写回文本积木");
        assertTrue(frame.getCodeEditor().getText().contains("System.out.println(\"abc\");"),
                "代码预览应随字段修改更新");
        System.out.println("field editing ok");

        // 4. 撤销、重做
        invokeAndWait(canvas::undo);
        Thread.sleep(400);
        assertTrue(canvas.getRoot().body.get(0).input("value").field("value").equals("你好，世界！"),
                "撤销应恢复文本字段");
        invokeAndWait(canvas::redo);
        Thread.sleep(400);
        assertTrue(canvas.getRoot().body.get(0).input("value").field("value").equals("abc"),
                "重做应恢复字段修改");
        System.out.println("undo/redo ok");

        activate();
        robot.setAutoDelay(20);
        requireScreenshot("blocks-03-dragged-zh.png");
        System.out.println("block interaction probe passed");
        disposeAll();
        System.exit(0);
    }

    private static Point statementDropPoint() throws Exception {
        Point[] result = new Point[1];
        invokeAndWait(() -> {
            BlockRenderer.BlockLayout layout = (BlockRenderer.BlockLayout) getFieldUnchecked(frame.getCanvas(), "layout");
            BlockRenderer.StackLayout stack = layout.bodyStack;
            Rectangle area = stack.dropArea;
            int x = area.x + area.width / 2;
            int y = area.y + area.height - 6;
            result[0] = canvasScreenPoint(x, y);
        });
        return result[0];
    }

    private static Point showDialogSlotPoint() throws Exception {
        Point[] result = new Point[1];
        invokeAndWait(() -> {
            BlockRenderer.BlockLayout layout = (BlockRenderer.BlockLayout) getFieldUnchecked(frame.getCanvas(), "layout");
            BlockRenderer.BlockLayout show = layout.bodyStack.children.get(1);
            Rectangle rect = show.slots.get(0).rect;
            result[0] = canvasScreenPoint(rect.x + rect.width / 2, rect.y + rect.height / 2);
        });
        return result[0];
    }

    private static Point printValueFieldPoint() throws Exception {
        Point[] result = new Point[1];
        invokeAndWait(() -> {
            BlockRenderer.BlockLayout layout = (BlockRenderer.BlockLayout) getFieldUnchecked(frame.getCanvas(), "layout");
            BlockRenderer.BlockLayout print = layout.bodyStack.children.get(0);
            BlockRenderer.BlockLayout literal = print.slots.get(0).child;
            Rectangle rect = literal.fields.get(0).rect;
            result[0] = canvasScreenPoint(rect.x + rect.width / 2, rect.y + rect.height / 2);
        });
        return result[0];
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
            Object itemType = getField(item, "type");
            if (itemType == type) {
                return item;
            }
        }
        throw new IllegalStateException("Palette item not found: " + type);
    }

    private static void scrollPaletteItemIntoView(Component item) throws Exception {
        Object palette = getField(frame, "palette");
        JScrollPane scroll = (JScrollPane) getField(palette, "scroll");
        invokeAndWait(() -> scroll.getViewport().scrollRectToVisible(item.getBounds()));
        Thread.sleep(400);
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
            int x = from.x + (to.x - from.x) * i / 12;
            int y = from.y + (to.y - from.y) * i / 12;
            robot.mouseMove(x, y);
            Thread.sleep(30);
        }
        Thread.sleep(200);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        Thread.sleep(150);
    }

    private static void type(String text) {
        for (char c : text.toCharArray()) {
            int code = KeyEvent.getExtendedKeyCodeForChar(c);
            robot.keyPress(code);
            robot.keyRelease(code);
            robot.delay(20);
        }
    }

    private static void activate() throws Exception {
        invokeAndWait(() -> {
            frame.setAlwaysOnTop(true);
            frame.toFront();
            frame.requestFocus();
        });
    }

    private static void requireScreenshot(String name) throws Exception {
        invokeAndWait(() -> {
            frame.setAlwaysOnTop(true);
            frame.toFront();
        });
        Thread.sleep(400);
        File target = new File("build/screens/" + name);
        javax.imageio.ImageIO.write(robot.createScreenCapture(frame.getBounds()), "png", target);
        System.out.println("screenshot " + target);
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
        throw new NoSuchFieldException(name + " on " + target.getClass());
    }

    private static Object getFieldUnchecked(Object target, String name) {
        try {
            return getField(target, name);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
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
