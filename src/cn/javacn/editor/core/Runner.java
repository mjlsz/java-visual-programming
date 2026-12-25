package cn.javacn.editor.core;

import cn.javacn.editor.i18n.I18n;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 用户程序的运行进程。使用独立线程读取标准输出/错误，并支持向程序标准输入发送内容。
 */
public final class Runner {

    public interface Listener {
        void onOutput(String text, boolean error);

        void onExit(int exitCode, boolean stopped);

        void onFailure(String message);
    }

    private volatile Process process;
    private Writer inputWriter;
    private volatile boolean stopping;
    private volatile boolean running;
    private final AtomicBoolean exitNotified = new AtomicBoolean(false);
    private volatile Listener listener;
    private List<Thread> readerThreads = new ArrayList<>();

    public boolean isRunning() {
        return running;
    }

    public void start(String mainClass, Path workingDirectory, List<Path> classpath, Listener listener) throws IOException {
        if (running) {
            throw new IOException(I18n.t("runner.alreadyRunning"));
        }
        this.listener = listener;
        this.stopping = false;
        this.exitNotified.set(false);
        Path javaExe = findJavaExecutable();
        List<String> command = new ArrayList<>();
        command.add(javaExe.toString());
        command.add("-Dfile.encoding=UTF-8");
        command.add("-Dstdout.encoding=UTF-8");
        command.add("-Dstderr.encoding=UTF-8");
        command.add("-Dstdin.encoding=UTF-8");
        command.add("-cp");
        StringBuilder cp = new StringBuilder();
        for (Path path : classpath) {
            if (cp.length() > 0) {
                cp.append(File.pathSeparatorChar);
            }
            cp.append(path.toAbsolutePath());
        }
        command.add(cp.toString());
        command.add(mainClass);

        ProcessBuilder builder = new ProcessBuilder(command);
        if (workingDirectory != null && Files.isDirectory(workingDirectory)) {
            builder.directory(workingDirectory.toFile());
        }
        builder.redirectErrorStream(false);
        process = builder.start();
        running = true;
        inputWriter = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));

        Thread stdoutThread = readerThread(process.getInputStream(), false, "程序输出读取线程");
        Thread stderrThread = readerThread(process.getErrorStream(), true, "程序错误读取线程");
        readerThreads = new ArrayList<>();
        readerThreads.add(stdoutThread);
        readerThreads.add(stderrThread);
        stdoutThread.start();
        stderrThread.start();

        Thread waiter = new Thread(() -> {
            int code = -1;
            try {
                code = process.waitFor();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            for (Thread reader : readerThreads) {
                try {
                    reader.join(800);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            running = false;
            closeQuietly(inputWriter);
            if (exitNotified.compareAndSet(false, true) && this.listener != null) {
                this.listener.onExit(code, stopping);
            }
        }, "程序结束等待线程");
        waiter.setDaemon(true);
        waiter.start();
    }

    private Thread readerThread(InputStream stream, boolean error, String name) {
        Thread thread = new Thread(() -> {
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                char[] buffer = new char[2048];
                int read;
                while ((read = reader.read(buffer)) >= 0) {
                    if (read > 0 && listener != null) {
                        listener.onOutput(new String(buffer, 0, read), error);
                    }
                }
            } catch (IOException e) {
                if (!stopping && listener != null) {
                    listener.onFailure(I18n.f("runner.readFailed", e.getMessage()));
                }
            }
        }, name);
        thread.setDaemon(true);
        return thread;
    }

    public void sendInput(String text) throws IOException {
        if (!running || inputWriter == null) {
            throw new IOException(I18n.t("runner.noProgram"));
        }
        inputWriter.write(text == null ? "" : text);
        inputWriter.write('\n');
        inputWriter.flush();
    }

    public void stop() {
        Thread killer = new Thread(() -> {
            stopAndWait(700);
        }, "程序停止线程");
        killer.setDaemon(true);
        killer.start();
    }

    /**
     * 停止用户程序并等待其退出；同时尽力终止它启动的子进程。
     * 应用退出前使用此方法，避免后台子进程残留。
     */
    public void stopAndWait(long graceMillis) {
        Process p = process;
        if (p == null) {
            running = false;
            return;
        }
        stopping = true;
        List<ProcessHandle> descendants = descendants(p);
        destroy(p, false);
        for (ProcessHandle child : descendants) {
            destroy(child, false);
        }
        try {
            if (!p.waitFor(Math.max(0L, graceMillis), TimeUnit.MILLISECONDS)) {
                destroy(p, true);
                for (ProcessHandle child : descendants) {
                    destroy(child, true);
                }
                p.waitFor(2, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            destroy(p, true);
            for (ProcessHandle child : descendants) {
                destroy(child, true);
            }
        }
        // 即使主进程先退出，也清理仍然存活的子进程。
        for (ProcessHandle child : descendants) {
            if (child.isAlive()) {
                destroy(child, true);
            }
        }
        closeQuietly(inputWriter);
    }

    private static List<ProcessHandle> descendants(Process process) {
        try {
            return process.toHandle().descendants().toList();
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private static void destroy(Process process, boolean force) {
        try {
            if (force) {
                process.destroyForcibly();
            } else {
                process.destroy();
            }
        } catch (RuntimeException ignored) {
            // 进程可能已经退出
        }
    }

    private static void destroy(ProcessHandle handle, boolean force) {
        try {
            if (force) {
                handle.destroyForcibly();
            } else {
                handle.destroy();
            }
        } catch (RuntimeException ignored) {
            // 进程可能已经退出
        }
    }

    public void dispose() {
        stop();
    }

    /**
     * 优先使用 javaw.exe，避免从图形界面启动子进程时弹出黑色控制台窗口；
     * 其标准输入输出被重定向后仍可正常通过管道读写。
     */
    private static Path findJavaExecutable() {
        String home = System.getProperty("java.home");
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        if (home != null && !home.isBlank()) {
            Path bin = Path.of(home, "bin");
            if (windows) {
                Path javaw = bin.resolve("javaw.exe");
                if (Files.isRegularFile(javaw)) {
                    return javaw;
                }
            }
            Path java = bin.resolve(windows ? "java.exe" : "java");
            if (Files.isRegularFile(java)) {
                return java;
            }
        }
        return Path.of(windows ? "javaw.exe" : "java");
    }

    private static void closeQuietly(Writer writer) {
        if (writer != null) {
            try {
                writer.close();
            } catch (IOException ignored) {
            }
        }
    }
}
