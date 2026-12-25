package cn.javacn.editor.core;

import cn.javacn.editor.i18n.I18n;

/**
 * 代码大纲中的一个条目。
 */
public record OutlineItem(Kind kind, String name, String detail, int line, int depth) {

    public enum Kind {
        CLASS("outline.badge.class", "outline.kind.class"),
        INTERFACE("outline.badge.interface", "outline.kind.interface"),
        ENUM("outline.badge.enum", "outline.kind.enum"),
        RECORD("outline.badge.record", "outline.kind.record"),
        METHOD("outline.badge.method", "outline.kind.method"),
        CONSTRUCTOR("outline.badge.constructor", "outline.kind.constructor");

        private final String badgeKey;
        private final String displayNameKey;

        Kind(String badgeKey, String displayNameKey) {
            this.badgeKey = badgeKey;
            this.displayNameKey = displayNameKey;
        }

        public String badge() {
            return I18n.t(badgeKey);
        }

        public String displayName() {
            return I18n.t(displayNameKey);
        }
    }
}
