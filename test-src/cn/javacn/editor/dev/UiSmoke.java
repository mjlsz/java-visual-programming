package cn.javacn.editor.dev;

import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.i18n.I18n;
import cn.javacn.editor.ui.CodeEditor;
import cn.javacn.editor.ui.EditorTab;
import cn.javacn.editor.ui.MainFrame;

import javax.swing.*;
import javax.swing.text.JTextComponent;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 开发用界面冒烟测试：启动真实窗口、打开示例、编译运行、切换语言与主题并截图。
 */
public final class UiSmoke {

    private static final Path SCREEN_DIR = Path.of("build", "screens");

    private UiSmoke() {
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

        AppSettings[] settingsHolder = new AppSettings[1];
        MainFrame[] frameHolder = new MainFrame[1];
        invokeAndWait(() -> {
            AppSettings settings = new AppSettings();
            settings.setLanguage("zh");
            settings.setDarkTheme(false);
            settings.setShowProject(true);
            settings.setShowOutline(true);
            settings.setShowConsole(true);
            settings.setShowAllFiles(false);
            settings.setWindowBoundsValid(false);
            settings.setWindowMaximized(false);
            settings.setWindowX(-1);
            settings.setWindowY(-1);
            settings.setLastFolder("");
            settings.setLastDirectory("");
            settings.clearRecent();
            settings.save();
            settingsHolder[0] = settings;
            MainFrame frame = new MainFrame(settings);
            frame.setVisible(true);
            frame.restoreWorkspace(List.of());
            frameHolder[0] = frame;
        });
        MainFrame zhFrame = frameHolder[0];
        activate(zhFrame);
        Thread.sleep(1200);
        capture(robot, zhFrame, "01-welcome-zh.png");
        assertTrue(getJMenuBarTexts(zhFrame).contains("文件"), "中文菜单栏应包含“文件”");

        invokeAndWait(zhFrame::openSampleProject);
        Thread.sleep(1500);
        capture(robot, zhFrame, "02-sample-open-zh.png");
        EditorTab sampleTab = currentTab(zhFrame);
        assertTrue(sampleTab != null && sampleTab.getTitle().equals("你好世界.java"), "示例文件应已打开");
        assertTrue(getField(zhFrame, "tabs") instanceof List<?> tabs && tabs.size() == 1, "应只有一个标签页");

        invokeEdt(zhFrame, "startCompile", new Class[]{boolean.class}, true);
        waitForRunEnd(zhFrame, 15000);
        Thread.sleep(500);
        capture(robot, zhFrame, "03-run-zh.png");
        String consoleText = consoleText(zhFrame);
        Object bottomDebug = getField(zhFrame, "bottomPanel");
        JScrollPane outputScroll = (JScrollPane) getField(bottomDebug, "outputScroll");
        JTextComponent outputArea = (JTextComponent) getField(bottomDebug, "outputArea");
        System.out.println("CONSOLE DEBUG hValue=" + outputScroll.getHorizontalScrollBar().getValue()
                + " hMax=" + outputScroll.getHorizontalScrollBar().getMaximum()
                + " hExtent=" + outputScroll.getHorizontalScrollBar().getVisibleAmount()
                + " hVisible=" + outputScroll.getHorizontalScrollBar().isVisible()
                + " vValue=" + outputScroll.getVerticalScrollBar().getValue()
                + " paneWidth=" + outputArea.getWidth() + " panePrefWidth=" + outputArea.getPreferredSize().width
                + " viewportWidth=" + outputScroll.getViewport().getWidth()
                + " caret=" + outputArea.getCaretPosition() + " textLen=" + outputArea.getText().length());
        System.out.println("CONSOLE DEBUG2 scrollBounds=" + outputScroll.getBounds()
                + " areaBounds=" + outputArea.getBounds()
                + " insets=" + outputArea.getInsets() + " margin=" + outputArea.getMargin()
                + " viewPos=" + outputScroll.getViewport().getViewPosition()
                + " model0=" + outputArea.modelToView2D(0));
        assertTrue(consoleText.contains("你好，世界！"), "控制台应包含程序输出");
        assertTrue(consoleText.contains("程序运行结束"), "控制台应包含结束提示");
        System.out.println("ZH run console:\n" + consoleText);

        // 新增一个未保存的标签页，稍后验证切换语言不会丢失
        invokeAndWait(zhFrame::newUntitledJava);
        Thread.sleep(400);
        EditorTab untitled = currentTab(zhFrame);
        assertTrue(untitled != null && untitled.isUntitled(), "应创建未命名标签页");
        CodeEditor untitledEditor = untitled.getEditor();
        invokeAndWait(() -> untitledEditor.replaceRange(0, untitledEditor.getText().length(),
                "public class 未命名 {\n    // 语言切换测试\n}\n"));
        Thread.sleep(300);
        JTabbedPane zhTabs = (JTabbedPane) getField(zhFrame, "tabbedPane");
        invokeAndWait(() -> zhTabs.setSelectedIndex(0));
        Thread.sleep(300);

        // 切换到英文
        invokeEdt(zhFrame, "switchLanguage", new Class[]{I18n.Language.class}, I18n.Language.EN);
        Thread.sleep(1600);
        MainFrame enFrame = activeFrame();
        assertTrue(enFrame != zhFrame, "切换语言后应创建新的主窗口");
        activate(enFrame);
        capture(robot, enFrame, "04-sample-en.png");
        List<String> enMenus = getJMenuBarTexts(enFrame);
        System.out.println("EN menus: " + enMenus);
        assertTrue(enMenus.contains("File") && enMenus.contains("Build") && enMenus.contains("Help"),
                "英文菜单应切换为英文");
        assertTrue(((List<?>) getField(enFrame, "tabs")).size() == 2, "切换语言后应保留两个标签页");
        EditorTab enSample = currentTab(enFrame);
        assertTrue(enSample != null && enSample.getTitle().equals("你好世界.java"), "应保留当前示例标签页");
        EditorTab enUntitled = null;
        for (Object item : (List<?>) getField(enFrame, "tabs")) {
            EditorTab tab = (EditorTab) item;
            if (tab.isUntitled()) {
                enUntitled = tab;
            }
        }
        assertTrue(enUntitled != null && enUntitled.getEditor().getText().contains("语言切换测试"),
                "未保存的标签页内容应被保留");
        System.out.println("Language switch preserved tabs and unsaved text.");

        // 英文界面下切换深色主题
        invokeEdt(enFrame, "toggleTheme", new Class[]{});
        Thread.sleep(800);
        capture(robot, enFrame, "05-dark-en.png");
        invokeEdt(enFrame, "toggleTheme", new Class[]{});
        Thread.sleep(500);

        // 切回中文
        invokeEdt(enFrame, "switchLanguage", new Class[]{I18n.Language.class}, I18n.Language.ZH);
        Thread.sleep(1600);
        MainFrame zhAgain = activeFrame();
        activate(zhAgain);
        assertTrue(getJMenuBarTexts(zhAgain).contains("文件"), "切回中文后菜单应为中文");
        assertTrue(((List<?>) getField(zhAgain, "tabs")).size() == 2, "切回中文后标签页仍应保留");
        capture(robot, zhAgain, "06-back-to-zh.png");

        System.out.println("UI smoke test passed.");
        invokeAndWait(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
        });
        System.exit(0);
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
        Thread.sleep(600);
        Rectangle bounds = frame.getBounds();
        BufferedImage image = robot.createScreenCapture(bounds);
        File target = SCREEN_DIR.resolve(name).toFile();
        javax.imageio.ImageIO.write(image, "png", target);
        System.out.println("screenshot " + target + " " + image.getWidth() + "x" + image.getHeight());
    }

    private static List<String> getJMenuBarTexts(MainFrame frame) throws Exception {
        JMenuBar bar = frame.getJMenuBar();
        List<String> result = new java.util.ArrayList<>();
        for (int i = 0; i < bar.getMenuCount(); i++) {
            result.add(bar.getMenu(i).getText());
        }
        return result;
    }

    @SuppressWarnings("unchecked")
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
