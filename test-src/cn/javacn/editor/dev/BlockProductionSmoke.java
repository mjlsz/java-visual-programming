package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockFactory;
import cn.javacn.editor.blocks.BlockProjectIO;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.blocks.MiniJson;
import cn.javacn.editor.core.AppInfo;
import cn.javacn.editor.core.AppLog;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.core.FileSupport;
import cn.javacn.editor.core.JavaCompilerService;
import cn.javacn.editor.core.RunWorkspace;
import cn.javacn.editor.ui.ErrorReporting;

import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Properties;

/**
 * 生产就绪基础能力的无界面回归：版本、日志、原子写入、设置与项目损坏处理、临时运行目录。
 */
public final class BlockProductionSmoke {

    public static void main(String[] args) {
        Path temp = null;
        int exitCode = 0;
        try {
            temp = Files.createTempDirectory("jvp-production-smoke-");
            System.setProperty("javacn.logDir", temp.resolve("logs").toString());
            System.setProperty("javacn.settingsDir", temp.resolve("settings").toString());
            System.setProperty("javacn.localAppDataDir", temp.resolve("local").toString());
            System.setProperty("javacn.log.maxBytes", "4096");
            System.setProperty("javacn.log.maxBackups", "2");
            run(temp);
            System.out.println("production readiness smoke passed");
        } catch (Throwable error) {
            error.printStackTrace();
            exitCode = 1;
        } finally {
            try {
                if (temp != null) {
                    JavaCompilerService.deleteRecursively(temp);
                }
            } catch (IOException ignored) {
            }
        }
        System.exit(exitCode);
    }

    private static void run(Path temp) throws Exception {
        versionMetadata();
        logging();
        atomicWrites(temp);
        settingsRoundTrip(temp);
        projectLimits(temp);
        runWorkspaces(temp);
    }

    private static void versionMetadata() throws Exception {
        Properties properties = new Properties();
        try (InputStream in = BlockProductionSmoke.class.getResourceAsStream("/version.properties")) {
            assertTrue(in != null, "version.properties should be on the classpath");
            properties.load(in);
        }
        String declared = properties.getProperty("version", "");
        assertTrue(AppInfo.VERSION.equals(declared), "AppInfo version should come from version.properties");
        assertTrue(AppInfo.isValidVersion(AppInfo.VERSION), "version should be valid: " + AppInfo.VERSION);
        System.out.println("version metadata ok");
    }

    private static void logging() throws Exception {
        AppLog.initialize();
        ErrorReporting.install();
        ErrorReporting.setShuttingDown(true);
        Thread crashing = new Thread(() -> {
            throw new IllegalStateException("uncaught-marker");
        }, "production-smoke-thread");
        crashing.start();
        crashing.join(5000);
        Thread.sleep(150);
        String crashLog = Files.readString(AppLog.file(), StandardCharsets.UTF_8);
        assertTrue(crashLog.contains("Uncaught exception in thread production-smoke-thread"),
                "global uncaught exception handler should write to the log");
        assertTrue(crashLog.contains("uncaught-marker"), "uncaught exception details should be logged");
        for (int i = 0; i < 200; i++) {
            AppLog.info("rotation-marker-" + i + " " + "x".repeat(48));
        }
        AppLog.error("logged-error-marker", new IllegalStateException("logged-error-cause"));
        Path log = AppLog.file();
        assertTrue(Files.isRegularFile(log), "log file should exist: " + log);
        String content = Files.readString(log, StandardCharsets.UTF_8);
        assertTrue(content.contains("rotation-marker-199"), "latest log entry should be present");
        assertTrue(Files.exists(log.resolveSibling(log.getFileName() + ".1")), "log should rotate");
        assertTrue(Files.exists(log.resolveSibling(log.getFileName() + ".2")), "log backup should rotate");
        String diagnostics = AppLog.diagnostics();
        assertTrue(diagnostics.contains(AppInfo.VERSION), "diagnostics should include version");
        assertTrue(diagnostics.contains(log.toString()), "diagnostics should include log path");
        assertTrue(diagnostics.contains("Runtime max memory"), "diagnostics should include runtime details");
        System.out.println("logging ok");
    }

    private static void atomicWrites(Path temp) throws Exception {
        Path directory = temp.resolve("atomic-dir");
        Files.createDirectories(directory);
        Path target = directory.resolve("data.txt");
        FileSupport.writeAtomic(target, "first".getBytes(StandardCharsets.UTF_8));
        assertEquals("first", Files.readString(target), "atomic write content");
        FileSupport.writeAtomic(target, "second-content-longer".getBytes(StandardCharsets.UTF_8));
        assertEquals("second-content-longer", Files.readString(target), "atomic replacement content");
        try (var files = Files.list(directory)) {
            List<Path> leftovers = files.filter(path -> !path.equals(target)).toList();
            assertTrue(leftovers.isEmpty(), "atomic write should not leave temporary files: " + leftovers);
        }
        System.out.println("atomic writes ok");
    }

