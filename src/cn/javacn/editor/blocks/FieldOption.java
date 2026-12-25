package cn.javacn.editor.blocks;

import cn.javacn.editor.i18n.I18n;

/**
 * 下拉字段的一个选项。值用于代码生成，显示文字用于界面。
 */
public record FieldOption(String value, String labelKey, String literalLabel) {

    public static FieldOption literal(String value) {
        return new FieldOption(value, null, value);
    }

    public static FieldOption i18n(String value, String labelKey) {
        return new FieldOption(value, labelKey, null);
    }

    public String display() {
        return labelKey != null ? I18n.t(labelKey) : literalLabel;
    }
}
