package cn.javacn.editor.core;

import cn.javacn.editor.i18n.I18n;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * 使用 JDK 自带的 Java 编译器（javax.tools）在进程内编译，中文诊断信息可直接收集，
 * 打包后的运行时只需包含 jdk.compiler 模块，无需用户另外安装 JDK。
 */
public final class JavaCompilerService {

    public enum Kind {
        ERROR("compiler.kind.error"),
        WARNING("compiler.kind.warning"),
        INFO("compiler.kind.info");

        private final String labelKey;

        Kind(String labelKey) {
            this.labelKey = labelKey;
        }

        public String label() {
            return I18n.t(labelKey);
        }
    }

    public record DiagnosticInfo(Path file, long line, long column, String message, Kind kind) {
        public String fileName() {
            return file == null ? I18n.t("compiler.unknownFile") : FileSupport.fileName(file);
        }
    }

    public record CompileResult(boolean success, List<DiagnosticInfo> diagnostics, String otherOutput,
                                long elapsedMs, Path outputDir, String fatalMessage) {
        public long errorCount() {
            return diagnostics.stream().filter(d -> d.kind() == Kind.ERROR).count();
        }

        public long warningCount() {
            return diagnostics.stream().filter(d -> d.kind() == Kind.WARNING).count();
        }

        public static CompileResult fatal(String message) {
            return new CompileResult(false,
                    List.of(new DiagnosticInfo(null, 1, 1, message, Kind.ERROR)),
                    "", 0, null, message);
        }
    }

    private JavaCompilerService() {
    }

    public static Path buildDir(Path source, Path projectRoot) {
        if (projectRoot != null) {
            return projectRoot.resolve(".javacn-build").resolve("classes");
        }
        String key = FileSupport.shortHash(source.toAbsolutePath().normalize().toString());
        return FileSupport.localAppDataDir().resolve("build").resolve(key).resolve("classes");
    }