    private static void settingsRoundTrip(Path temp) throws Exception {
        AppSettings settings = new AppSettings();
        settings.setLanguage("en");
        settings.setDarkTheme(true);
        settings.setEditorFontSize(19);
        settings.addRecent(temp.resolve("recent.jblocks"));
        settings.save();
        Path file = settings.getFile();
        assertTrue(Files.isRegularFile(file), "settings file should be written");
        AppSettings loaded = new AppSettings();
        assertEquals("en", loaded.getLanguage(), "settings language");
        assertTrue(loaded.isDarkTheme(), "settings theme should load");
        assertEquals(19, loaded.getEditorFontSize(), "settings font size");
        assertEquals(temp.resolve("recent.jblocks").toAbsolutePath().normalize().toString(),
                loaded.getRecentFiles().get(0), "recent file should round-trip");
        try (var files = Files.list(file.getParent())) {
            List<Path> leftovers = files.filter(path -> path.getFileName().toString().endsWith(".tmp")).toList();
            assertTrue(leftovers.isEmpty(), "settings save should not leave temporary files: " + leftovers);
        }
        Files.writeString(file, "broken=\\uZZZZ\n", StandardCharsets.UTF_8);
        AppSettings recovered = new AppSettings();
        assertTrue(recovered != null, "corrupt settings must not crash startup");
        System.out.println("settings round-trip and recovery ok");
    }

    private static void projectLimits(Path temp) throws Exception {
        Path folder = temp.resolve("projects");
        Files.createDirectories(folder);
        Path valid = folder.resolve("valid.jblocks");
        Block root = BlockFactory.newStarterProgram();
        BlockProjectIO.save(root, valid);
        Block loaded = BlockProjectIO.load(valid);
        assertTrue(loaded.type == BlockType.START, "saved project should load");
        try (var files = Files.list(folder)) {
            List<Path> leftovers = files.filter(path -> path.getFileName().toString().endsWith(".tmp")).toList();
            assertTrue(leftovers.isEmpty(), "project save should not leave temporary files: " + leftovers);
        }

        Path tooLarge = folder.resolve("too-large.jblocks");
        try (RandomAccessFile file = new RandomAccessFile(tooLarge.toFile(), "rw")) {
            file.setLength(BlockProjectIO.MAX_PROJECT_SIZE + 1);
        }
        expectIOException(() -> BlockProjectIO.loadProject(tooLarge), "oversized project should be rejected");

        Path future = folder.resolve("future.jblocks");
        Files.writeString(future, "{\"format\":\"java-visual-programming\",\"version\":2,"
                + "\"program\":{\"type\":\"START\"}}", StandardCharsets.UTF_8);
        expectIOException(() -> BlockProjectIO.loadProject(future), "newer format version should be rejected");

        Path wrongFormat = folder.resolve("wrong-format.jblocks");
        Files.writeString(wrongFormat, "{\"format\":\"other\",\"version\":1,"
                + "\"program\":{\"type\":\"START\"}}", StandardCharsets.UTF_8);
        expectIOException(() -> BlockProjectIO.loadProject(wrongFormat), "foreign format should be rejected");

        String deep = "[".repeat(300) + "0" + "]".repeat(300);
        try {
            MiniJson.parse(deep);
            throw new AssertionError("deep JSON should be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }
        System.out.println("project limits ok");
    }

    private static void runWorkspaces(Path temp) throws Exception {
        Path base = temp.resolve("run-base");
        Path stale = RunWorkspace.createIn(base);
        Path fresh = RunWorkspace.createIn(base);
        assertTrue(!stale.equals(fresh), "run workspaces should be unique");
        assertTrue(Files.isDirectory(stale) && Files.isDirectory(fresh), "run workspaces should exist");
        long old = System.currentTimeMillis() - Duration.ofDays(8).toMillis();
        Files.setLastModifiedTime(stale, java.nio.file.attribute.FileTime.fromMillis(old));
        RunWorkspace.cleanupStale(base, Duration.ofDays(7));
        assertTrue(!Files.exists(stale), "stale run workspace should be removed");
        assertTrue(Files.exists(fresh), "fresh run workspace should be retained");
        RunWorkspace.delete(fresh);
        assertTrue(!Files.exists(fresh), "run workspace should be deletable");
        System.out.println("run workspaces ok");
    }

    private static void expectIOException(ThrowingAction action, String message) throws Exception {
        try {
            action.run();
        } catch (IOException expected) {
            return;
        }
        throw new AssertionError(message);
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + ": expected [" + expected + "] but got [" + actual + "]");
        }
    }

    @FunctionalInterface
    private interface ThrowingAction {
        void run() throws Exception;
    }
}
