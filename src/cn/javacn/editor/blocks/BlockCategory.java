package cn.javacn.editor.blocks;

import cn.javacn.editor.i18n.I18n;

/**
 * 积木分类。
 */
public enum BlockCategory {
    START("blocks.cat.start"),
    OUTPUT("blocks.cat.output"),
    INPUT("blocks.cat.input"),
    VARIABLE("blocks.cat.variables"),
    CONTROL("blocks.cat.control"),
    OPERATOR("blocks.cat.operators"),
    JAVA("blocks.cat.java");

    private final String labelKey;

    BlockCategory(String labelKey) {
        this.labelKey = labelKey;
    }

    public String label() {
        return I18n.t(labelKey);
    }
}
