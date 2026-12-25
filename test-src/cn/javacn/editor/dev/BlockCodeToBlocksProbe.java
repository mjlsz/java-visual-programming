package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.i18n.I18n;
import cn.javacn.editor.ui.BlocksFrame;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 验证代码模式“转换为积木”按钮、替换确认、转换后运行以及语法错误处理。
 */
public final class BlockCodeToBlocksProbe {

    private static BlocksFrame frame;

    public static void main(String[] args) {
        try {
            run();
            System.out.println("code-to-blocks UI probe passed");
            System.exit(0);
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }

    private static void run() throws Exception {
        BlocksFrame[] holder = new BlocksFrame[1];
        invokeAndWait(() -> {
            AppSettings settings = new AppSettings();
            settings.setLanguage("zh");
            settings.setDarkTheme(false);
            settings.setWindowBoundsValid(false);
            settings.setShowPalette(true);
            settings.setShowCode(true);
            settings.setShowOutput(true);
            settings.save();
            BlocksFrame created = new BlocksFrame(settings);
            created.setVisible(true);
            holder[0] = created;
        });
        frame = holder[0];
        Thread.sleep(1400);
        clickButton("toolbarCodeMode");
        Thread.sleep(500);
        assertTrue(frame.isCodeMode(), "should enter code mode");

        String source = """
                public class Demo {
                    public static void main(String[] args) {
                        System.out.println("converted-from-code");
                        if (true) {
                            System.out.println("yes");
                        }
                    }
                }
                """;
        invokeAndWait(() -> frame.getManualCodeEditor().setText(source));
        Thread.sleep(400);
        clickButtonLater("manualConvertButton");
        JDialog confirmation = waitForDialog(5000);
        if (confirmation == null) {
            throw new AssertionError("convert should ask for confirmation before replacing blocks");
        }
        System.out.println("confirmation dialog: " + confirmation.getTitle());
        JButton replace = findButton(confirmation, I18n.t("blocks.convert.replaceOption"));
        if (replace == null) {
            throw new AssertionError("replace option button not found");
        }
        invokeAndWait(replace::doClick);
        Thread.sleep(700);
        assertTrue(!frame.isCodeMode(), "conversion should switch back to block mode");
        assertTrue(frame.isProgramDirty(), "conversion should mark the program dirty");
        assertTrue(frame.getTitle().startsWith("● "), "title should show unsaved marker");

        Block root = frame.getCanvas().getRoot();
        assertTrue(root.body.size() == 2, "converted program should have two top-level statements");
        assertTrue(root.body.get(0).type == BlockType.PRINT, "first converted block should be print");
        assertTrue(root.body.get(1).type == BlockType.IF_ELSE, "second converted block should be if");
        String generated = frame.getCodeEditor().getText();
        assertTrue(generated.contains("public class Main"), "converted blocks should generate class Main");
        assertTrue(generated.contains("converted-from-code"), "converted print text missing");
        assertTrue(source.equals(frame.getManualCodeEditor().getText()),
                "original manual Java code should be preserved");
        System.out.println("converted to blocks in UI");

        invokeEdt(frame, "startCheck", new Class[]{boolean.class}, true);
        waitForRunning(15000);
        waitForRunEnd(20000);
        String output = consoleText();
        assertTrue(output.contains("converted-from-code"), "converted blocks should run");
        assertTrue(output.contains("yes"), "converted if branch should run");
        System.out.println("converted blocks ran");

        clickButton("toolbarCodeMode");
        Thread.sleep(500);
        assertTrue(source.equals(frame.getManualCodeEditor().getText()),
                "manual code should still be present on return to code mode");
        invokeAndWait(() -> frame.getManualCodeEditor().setText(
                "public class Broken { public static void main(String[] args) { int x = ; } }"));
        Thread.sleep(300);
        clickButtonLater("manualConvertButton");
        JDialog errorDialog = waitForDialog(5000);
        if (errorDialog == null) {
            throw new AssertionError("invalid conversion should show an error dialog");
        }
        System.out.println("error dialog: " + errorDialog.getTitle());
        invokeAndWait(errorDialog::dispose);
        Thread.sleep(500);
        assertTrue(frame.isCodeMode(), "failed conversion should stay in code mode");
        assertTrue(frame.getCanvas().getRoot().body.get(0).type == BlockType.PRINT,
                "failed conversion should not replace the existing block program");

        System.out.println("code-to-blocks UI probe passed");
        invokeAndWait(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
        });
        System.exit(0);
    }

