package cn.javacn.editor.core;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/**
 * 用户程序的临时编译/运行目录。每次编译使用唯一目录，避免多个应用实例互相覆盖；
 * 异常退出遗留的目录在下次启动时按时间清理。
 */
public final class RunWorkspace {

    private static final String PREFIX = "run-";

    private RunWorkspace() {
    }

    public static Path root() {
        return FileSupport.localAppDataDir().resolve("blocks-run");
    }

    public static Path create() throws IOException {
        return createIn(root());
    }

    public static Path createIn(Path base) throws IOException {
        Files.createDirectories(base);
        return Files.createTempDirectory(base, PREFIX);
    }

    public static void delete(Path directory) {
        if (directory == null) {
            return;
        }
        try {
            JavaCompilerService.deleteRecursively(directory);
        } catch (IOException error) {
            AppLog.warn("Could not delete run workspace: " + directory, error);
        }
    }

    public static void cleanupStale(Duration maxAge) {
        cleanupStale(root(), maxAge);
    }

    public static void cleanupStale(Path base, Duration maxAge) {
        if (!Files.isDirectory(base)) {
            return;
        }
        long cutoff = System.currentTimeMillis() - Math.max(0L, maxAge.toMillis());
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(base, PREFIX + "*")) {
            for (Path entry : entries) {
                try {
                    if (Files.isDirectory(entry)
                            && Files.getLastModifiedTime(entry).toMillis() < cutoff) {
                        delete(entry);
                    }
                } catch (IOException error) {
                    AppLog.warn("Could not inspect run workspace: " + entry, error);
                }
            }
        } catch (IOException error) {
            AppLog.warn("Could not clean stale run workspaces", error);
        }
    }
}
