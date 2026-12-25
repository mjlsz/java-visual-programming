package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockFactory;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.ui.BlocksFrame;

import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import java.awt.Window;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 验证积木程序的编译运行、控制台交互输入、停止运行，以及项目保存/打开的框架路径。
 */
public final class BlockRunSaveProbe {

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

        // 1. 运行初始程序（打印“你好，世界！”）
        invokeEdt(frame, "startCheck", new Class[]{boolean.class}, true);
        waitForRunEnd(20000);
        assertTrue(consoleText().contains("你好，世界！"), "控制台应包含程序输出");
        assertTrue(consoleText().contains("程序运行结束，退出码：0。"), "应显示正常退出信息");
        System.out.println("starter run ok");

        // 2. 读取标准输入并打印
        Block input = BlockFactory.newBlock(BlockType.INPUT_CONSOLE);
        input.fields.put("var", "name");
        Block output = BlockFactory.newBlock(BlockType.PRINT);
        output.inputs.put("value", BlockFactory.varGet("name"));
        Block root = BlockFactory.newRoot();
        root.body.add(input);
        root.body.add(output);
        setProgram(root);
        injectOrStart(true);
        waitForRunning(15000);
        invokeEdt(frame, "sendProgramInput", new Class[]{String.class}, "Ada");
        waitForRunEnd(20000);
        assertTrue(consoleText().contains("Ada"), "控制台应显示输入回显和程序输出");
        assertTrue(consoleText().contains("程序运行结束，退出码：0。"), "读取输入后程序应正常退出");
        System.out.println("console input ok");

        // 3. 运行一个无限循环，再停止
        Block whileBlock = BlockFactory.newBlock(BlockType.WHILE);
        Block trueBlock = BlockFactory.newBlock(BlockType.BOOLEAN_LITERAL);
        trueBlock.fields.put("value", "true");
        whileBlock.inputs.put("condition", trueBlock);
        Block loopRoot = BlockFactory.newRoot();
        loopRoot.body.add(whileBlock);
        setProgram(loopRoot);
        injectOrStart(true);
        waitForRunning(15000);
        invokeEdt(frame, "stopProgram", new Class[]{});
        waitForRunEnd(15000);
        assertTrue(consoleText().contains("程序已停止。"), "停止程序后应出现停止提示");
        System.out.println("stop program ok");

        // 4. 保存示例程序，改回空白后再打开
        Block sample = BlockFactory.newSampleProgram();
        setProgram(sample);
        Path dir = Path.of("build", "probe-files").toAbsolutePath();
        Files.createDirectories(dir);
        Path file = dir.resolve("roundtrip.jblocks");
        Object saved = invoke(frame, "writeProgram", new Class[]{Path.class}, file);
        assertTrue(Boolean.TRUE.equals(saved), "保存项目应返回成功");
        assertTrue(Files.isRegularFile(file), "保存后的 .jblocks 文件应存在");
        assertTrue(!frame.isProgramDirty(), "保存后应清除未保存标记");
        assertTrue(frame.getTitle().contains("roundtrip.jblocks"), "窗口标题应显示保存后的文件名");
        setProgram(BlockFactory.newStarterProgram());
        assertTrue(frame.openProgramFile(file), "重新打开保存的积木项目应成功");
        assertTrue(frame.getCanvas().getRoot().body.size() == sample.body.size(),
                "重新打开后顶层积木数量应一致");
        assertTrue(frame.getCanvas().getRoot().body.get(1).type == BlockType.VAR_SET,
                "重新打开后第二个顶层积木应为设置变量");
        System.out.println("save/open ok; file=" + file);

        System.out.println("block run/save probe passed");
        SwingUtilities.invokeAndWait(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
        });
        System.exit(0);
    }

    private static void injectOrStart(boolean run) throws Exception {
        invokeEdt(frame, "startCheck", new Class[]{boolean.class}, run);
    }

    private static void setProgram(Block root) throws Exception {
        invokeAndWait(() -> {
            try {
                frame.getCanvas().setRoot(root);
                invoke(frame, "onBlocksChanged", new Class[]{});
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(300);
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

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
