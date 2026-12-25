package cn.javacn.editor.i18n;

import cn.javacn.editor.core.AppLog;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 中英双语支持。界面文案放在 resources/i18n/messages_*.properties 中，
 * 切换语言时通过重建主窗口应用新的语言（已打开的文件与项目保持不变）。
 */
public final class I18n {

    public enum Language {
        ZH("zh", "简体中文", Locale.SIMPLIFIED_CHINESE),
        EN("en", "English", Locale.ENGLISH);

        private final String code;
        private final String displayName;
        private final Locale locale;

        Language(String code, String displayName, Locale locale) {
            this.code = code;
            this.displayName = displayName;
            this.locale = locale;
        }

        public String code() {
            return code;
        }

        public String displayName() {
            return displayName;
        }

        public Locale locale() {
            return locale;
        }

        public static Language fromCode(String code) {
            if (code != null && code.equalsIgnoreCase("en")) {
                return EN;
            }
            return ZH;
        }
    }

    private static volatile Language language = Language.ZH;
    private static final Map<String, String> ZH = load("zh");
    private static final Map<String, String> EN = load("en");
    private static final Set<String> MISSING_KEYS = ConcurrentHashMap.newKeySet();

    private I18n() {
    }

    private static Map<String, String> load(String code) {
        Map<String, String> map = new LinkedHashMap<>();
        String resource = "/i18n/messages_" + code + ".properties";
        try (InputStream in = I18n.class.getResourceAsStream(resource)) {
            if (in == null) {
                AppLog.warn("Missing i18n resource: " + resource);
                return map;
            }
            Properties properties = new Properties();
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
            for (String name : properties.stringPropertyNames()) {
                map.put(name, properties.getProperty(name));
            }
        } catch (IOException e) {
            AppLog.warn("Failed to load i18n resource " + resource, e);
        }
        return map;
    }

    public static void setLanguage(Language newLanguage) {
        if (newLanguage != null) {
            language = newLanguage;
        }
    }

    public static Language getLanguage() {
        return language;
    }

    public static Locale locale() {
        return language.locale();
    }

    public static String t(String key) {
        Map<String, String> primary = language == Language.EN ? EN : ZH;
        String value = primary.get(key);
        if (value == null) {
            value = ZH.get(key);
        }
        if (value == null) {
            if (MISSING_KEYS.add(key)) {
                AppLog.warn("Missing i18n key: " + key);
            }
            return key;
        }
        return value;
    }

    /**
     * 使用 {0}、{1} 等占位符格式化文案，避免 MessageFormat 对单引号做转义。
     */
    public static String f(String key, Object... args) {
        String value = t(key);
        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                value = value.replace("{" + i + "}", args[i] == null ? "" : args[i].toString());
            }
        }
        return value;
    }
}
