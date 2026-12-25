package cn.javacn.editor.dev;

import cn.javacn.editor.core.JavaCompilerService;
import cn.javacn.editor.core.Runner;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 验证运行器停止时能结束用户程序及其子进程，避免退出应用后残留后台进程。
 */
public final class BlockRunnerLifecycleSmoke {

    private static final Pattern CHILD_ID = Pattern.compile("child=(\\d+)");

    public static void main(String[] args) {
        Path base = null;
        Runner runner = null;
        long childPid = -1;
        int exitCode = 0;
        try {
            base = Files.createTempDirectory("jvp-runner-lifecycle-");
            Path source = base.resolve("Main.java");
            Path classes = base.resolve("classes");
            String program = """
                    import java.lang.ProcessBuilder;

                    public class Main {
                        public static void main(String[] args) throws Exception {
                            ProcessBuilder builder;
                            String os = System.getProperty("os.name", "").toLowerCase();
                            if (os.contains("win")) {
                                builder = new ProcessBuilder("cmd", "/c", "ping -n 60 127.0.0.1");
                            } else {
                                builder = new ProcessBuilder("sleep", "60");
                            }
                            Process child = builder.start();
                            System.out.println("child=" + child.pid());
                            System.out.flush();
                            Thread.sleep(60000);
                        }
                    }
                    """;
            Files.writeString(source, program, StandardCharsets.UTF_8);
            JavaCompilerService.CompileResult compiled = JavaCompilerService.compile(
                    source, null, StandardCharsets.UTF_8, classes);
            if (!compiled.success()) {
                throw new AssertionError("test program compile failed");
            }

            StringBuilder output = new StringBuilder();
            CountDownLatch childPrinted = new CountDownLatch(1);
            CountDownLatch exited = new CountDownLatch(1);
            Object lock = new Object();
            runner = new Runner();
            Runner.Listener listener = new Runner.Listener() {
                @Override
                public void onOutput(String text, boolean error) {
                    synchronized (lock) {
                        output.append(text);
                        if (CHILD_ID.matcher(output).find()) {
                            childPrinted.countDown();
                        }
                    }
                }

                @Override
                public void onExit(int code, boolean stopped) {
                    exited.countDown();
                }

                @Override
                public void onFailure(String message) {
                    synchronized (lock) {
                        output.append("[runner-error]").append(message);
                    }
                }
            };
            runner.start("Main", classes, List.of(classes), listener);
            if (!childPrinted.await(15, TimeUnit.SECONDS)) {
                throw new AssertionError("child process id was not printed; output=" + output);
            }
            String text;
            synchronized (lock) {
                text = output.toString();
            }
            Matcher matcher = CHILD_ID.matcher(text);
            if (!matcher.find()) {
                throw new AssertionError("could not parse child pid from: " + text);
            }
            childPid = Long.parseLong(matcher.group(1));
            waitUntilAlive(childPid, true);

            long before = System.nanoTime();
            runner.stopAndWait(2000);
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - before);
            if (!exited.await(8, TimeUnit.SECONDS)) {
                throw new AssertionError("runner did not report exit");
            }
            if (elapsedMs > 12000) {
                throw new AssertionError("stopAndWait took too long: " + elapsedMs + "ms");
            }
            waitUntilAlive(childPid, false);
            if (ProcessHandle.of(childPid).map(ProcessHandle::isAlive).orElse(false)) {
                throw new AssertionError("child process is still alive after stop: " + childPid);
            }
            System.out.println("runner lifecycle smoke passed");
        } catch (Throwable error) {
            error.printStackTrace();
            exitCode = 1;
        } finally {
            if (runner != null) {
                try {
                    runner.stopAndWait(1500);
                } catch (RuntimeException ignored) {
                }
            }
            if (childPid > 0) {
                ProcessHandle.of(childPid).ifPresent(handle -> {
                    try {
                        handle.destroyForcibly();
                    } catch (RuntimeException ignored) {
                    }
                });
            }
            if (base != null) {
                try {
                    JavaCompilerService.deleteRecursively(base);
                } catch (Exception ignored) {
                }
            }
        }
        System.exit(exitCode);
    }

    private static void waitUntilAlive(long pid, boolean alive) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            boolean current = ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false);
            if (current == alive) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("process " + pid + " alive=" + ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false)
                + ", expected alive=" + alive);
    }
}
