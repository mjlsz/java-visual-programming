package cn.javacn.editor.ui;

import cn.javacn.editor.core.JavaLanguage;

import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.Color;
import java.util.EnumMap;
import java.util.Map;

/**
 * 把 JavaLanguage 扫描出的记号应用到 StyledDocument 上。
 */
public final class JavaHighlighter {

    private JavaHighlighter() {
    }

    public static void apply(StyledDocument document, String text, Theme theme) {
        int length = document.getLength();
        if (length != text.length()) {
            return;
        }
        SimpleAttributeSet plain = new SimpleAttributeSet();
        StyleConstants.setForeground(plain, theme.editorFg);
        StyleConstants.setBold(plain, false);
        StyleConstants.setItalic(plain, false);
        document.setCharacterAttributes(0, length, plain, true);
        if (length == 0 || length > 600_000) {
            return;
        }
        JavaLanguage.ScanResult result = JavaLanguage.scan(text);
        Map<JavaLanguage.TokenKind, SimpleAttributeSet> styles = new EnumMap<>(JavaLanguage.TokenKind.class);
        styles.put(JavaLanguage.TokenKind.KEYWORD, style(theme.syntaxKeyword, true, false));
        styles.put(JavaLanguage.TokenKind.TYPE, style(theme.syntaxType, false, false));
        styles.put(JavaLanguage.TokenKind.METHOD, style(theme.syntaxMethod, false, false));
        styles.put(JavaLanguage.TokenKind.STRING, style(theme.syntaxString, false, false));
        styles.put(JavaLanguage.TokenKind.NUMBER, style(theme.syntaxNumber, false, false));
        styles.put(JavaLanguage.TokenKind.COMMENT, style(theme.syntaxComment, false, true));
        styles.put(JavaLanguage.TokenKind.JAVADOC, style(theme.syntaxComment, false, true));
        styles.put(JavaLanguage.TokenKind.ANNOTATION, style(theme.syntaxAnnotation, false, false));
        styles.put(JavaLanguage.TokenKind.CONSTANT, style(theme.syntaxConstant, false, false));
        for (JavaLanguage.Token token : result.tokens()) {
            SimpleAttributeSet style = styles.get(token.kind());
            if (style == null) {
                continue;
            }
            int start = Math.max(0, token.start());
            int end = Math.min(length, token.end());
            if (end > start) {
                document.setCharacterAttributes(start, end - start, style, true);
            }
        }
    }

    private static SimpleAttributeSet style(Color color, boolean bold, boolean italic) {
        SimpleAttributeSet set = new SimpleAttributeSet();
        StyleConstants.setForeground(set, color);
        StyleConstants.setBold(set, bold);
        StyleConstants.setItalic(set, italic);
        return set;
    }
}
