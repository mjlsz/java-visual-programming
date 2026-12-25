package cn.javacn.editor.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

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

    private I18n() {
    }

    private static Map<String, String> load(String code) {
        Map<String, String> map = new LinkedHashMap<>();
        String resource = "/i18n/messages_" + code + ".properties";
        try (InputStream in = I18n.class.getResourceAsStream(resource)) {
            if (in == null) {
                System.err.println("[i18n] missing resource: " + resource);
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
            System.err.println("[i18n] failed to load " + resource + ": " + e.getMessage());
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
            System.err.println("[i18n] missing key: " + key);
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
