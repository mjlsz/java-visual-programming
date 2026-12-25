package cn.javacn.editor.ui;

import cn.javacn.editor.core.AppLog;
import cn.javacn.editor.i18n.I18n;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 统一处理未捕获异常与启动失败。所有错误先写入持久日志，再在可能时向用户显示可操作提示。
 */
public final class ErrorReporting {

    private static final AtomicBoolean DIALOG_OPEN = new AtomicBoolean(false);
    private static volatile boolean shuttingDown;

    private ErrorReporting() {
    }

    public static void install() {
        Thread.setDefaultUncaughtExceptionHandler(ErrorReporting::handleUncaught);
    }

    public static void setShuttingDown(boolean value) {
        shuttingDown = value;
    }

    private static void handleUncaught(Thread thread, Throwable error) {
        String threadName = thread == null ? "unknown" : thread.getName();
        AppLog.error("Uncaught exception in thread " + threadName, error);
        if (shuttingDown || GraphicsEnvironment.isHeadless()) {
            return;
        }
        if (SwingUtilities.isEventDispatchThread()) {
            showError(error, false);
        } else {
            SwingUtilities.invokeLater(() -> showError(error, false));
        }
    }

    /**
     * 在调用线程（通常是 EDT）同步显示启动失败提示，以便调用方在返回后安全退出。
     */
    public static void reportStartupFailure(Throwable error) {
        AppLog.error("Startup failed", error);
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }
        showError(error, true);
    }

    private static void showError(Throwable error, boolean startup) {
        if (shuttingDown || !DIALOG_OPEN.compareAndSet(false, true)) {
            return;
        }
        try {
            String titleKey = startup ? "dialog.startupErrorTitle" : "dialog.unexpectedErrorTitle";
            String messageKey = startup ? "dialog.startupErrorMessage" : "dialog.unexpectedErrorMessage";
            String message = I18n.f(messageKey, friendlyMessage(error), AppLog.file().toString());
            JOptionPane.showMessageDialog(null, message, I18n.t(titleKey), JOptionPane.ERROR_MESSAGE);
        } catch (Throwable ignored) {
            // 错误提示本身失败时不能再次抛出，日志中已有原始异常。
        } finally {
            DIALOG_OPEN.set(false);
        }
    }

    public static String friendlyMessage(Throwable error) {
        if (error == null) {
            return "";
        }
        String message = error.getMessage();
        if (message == null || message.isBlank()) {
            return error.getClass().getSimpleName();
        }
        return message;
    }
}
