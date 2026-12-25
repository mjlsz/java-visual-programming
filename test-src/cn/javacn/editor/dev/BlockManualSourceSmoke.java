package cn.javacn.editor.dev;

import cn.javacn.editor.core.JavaCompilerService;
import cn.javacn.editor.core.JavaLanguage;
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
 * 验证手写 Java 源码的主类识别、源文件名、包名、嵌套类和多个顶层类。
 */
public final class BlockManualSourceSmoke {

    public static void main(String[] args) {
        try {
            run();
            System.out.println("manual Java source smoke test passed.");
            System.exit(0);
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }

    private static void run() throws Exception {
        if (JavaLanguage.runnableSource("public class NoMain { }") != null) {
            throw new AssertionError("source without main should not be runnable");
        }

        String simple = """
                import java.util.Scanner;

                public class HelloManual {
                    public static void main(String[] args) {
                        System.out.println("manual-simple-ok");
                    }
                }
                """;
        JavaLanguage.RunnableSource info = JavaLanguage.runnableSource(simple);
        assertTrue(info != null && "HelloManual.java".equals(info.fileName())
                && "HelloManual".equals(info.mainClass()), "simple source info wrong: " + info);
        compileAndRun("simple", "HelloManual.java", simple, "HelloManual", "manual-simple-ok");
        System.out.println("simple class ok");

        String commented = """
                // public class Fake { public static void main(String[] args) { } }
                // String snippet = "public static void main(String[] args)";
                public class RealMain {
                    public static void main(String[] args) {
                        System.out.println("manual-comment-ok");
                    }
                }
                """;
        info = JavaLanguage.runnableSource(commented);
        assertTrue(info != null && "RealMain.java".equals(info.fileName())
                && "RealMain".equals(info.mainClass()), "comment handling failed: " + info);
        compileAndRun("comment", "RealMain.java", commented, "RealMain", "manual-comment-ok");
        System.out.println("comment masking ok");

        String packagedNested = """
                package demo;

                public class Outer {
                    public static class Inner {
                        public static void main(String[] args) {
                            System.out.println("manual-nested-ok");
                        }
                    }
                }
                """;
        info = JavaLanguage.runnableSource(packagedNested);
        assertTrue(info != null && "Outer.java".equals(info.fileName())
                && "demo.Outer$Inner".equals(info.mainClass()), "packaged nested info wrong: " + info);
        compileAndRun("nested", "Outer.java", packagedNested, "demo.Outer$Inner", "manual-nested-ok");
        System.out.println("nested package class ok");

        String multiClass = """
                public class Helper {
                    public static String message() {
                        return "manual-multi-ok";
                    }
                }

                class Runner {
                    public static void main(String[] args) {
                        System.out.println(Helper.message());
                    }
                }
                """;
        info = JavaLanguage.runnableSource(multiClass);
        assertTrue(info != null && "Helper.java".equals(info.fileName())
                && "Runner".equals(info.mainClass()), "multi-class info wrong: " + info);
        compileAndRun("multi", "Helper.java", multiClass, "Runner", "manual-multi-ok");
        System.out.println("multiple top-level classes ok");
    }

    private static void compileAndRun(String name, String fileName, String sourceText,
                                      String mainClass, String expected) throws Exception {
        Path base = Path.of("build", "manual-source-smoke", name).toAbsolutePath();
        if (Files.exists(base)) {
            JavaCompilerService.deleteRecursively(base);
        }
        Path sourceDir = base.resolve("src");
        Path classes = base.resolve("classes");
        Files.createDirectories(sourceDir);
        Path source = sourceDir.resolve(fileName);
        Files.writeString(source, sourceText, StandardCharsets.UTF_8);
        JavaCompilerService.CompileResult result = JavaCompilerService.compile(source, null,
                StandardCharsets.UTF_8, classes);
        if (!result.success()) {
            for (JavaCompilerService.DiagnosticInfo diagnostic : result.diagnostics()) {
                System.out.println(JavaCompilerService.formatDiagnostic(diagnostic));
            }
            throw new AssertionError("manual source did not compile: " + name);
        }

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> output = new AtomicReference<>("");
        AtomicInteger exitCode = new AtomicInteger(-999);
        Runner runner = new Runner();
        runner.start(mainClass, base, List.of(classes), new Runner.Listener() {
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
            throw new AssertionError("manual source timed out: " + name);
        }
        if (exitCode.get() != 0 || !output.get().contains(expected)) {
            throw new AssertionError("unexpected manual run result for " + name + ": exit="
                    + exitCode.get() + " output=" + output.get());
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
