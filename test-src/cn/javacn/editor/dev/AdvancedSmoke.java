package cn.javacn.editor.dev;

import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.ui.BottomPanel;
import cn.javacn.editor.ui.EditorTab;
import cn.javacn.editor.ui.FindReplaceDialog;
import cn.javacn.editor.ui.MainFrame;

import javax.swing.*;
import javax.swing.text.JTextComponent;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * 开发用高级冒烟测试：英文界面、示例项目、标准输入、编译错误、查找对话框和菜单。
 */
public final class AdvancedSmoke {

    private static final Path SCREEN_DIR = Path.of("build", "screens");

    private AdvancedSmoke() {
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
        MainFrame[] holder = new MainFrame[1];
        invokeAndWait(() -> {
            AppSettings settings = new AppSettings();
            settings.setLanguage("en");
            settings.setDarkTheme(false);
            settings.setShowProject(true);
            settings.setShowOutline(true);
            settings.setShowConsole(true);
            settings.setShowAllFiles(false);
            settings.setWindowBoundsValid(false);
            settings.setWindowMaximized(false);
            settings.setLastFolder("");
            settings.setLastDirectory("");
            settings.clearRecent();
            settings.save();
            MainFrame frame = new MainFrame(settings);
            frame.setVisible(true);
            frame.restoreWorkspace(List.of());
            holder[0] = frame;
        });
        MainFrame frame = holder[0];
        activate(frame);
        Thread.sleep(1200);
        capture(robot, frame, "10-welcome-en.png");
        assertTrue(getMenuTexts(frame).contains("File"), "英文菜单栏应包含 File");
        assertTrue(getMenuTexts(frame).contains("Build"), "英文菜单栏应包含 Build");

        invokeAndWait(frame::openSampleProject);
        Thread.sleep(1600);
        EditorTab hello = currentTab(frame);
        assertTrue(hello != null && hello.getTitle().equals("HelloWorld.java"),
                "英文示例项目应打开 HelloWorld.java");
        assertTrue(hello.getEditor().getText().contains("Hello, world!"), "英文示例内容应正确");

        invokeEdt(frame, "startCompile", new Class[]{boolean.class}, true);
        waitForRunEnd(frame, 15000);
        Thread.sleep(400);
        capture(robot, frame, "11-run-en.png");
        String helloConsole = consoleText(frame);
        assertTrue(helloConsole.contains("Hello, world!"), "英文示例应输出 Hello, world!");
        assertTrue(helloConsole.contains("Program finished with exit code 0."), "应输出英文结束提示");
        System.out.println("EN run output verified.");

        Object projectPanel = getField(frame, "projectPanel");
        Path projectRoot = (Path) invoke(projectPanel, "getProjectRoot", new Class[]{});
        assertTrue(projectRoot != null, "应打开示例项目目录");

        Path inputDemo = projectRoot.resolve("InputDemo.java");
        Files.writeString(inputDemo, """
                import java.util.Scanner;

                public class InputDemo {
                    public static void main(String[] args) {
                        Scanner in = new Scanner(System.in);
                        System.out.print("Enter your name: ");
                        String name = in.nextLine();
                        System.out.println("Hello, " + name + "!");
                    }
                }
                """, StandardCharsets.UTF_8);
        invokeAndWait(frame::refreshProject);
        invokeEdt(frame, "openFileFromTree", new Class[]{Path.class}, inputDemo);
        Thread.sleep(500);
        assertTrue(currentTab(frame).getTitle().equals("InputDemo.java"), "应打开 InputDemo.java");
        invokeEdt(frame, "startCompile", new Class[]{boolean.class}, true);
        waitForRunning(frame, 15000);
        waitForConsole(frame, "Enter your name:", 8000);
        invokeEdt(frame, "sendProgramInput", new Class[]{String.class}, "Ada");
        waitForRunEnd(frame, 15000);
        Thread.sleep(400);
        capture(robot, frame, "12-input-en.png");
        String inputConsole = consoleText(frame);
        assertTrue(inputConsole.contains("Enter your name: Ada"), "控制台应显示输入回显");
        assertTrue(inputConsole.contains("Hello, Ada!"), "程序应收到标准输入并响应");
        System.out.println("Standard input verified.");

        Path broken = projectRoot.resolve("BrokenDemo.java");
        Files.writeString(broken, """
                public class BrokenDemo {
                    public static void main(String[] args) {
                        int value = 1
                        System.out.println(missingVariable);
                    }
                }
                """, StandardCharsets.UTF_8);
        invokeAndWait(frame::refreshProject);
        invokeEdt(frame, "openFileFromTree", new Class[]{Path.class}, broken);
        Thread.sleep(400);
        invokeEdt(frame, "startCompile", new Class[]{boolean.class}, false);
        waitForRunEnd(frame, 15000);
        Thread.sleep(600);
        capture(robot, frame, "13-errors-en.png");
        String errorConsole = consoleText(frame);
        assertTrue(errorConsole.contains("Compilation failed"), "应显示英文编译失败提示");
        assertTrue(errorConsole.contains("cannot find symbol") || errorConsole.contains("expected"),
                "应显示英文编译器诊断信息");
        Object bottom = getField(frame, "bottomPanel");
        @SuppressWarnings("unchecked")
        List<Object> issues = (List<Object>) getField(bottom, "issues");
        assertTrue(!issues.isEmpty(), "问题面板应有诊断条目");
        System.out.println("Problems: " + issues.size());
        EditorTab brokenTab = currentTab(frame);
        @SuppressWarnings("unchecked")
        Set<Integer> errorLines = (Set<Integer>) getField(brokenTab.getEditor(), "errorLines");
        assertTrue(!errorLines.isEmpty(), "编辑器应在错误行设置标记");
        System.out.println("Error lines: " + errorLines);
        JTable problemsTable = (JTable) getField(bottom, "problemsTable");
        System.out.println("Problem rows: " + problemsTable.getRowCount());

        // 菜单截图（视图菜单包含语言子菜单）
        JMenuBar bar = frame.getJMenuBar();
        JMenu view = bar.getMenu(2);
        invokeAndWait(view::doClick);
        Thread.sleep(500);
        capture(robot, frame, "14-menu-en.png");
        invokeAndWait(() -> {
            view.setPopupMenuVisible(false);
            MenuSelectionManager.defaultManager().clearSelectedPath();
        });
        Thread.sleep(300);

        // 查找和替换对话框
        invokeEdt(frame, "openFindDialog", new Class[]{boolean.class}, true);
        Thread.sleep(500);
        FindReplaceDialog find = (FindReplaceDialog) getField(frame, "findDialog");
        assertTrue(find.isVisible(), "查找对话框应显示");
        captureWindow(robot, find, "15-find-en.png");
        invokeAndWait(() -> find.setVisible(false));
        Thread.sleep(200);

        System.out.println("English advanced smoke test passed.");
        invokeAndWait(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
        });
        System.exit(0);
    }

    private static void waitForRunning(MainFrame frame, long timeoutMillis) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (Boolean.TRUE.equals(getField(frame, "running"))) {
                return;
            }
            if (Boolean.FALSE.equals(getField(frame, "building"))
                    && getField(frame, "currentRunner") == null) {
                throw new IllegalStateException("程序未能启动，控制台：\n" + consoleText(frame));
            }
            Thread.sleep(150);
        }
        throw new IllegalStateException("等待程序启动超时");
    }

    private static void waitForConsole(MainFrame frame, String needle, long timeoutMillis) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (consoleText(frame).contains(needle)) {
                return;
            }
            Thread.sleep(100);
        }
        throw new IllegalStateException("等待控制台内容超时：" + needle);
    }

    private static void waitForRunEnd(MainFrame frame, long timeoutMillis) throws Exception {
        Thread.sleep(350);
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            boolean building = Boolean.TRUE.equals(getField(frame, "building"));
            boolean running = Boolean.TRUE.equals(getField(frame, "running"));
            Object runner = getField(frame, "currentRunner");
            if (!building && !running && runner == null) {
                return;
            }
            Thread.sleep(150);
        }
        throw new IllegalStateException("等待编译运行结束超时");
    }

    private static MainFrame activeFrame() {
        MainFrame result = null;
        for (Window window : Window.getWindows()) {
            if (window instanceof MainFrame frame && frame.isDisplayable()) {
                result = frame;
            }
        }
        if (result == null) {
            throw new IllegalStateException("找不到可用的主窗口");
        }
        return result;
    }

    private static void activate(MainFrame frame) throws Exception {
        invokeAndWait(() -> {
            frame.setAlwaysOnTop(true);
            frame.toFront();
            frame.requestFocus();
        });
    }

    private static void capture(Robot robot, MainFrame frame, String name) throws Exception {
        activate(frame);
        Thread.sleep(500);
        save(robot.createScreenCapture(frame.getBounds()), name);
    }

    private static void captureWindow(Robot robot, Window window, String name) throws Exception {
        invokeAndWait(() -> {
            window.setAlwaysOnTop(true);
            window.toFront();
        });
        Thread.sleep(500);
        save(robot.createScreenCapture(window.getBounds()), name);
    }

    private static void save(BufferedImage image, String name) throws Exception {
        File target = SCREEN_DIR.resolve(name).toFile();
        javax.imageio.ImageIO.write(image, "png", target);
        System.out.println("screenshot " + target + " " + image.getWidth() + "x" + image.getHeight());
    }

    private static List<String> getMenuTexts(MainFrame frame) {
        JMenuBar bar = frame.getJMenuBar();
        List<String> result = new java.util.ArrayList<>();
        for (int i = 0; i < bar.getMenuCount(); i++) {
            result.add(bar.getMenu(i).getText());
        }
        return result;
    }

    private static EditorTab currentTab(MainFrame frame) throws Exception {
        return (EditorTab) getField(frame, "currentTab");
    }

    private static String consoleText(MainFrame frame) throws Exception {
        Object bottom = getField(frame, "bottomPanel");
        JTextComponent outputArea = (JTextComponent) getField(bottom, "outputArea");
        return outputArea.getText();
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

    private static Object invoke(Object target, String name, Class<?>[] parameterTypes, Object... args) throws Exception {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Method method = type.getDeclaredMethod(name, parameterTypes);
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

    private static void invokeEdt(Object target, String name, Class<?>[] parameterTypes, Object... args) throws Exception {
        final Throwable[] failure = new Throwable[1];
        invokeAndWait(() -> {
            try {
                invoke(target, name, parameterTypes, args);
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
