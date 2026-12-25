package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.BlockProjectIO;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.i18n.I18n;
import cn.javacn.editor.ui.BlocksFrame;

import javax.swing.JButton;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 验证可编辑 Java 代码模式：切换、手改、编译运行、保存/打开以及切换语言后的保留。
 */
public final class BlockManualCodeProbe {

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
            settings.setOutputHeight(220);
            settings.setLastDirectory(Path.of("build", "probe-files").toAbsolutePath().toString());
            settings.save();
            BlocksFrame created = new BlocksFrame(settings);
            created.setVisible(true);
            holder[0] = created;
        });
        frame = holder[0];
        Thread.sleep(1500);

        clickButton("toolbarCodeMode");
        Thread.sleep(700);
        assertTrue(frame.isCodeMode(), "点击工具栏“代码”应进入代码模式");
        assertTrue(frame.getManualCodeEditor().isEditable(), "代码模式的编辑器应可编辑");
        assertTrue(frame.getManualCodeEditor().getText().equals(frame.getCodeEditor().getText()),
                "首次进入代码模式应以当前积木生成的 Java 代码作为初始内容");
        capture("build/screens/manual-code-mode-zh.png");

        String code = """
                import java.util.Scanner;

                public class ManualDemo {
                    public static void main(String[] args) {
                        System.out.println("manual-code-ok");
                        Scanner scanner = new Scanner(System.in);
                        System.out.println("manual-input=" + scanner.nextLine());
                    }
                }
                """;
        invokeAndWait(() -> frame.getManualCodeEditor().setText(code));
        Thread.sleep(500);
        assertTrue(frame.isProgramDirty(), "手改 Java 代码后应进入未保存状态");
        assertTrue(frame.isCodeMode(), "设置手改代码后仍应处于代码模式");

        clickButton("toolbarRun");
        waitForRunning(15000);
        invokeEdt(frame, "sendProgramInput", new Class[]{String.class}, "Ada");
        waitForRunEnd(20000);
        assertTrue(consoleText().contains("manual-code-ok"), "手写 Java 代码应能被编译并运行");
        assertTrue(consoleText().contains("manual-input=Ada"), "手写代码应能读取标准输入");
        assertTrue(consoleText().contains("程序运行结束，退出码：0。"), "手写代码应正常退出");
        System.out.println("manual code compile/run ok");

        Path dir = Path.of("build", "probe-files").toAbsolutePath();
        Files.createDirectories(dir);
        Path file = dir.resolve("manual-code.jblocks");
        Object saved = invoke(frame, "writeProgram", new Class[]{Path.class}, file);
        assertTrue(Boolean.TRUE.equals(saved), "保存含手改代码的项目应成功");
        assertTrue(!frame.isProgramDirty(), "保存后应清除未保存标记");
        BlockProjectIO.Project project = BlockProjectIO.loadProject(file);
        assertTrue(code.equals(project.javaSource()), "项目文件应保存手改 Java 代码");
        assertTrue(project.codeMode(), "项目文件应保存当前处于代码模式");
        System.out.println("manual code save ok");

        invokeAndWait(() -> frame.getManualCodeEditor().setText(code + "\n// 临时修改\n"));
        Thread.sleep(400);
        assertTrue(frame.isProgramDirty(), "再次手改代码后应处于未保存状态");
        boolean reopened = frame.openProgramFile(file);
        assertTrue(reopened, "重新打开含手改代码的项目应成功");
        Thread.sleep(500);
        assertTrue(!frame.isProgramDirty(), "打开项目后应清除未保存标记");
        assertTrue(frame.isCodeMode(), "重新打开项目后应恢复代码模式");
        assertTrue(code.equals(frame.getManualCodeEditor().getText()), "重新打开后应恢复手改 Java 代码");
        System.out.println("manual code reopen ok");

        clickButton("toolbarBlocksMode");
        Thread.sleep(400);
        assertTrue(!frame.isCodeMode(), "点击“积木”应返回积木模式");
        clickButton("toolbarCodeMode");
        Thread.sleep(400);
        assertTrue(frame.isCodeMode(), "再次点击“代码”应返回代码模式");
        assertTrue(code.equals(frame.getManualCodeEditor().getText()), "来回切换模式不应丢手改代码");

        invokeEdt(frame, "switchLanguage", new Class[]{I18n.Language.class}, I18n.Language.EN);
        Thread.sleep(1800);
        BlocksFrame enFrame = findVisibleFrame();
        assertTrue(enFrame != null, "切换语言后应找到新的主窗口");
        frame = enFrame;
        assertTrue(frame.isCodeMode(), "切换语言后应保留 Java 代码模式");
        assertTrue(code.equals(frame.getManualCodeEditor().getText()), "切换语言后应保留手改代码");
        assertTrue(!frame.isProgramDirty(), "切换语言不应改变未保存状态");
        assertTrue(frame.getTitle().contains("Java Visual Programming"), "切换语言后标题应为英文");
        capture("build/screens/manual-code-mode-en.png");
        System.out.println("manual code language switch ok");

        System.out.println("manual code probe passed");
        disposeAll();
        System.exit(0);
    }

    private static void clickButton(String fieldName) throws Exception {
        invokeAndWait(() -> {
            try {
                JButton button = (JButton) getField(frame, fieldName);
                button.doClick(0);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private static BlocksFrame findVisibleFrame() {
        for (Window window : Window.getWindows()) {
            if (window instanceof BlocksFrame blocksFrame && blocksFrame.isVisible()) {
                return blocksFrame;
            }
        }
        return null;
    }

    private static void capture(String path) throws Exception {
        invokeAndWait(() -> {
            try {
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
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private static void waitForRunning(long timeoutMillis) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (Boolean.TRUE.equals(getField(frame, "running"))) {
                return;
            }
            if (Boolean.FALSE.equals(getField(frame, "building"))
                    && getField(frame, "currentRunner") == null) {
                throw new IllegalStateException("程序未能进入运行状态，控制台：\n" + consoleText());
            }
            Thread.sleep(100);
        }
        throw new IllegalStateException("等待程序运行超时");
    }

    private static void waitForRunEnd(long timeoutMillis) throws Exception {
        Thread.sleep(300);
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            boolean building = Boolean.TRUE.equals(getField(frame, "building"));
            boolean running = Boolean.TRUE.equals(getField(frame, "running"));
            Object runner = getField(frame, "currentRunner");
            if (!building && !running && runner == null) {
                return;
            }
            Thread.sleep(120);
        }
        throw new IllegalStateException("等待编译/运行结束超时，控制台：\n" + consoleText());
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
            } catch (InvocationTargetException e) {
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

    private static void disposeAll() throws Exception {
        invokeAndWait(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
        });
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