    private static void clickButton(String fieldName) throws Exception {
        invokeAndWait(() -> {
            try {
                ((JButton) getField(frame, fieldName)).doClick(0);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private static void clickButtonLater(String fieldName) throws Exception {
        SwingUtilities.invokeLater(() -> {
            try {
                ((JButton) getField(frame, fieldName)).doClick(0);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private static JDialog waitForDialog(long timeoutMillis) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            DialogHolder holder = new DialogHolder();
            invokeAndWait(() -> {
                for (Window window : Window.getWindows()) {
                    if (window instanceof JDialog dialog && dialog.isShowing()) {
                        holder.dialog = dialog;
                        return;
                    }
                }
            });
            if (holder.dialog != null) {
                return holder.dialog;
            }
            Thread.sleep(100);
        }
        return null;
    }

    private static final class DialogHolder {
        private JDialog dialog;
    }

    private static JButton findButton(Container root, String text) throws Exception {
        JButton[] result = new JButton[1];
        invokeAndWait(() -> {
            Component found = findButtonComponent(root, text);
            if (found instanceof JButton button) {
                result[0] = button;
            }
        });
        return result[0];
    }

    private static Component findButtonComponent(Component component, String text) {
        if (component instanceof JButton button && text.equals(button.getText())) {
            return button;
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                Component found = findButtonComponent(child, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void waitForRunning(long timeoutMillis) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (Boolean.TRUE.equals(getField(frame, "running"))) {
                return;
            }
            if (Boolean.FALSE.equals(getField(frame, "building"))
                    && getField(frame, "currentRunner") == null) {
                throw new IllegalStateException("converted program did not start, output:\n" + consoleText());
            }
            Thread.sleep(100);
        }
        throw new IllegalStateException("converted program did not start");
    }

    private static void waitForRunEnd(long timeoutMillis) throws Exception {
        Thread.sleep(200);
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            boolean building = Boolean.TRUE.equals(getField(frame, "building"));
            boolean running = Boolean.TRUE.equals(getField(frame, "running"));
            if (!building && !running && getField(frame, "currentRunner") == null) {
                return;
            }
            Thread.sleep(120);
        }
        throw new IllegalStateException("converted program did not finish");
    }

    private static String consoleText() throws Exception {
        String[] result = new String[1];
        invokeAndWait(() -> {
            try {
                Object bottom = getField(frame, "bottomPanel");
                JTextComponent area = (JTextComponent) getField(bottom, "outputArea");
                result[0] = area.getText();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        return result[0];
    }

    private static void invokeEdt(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        final Throwable[] failure = new Throwable[1];
        invokeAndWait(() -> {
            try {
                invoke(target, name, types, args);
            } catch (Throwable error) {
                failure[0] = error;
            }
        });
        if (failure[0] != null) {
            if (failure[0] instanceof Exception exception) {
                throw exception;
            }
            throw new RuntimeException(failure[0]);
        }
    }

    private static Object invoke(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Method method = type.getDeclaredMethod(name, types);
                method.setAccessible(true);
                return method.invoke(target, args);
            } catch (NoSuchMethodException e) {
                type = type.getSuperclass();
            } catch (java.lang.reflect.InvocationTargetException e) {
                Throwable cause = e.getCause();
                if (cause instanceof Exception exception) {
                    throw exception;
                }
                throw e;
            }
        }
        throw new NoSuchMethodException(name);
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
