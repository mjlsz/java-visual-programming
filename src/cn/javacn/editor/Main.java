package cn.javacn.editor;

import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.core.AppLog;
import cn.javacn.editor.core.RunWorkspace;
import cn.javacn.editor.ui.ErrorReporting;
import cn.javacn.editor.ui.BlocksFrame;
import cn.javacn.editor.ui.MainFrame;

import javax.swing.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Java 图形化编程启动入口。默认打开积木式图形化编程窗口；
 * 传入 --code-editor 时仍可打开旧的 Java 文本代码编辑器（开发用）。
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        Locale.setDefault(Locale.SIMPLIFIED_CHINESE);
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        AppLog.initialize();
        ErrorReporting.install();
        RunWorkspace.cleanupStale(Duration.ofDays(7));

        List<Path> paths = new ArrayList<>();
        boolean codeEditor = false;
        for (String arg : args) {
            if (arg == null || arg.isBlank()) {
                continue;
            }
            if ("--code-editor".equals(arg)) {
                codeEditor = true;
                continue;
            }
            if (arg.startsWith("--")) {
                continue;
            }
            try {
                Path path = Path.of(arg).toAbsolutePath().normalize();
                if (Files.exists(path)) {
                    paths.add(path);
                } else {
                    AppLog.warn("Ignoring missing command-line path: " + path);
                }
            } catch (RuntimeException error) {
                AppLog.warn("Invalid command-line path: " + arg, error);
            }
        }
        if (!paths.isEmpty()) {
            AppLog.info("Command-line paths: " + paths.size());
        }

        final boolean openCodeEditor = codeEditor;
        SwingUtilities.invokeLater(() -> {
            try {
                AppSettings settings = new AppSettings();
                if (openCodeEditor) {
                    MainFrame frame = new MainFrame(settings);
                    frame.setVisible(true);
                    frame.restoreWorkspace(paths);
                    AppLog.info("Legacy code editor UI started");
                    return;
                }
                BlocksFrame frame = new BlocksFrame(settings);
                frame.setVisible(true);
                for (Path path : paths) {
                    if (path != null && Files.isRegularFile(path)
                            && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jblocks")) {
                        frame.openProgramFile(path);
                        break;
                    }
                }
                AppLog.info("Blocks UI started");
            } catch (Throwable error) {
                ErrorReporting.reportStartupFailure(error);
                System.exit(1);
            }
        });
    }
}
