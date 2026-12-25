package cn.javacn.editor.core;

import java.io.InputStream;
import java.util.Properties;

/**
 * 应用身份信息。版本号的单一来源是 resources/version.properties；
 * 构建脚本也从同一文件读取版本，避免界面、JAR 与安装包版本不一致。
 */
public final class AppInfo {

    public static final String NAME = "Java Visual Programming";
    public static final String VERSION = loadVersion();

    private AppInfo() {
    }

    private static String loadVersion() {
        try (InputStream in = AppInfo.class.getResourceAsStream("/version.properties")) {
            if (in != null) {
                Properties properties = new Properties();
                properties.load(in);
                String value = properties.getProperty("version", "").trim();
                if (isValidVersion(value)) {
                    return value;
                }
            }
        } catch (Exception ignored) {
            // 继续尝试 JAR 清单
        }
        try {
            Package pkg = AppInfo.class.getPackage();
            String value = pkg == null ? null : pkg.getImplementationVersion();
            if (value != null && isValidVersion(value.trim())) {
                return value.trim();
            }
        } catch (Exception ignored) {
            // 使用开发版本号
        }
        return "0.0.0-dev";
    }

    public static boolean isValidVersion(String value) {
        return value != null && value.matches("\\d+(\\.\\d+){1,2}([+-][0-9A-Za-z.-]+)?");
    }
}