    public static CompileResult compile(Path source, Path projectRoot, Charset charset, Path outputDir) {
        long begin = System.nanoTime();
        if (source == null || !Files.isRegularFile(source)) {
            return CompileResult.fatal(I18n.t("compiler.noSource"));
        }
        if (!FileSupport.isJavaFile(source)) {
            return CompileResult.fatal(I18n.t("compiler.notJava"));
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            return CompileResult.fatal(I18n.t("compiler.noCompiler"));
        }
        try {
            deleteRecursively(outputDir);
            Files.createDirectories(outputDir);
        } catch (IOException e) {
            return CompileResult.fatal(I18n.f("compiler.prepareOutput", e.getMessage()));
        }
        Path root = projectRoot != null ? projectRoot : source.toAbsolutePath().getParent();
        if (root == null) {
            root = source.toAbsolutePath().getParent();
        }
        DiagnosticCollector<JavaFileObject> collector = new DiagnosticCollector<>();
        StringWriter extraOutput = new StringWriter();
        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(
                collector, I18n.locale(), charset)) {
            fileManager.setLocation(StandardLocation.CLASS_OUTPUT, List.of(outputDir.toFile()));
            if (root != null) {
                fileManager.setLocation(StandardLocation.SOURCE_PATH, List.of(root.toFile()));
            }
            List<File> classpath = new ArrayList<>();
            for (Path entry : classpath(projectRoot, outputDir)) {
                classpath.add(entry.toFile());
            }
            if (!classpath.isEmpty()) {
                fileManager.setLocation(StandardLocation.CLASS_PATH, classpath);
            }
            Iterable<? extends JavaFileObject> units = fileManager.getJavaFileObjectsFromFiles(List.of(source.toFile()));
            List<String> options = new ArrayList<>();
            options.add("-encoding");
            options.add(charset.name());
            // 关闭注解处理器，避免项目 classpath 中的第三方处理器在编译期间执行代码。
            options.add("-proc:none");
            JavaCompiler.CompilationTask task = compiler.getTask(
                    extraOutput, fileManager, collector, options, null, units);
            task.setLocale(I18n.locale());
            boolean success = Boolean.TRUE.equals(task.call());
            List<DiagnosticInfo> diagnostics = new ArrayList<>();
            for (Diagnostic<? extends JavaFileObject> diagnostic : collector.getDiagnostics()) {
                diagnostics.add(toInfo(diagnostic, source));
            }
            if (!success && diagnostics.stream().noneMatch(d -> d.kind() == Kind.ERROR)) {
                diagnostics.add(new DiagnosticInfo(source, 1, 1, I18n.t("compiler.noDetails"), Kind.ERROR));
            }
            diagnostics.sort(Comparator
                    .comparing((DiagnosticInfo d) -> d.kind() == Kind.ERROR ? 0 : d.kind() == Kind.WARNING ? 1 : 2)
                    .thenComparingLong(DiagnosticInfo::line));
            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - begin);
            return new CompileResult(success, diagnostics, extraOutput.toString().trim(), elapsed, outputDir, null);
        } catch (Exception e) {
            String message = e.getMessage();
            if (message == null || message.isBlank()) {
                message = e.getClass().getSimpleName();
            }
            return CompileResult.fatal(I18n.f("compiler.exception", message));
        }
    }

    private static DiagnosticInfo toInfo(Diagnostic<? extends JavaFileObject> diagnostic, Path fallbackSource) {
        Path file = fallbackSource;
        JavaFileObject sourceObject = diagnostic.getSource();
        if (sourceObject != null) {
            try {
                URI uri = sourceObject.toUri();
                if ("file".equalsIgnoreCase(uri.getScheme())) {
                    file = Path.of(uri);
                }
            } catch (Exception ignored) {
                // 保留默认文件
            }
        }
        Kind kind;
        if (diagnostic.getKind() == Diagnostic.Kind.ERROR) {
            kind = Kind.ERROR;
        } else if (diagnostic.getKind() == Diagnostic.Kind.WARNING
                || diagnostic.getKind() == Diagnostic.Kind.MANDATORY_WARNING) {
            kind = Kind.WARNING;
        } else {
            kind = Kind.INFO;
        }
        String message = diagnostic.getMessage(I18n.locale());
        if (message == null) {
            message = "";
        }
        message = message.replaceAll("\\s+", " ").trim();
        long line = Math.max(1, diagnostic.getLineNumber());
        long column = Math.max(1, diagnostic.getColumnNumber());
        return new DiagnosticInfo(file, line, column, message, kind);
    }

    /**
     * 运行时类路径：编译输出目录 + 项目 lib 目录下的全部 jar。
     */
    public static List<Path> classpath(Path projectRoot, Path outputDir) {
        List<Path> entries = new ArrayList<>();
        if (outputDir != null) {
            entries.add(outputDir);
        }
        if (projectRoot != null) {
            Path lib = projectRoot.resolve("lib");
            if (Files.isDirectory(lib)) {
                try (Stream<Path> stream = Files.list(lib)) {
                    stream.filter(p -> Files.isRegularFile(p)
                                    && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                            .sorted()
                            .forEach(entries::add);
                } catch (IOException ignored) {
                    // lib 目录不可读时忽略
                }
            }
        }
        return entries;
    }

    public static List<Path> runtimeClasspath(Path projectRoot, Path outputDir) {
        return classpath(projectRoot, outputDir);
    }

    public static String formatDiagnostic(DiagnosticInfo info) {
        String location = info.fileName() + ":" + info.line();
        return I18n.f("compiler.format", location, info.kind().label(), info.message());
    }

    public static void deleteRecursively(Path path) throws IOException {
        if (path == null || !Files.exists(path)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(path)) {
            List<Path> paths = new ArrayList<>();
            walk.sorted(Comparator.reverseOrder()).forEach(paths::add);
            for (Path p : paths) {
                Files.deleteIfExists(p);
            }
        }
    }
}
