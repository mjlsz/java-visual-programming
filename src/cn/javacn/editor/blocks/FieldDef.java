package cn.javacn.editor.blocks;

import cn.javacn.editor.i18n.I18n;

import java.util.Arrays;
import java.util.List;

/**
 * 积木上的可编辑字段定义。
 */
public record FieldDef(String key, FieldKind kind, String defaultText, String defaultKey,
                       List<FieldOption> options, int minWidth, int maxWidth) {

    public static FieldDef textI18n(String key, String defaultKey, int minWidth, int maxWidth) {
        return new FieldDef(key, FieldKind.TEXT, null, defaultKey, List.of(), minWidth, maxWidth);
    }

    public static FieldDef textLiteral(String key, String defaultText, int minWidth, int maxWidth) {
        return new FieldDef(key, FieldKind.TEXT, defaultText, null, List.of(), minWidth, maxWidth);
    }

    public static FieldDef number(String key, String defaultText, int minWidth, int maxWidth) {
        return new FieldDef(key, FieldKind.NUMBER, defaultText, null, List.of(), minWidth, maxWidth);
    }

    public static FieldDef dropdown(String key, String defaultValue, FieldOption... options) {
        List<FieldOption> list = Arrays.asList(options);
        return new FieldDef(key, FieldKind.DROPDOWN, defaultValue, null, list, 0, 0);
    }

    public String defaultValue() {
        return defaultKey != null ? I18n.t(defaultKey) : defaultText;
    }
}
