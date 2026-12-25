package cn.javacn.editor.core;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 轻量级持久日志。用于记录启动信息、文件写入失败、编译/运行错误和未捕获异常，
 * 便于用户通过“帮助 → 打开日志文件夹”定位问题。日志只写入本机应用数据目录。
 */
public final class AppLog {

    private static final Object LOCK = new Object();
    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT);
    private static final long MAX_BYTES = longProperty("javacn.log.maxBytes", 2L * 1024 * 1024, 1024, 100L * 1024 * 1024);
    private static final int MAX_BACKUPS = intProperty("javacn.log.maxBackups", 5, 0, 50);
    private static final AtomicBoolean STARTUP_LOGGED = new AtomicBoolean();

    private static volatile Path directory;
    private static volatile Path logFile;
    private static volatile boolean failedToStderr;

    private AppLog() {
    }

    public static Path directory() {
        Path value = directory;
        if (value == null) {
            String override = System.getProperty("javacn.logDir", "").trim();
            if (!override.isEmpty()) {
                value = Path.of(override);
            } else {
                value = FileSupport.localAppDataDir().resolve("logs");
            }
            directory = value.toAbsolutePath().normalize();
        }
        return directory;
    }

    public static Path file() {
        Path value = logFile;
        if (value == null) {
            value = directory().resolve("app.log");
            logFile = value;
        }
        return value;
    }

    public static void initialize() {
        if (!STARTUP_LOGGED.compareAndSet(false, true)) {
            return;
        }
        info("Starting " + AppInfo.NAME + " " + AppInfo.VERSION
                + " (Java " + System.getProperty("java.version", "?")
                + ", " + System.getProperty("os.name", "?") + " "
                + System.getProperty("os.version", "?") + " " + System.getProperty("os.arch", "?") + ")");
        info("Application data: " + FileSupport.localAppDataDir() + "; settings: " + AppSettings.settingsDirectory());
    }

    public static void info(String message) {
        write("INFO", message, null);
    }

    public static void warn(String message) {
        write("WARN", message, null);
    }

    public static void warn(String message, Throwable error) {
        write("WARN", message, error);
    }

    public static void error(String message) {
        write("ERROR", message, null);
    }

    public static void error(String message, Throwable error) {
        write("ERROR", message, error);
    }

    public static String diagnostics() {
        StringBuilder out = new StringBuilder();
        out.append(AppInfo.NAME).append(' ').append(AppInfo.VERSION).append('\n');
        out.append("OS: ").append(System.getProperty("os.name", "?"))
                .append(' ').append(System.getProperty("os.version", "?"))
                .append(' ').append(System.getProperty("os.arch", "?")).append('\n');
        out.append("Java: ").append(System.getProperty("java.version", "?"))
                .append(" (").append(System.getProperty("java.vendor", "?")).append(")\n");
        out.append("Java home: ").append(System.getProperty("java.home", "?")).append('\n');
        out.append("Runtime max memory: ").append(Runtime.getRuntime().maxMemory() / (1024 * 1024)).append(" MB\n");
        out.append("Language: ").append(System.getProperty("user.language", "?")).append('\n');
        out.append("Settings: ").append(AppSettings.settingsDirectory()).append('\n');
        out.append("Local data: ").append(FileSupport.localAppDataDir()).append('\n');
        out.append("Logs: ").append(directory()).append('\n');
        out.append("Log file: ").append(file()).append('\n');
        return out.toString();
    }

    private static void write(String level, String message, Throwable error) {
        String safeMessage = flatten(message == null ? "" : message);
        StringBuilder entry = new StringBuilder(160);
        entry.append(LocalDateTime.now().format(TIMESTAMP))
                .append(' ').append(level)
                .append(" [").append(flatten(Thread.currentThread().getName())).append("] ")
                .append(safeMessage);
        if (error != null) {
            entry.append('\n').append(stackTrace(error));
        }
        entry.append('\n');
        synchronized (LOCK) {
            try {
                Files.createDirectories(directory());
            } catch (IOException e) {
                if (!failedToStderr) {
                    failedToStderr = true;
                    System.err.println("[AppLog] cannot write " + file() + ": " + e.getMessage());
                }
                return;
            }
            try {
                rotateIfNeeded(entry.length());
            } catch (IOException e) {
                if (!failedToStderr) {
                    failedToStderr = true;
                    System.err.println("[AppLog] cannot rotate " + file() + ": " + e.getMessage());
                }
            }
            try {
                Files.writeString(file(), entry, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                if (!failedToStderr) {
                    failedToStderr = true;
                    System.err.println("[AppLog] cannot write " + file() + ": " + e.getMessage());
                }
            }
        }
    }

    private static void rotateIfNeeded(long incomingChars) throws IOException {
        if (MAX_BACKUPS <= 0 || MAX_BYTES <= 0 || !Files.exists(file())) {
            return;
        }
        long incomingBytes = incomingChars * 3L;
        if (Files.size(file()) + incomingBytes <= MAX_BYTES) {
            return;
        }
        for (int i = MAX_BACKUPS - 1; i >= 1; i--) {
            Path source = indexedFile(i);
            if (Files.exists(source)) {
                Files.move(source, indexedFile(i + 1), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        Files.move(file(), indexedFile(1), StandardCopyOption.REPLACE_EXISTING);
    }

    private static Path indexedFile(int index) {
        return file().resolveSibling(file().getFileName().toString() + "." + index);
    }

    private static String stackTrace(Throwable error) {
        StringWriter buffer = new StringWriter();
        try (PrintWriter writer = new PrintWriter(buffer)) {
            error.printStackTrace(writer);
        }
        return buffer.toString().replace("\r\n", "\n").replace('\r', '\n').stripTrailing();
    }

    private static String flatten(String value) {
        return value.replace('\r', ' ').replace('\n', ' ').replaceAll("\\p{Cntrl}", " ");
    }

    private static long longProperty(String key, long fallback, long min, long max) {
        try {
            long value = Long.parseLong(System.getProperty(key, Long.toString(fallback)).trim());
            return Math.max(min, Math.min(max, value));
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static int intProperty(String key, int fallback, int min, int max) {
        try {
            int value = Integer.parseInt(System.getProperty(key, Integer.toString(fallback)).trim());
            return Math.max(min, Math.min(max, value));
        } catch (RuntimeException e) {
            return fallback;
        }
    }
}
