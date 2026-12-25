package cn.javacn.editor.dev;

import cn.javacn.editor.core.JavaCompilerService;
import cn.javacn.editor.core.Runner;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 验证打包运行时能在应用内编译并运行使用非桌面模块 API 的手写代码。
 */
public final class BlockFullRuntimeProbe {

    public static void main(String[] args) {
        try {
            run();
            System.out.println("full runtime probe passed");
            System.exit(0);
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }

    private static void run() throws Exception {
        String sourceText = """
                import java.net.http.HttpClient;
                import java.sql.Date;

                public class ApiProbe {
                    public static void main(String[] args) {
                        System.out.println("sql=" + Date.valueOf("2026-01-02"));
                        System.out.println("http=" + (HttpClient.newHttpClient() != null));
                    }
                }
                """;
        Path base = Path.of("build", "full-runtime-probe").toAbsolutePath();
        if (Files.exists(base)) {
            JavaCompilerService.deleteRecursively(base);
        }
        Path sourceDir = base.resolve("src");
        Path classes = base.resolve("classes");
        Files.createDirectories(sourceDir);
        Path source = sourceDir.resolve("ApiProbe.java");
        Files.writeString(source, sourceText, StandardCharsets.UTF_8);
        JavaCompilerService.CompileResult result = JavaCompilerService.compile(source, null,
                StandardCharsets.UTF_8, classes);
        if (!result.success()) {
            for (JavaCompilerService.DiagnosticInfo info : result.diagnostics()) {
                System.out.println(JavaCompilerService.formatDiagnostic(info));
            }
            throw new AssertionError("API source failed to compile in the bundled runtime");
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> output = new AtomicReference<>("");
        AtomicInteger exitCode = new AtomicInteger(-999);
        Runner runner = new Runner();
        runner.start("ApiProbe", base, List.of(classes), new Runner.Listener() {
            @Override
            public void onOutput(String text, boolean error) {
                output.updateAndGet(previous -> previous + text);
            }

            @Override
            public void onExit(int code, boolean stopped) {
                exitCode.set(code);
                latch.countDown();
            }

            @Override
            public void onFailure(String message) {
                output.updateAndGet(previous -> previous + message);
                latch.countDown();
            }
        });
        if (!latch.await(20, TimeUnit.SECONDS)) {
            runner.stop();
            throw new AssertionError("API probe timed out");
        }
        if (exitCode.get() != 0 || !output.get().contains("sql=2026-01-02")
                || !output.get().contains("http=true")) {
            throw new AssertionError("unexpected API probe output: exit=" + exitCode.get()
                    + " output=" + output.get());
        }
        System.out.println(output.get().strip());
    }
}
