package cn.javacn.editor.ui;

import cn.javacn.editor.core.JavaLanguage;
import cn.javacn.editor.i18n.I18n;

import javax.swing.*;
import javax.swing.event.CaretEvent;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Element;
import javax.swing.text.Highlighter;
import javax.swing.text.JTextComponent;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import javax.swing.text.TabSet;
import javax.swing.text.TabStop;
import javax.swing.undo.CompoundEdit;
import javax.swing.undo.UndoManager;
import javax.swing.undo.UndoableEdit;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 代码编辑区：行号、语法高亮、当前行、括号匹配、错误行标记、自动缩进、
 * 自动配对、注释切换、撤销重做、查找替换、自动补全和右键菜单。
 */
public final class CodeEditor extends JPanel {

    public interface Listener {
        void onEditorChanged(CodeEditor editor);

        void onCaretChanged(CodeEditor editor, int line, int column);
    }

    private static final int TAB_SIZE = 4;
    private static final String[] OPEN_BRACKETS = {"{", "(", "["};
    private static final String[] CLOSE_BRACKETS = {"}", ")", "]"};

    private final NoWrapTextPane textPane;
    private final StyledDocument document;
    private final UndoManager undoManager = new UndoManager();
    private final JScrollPane scrollPane;
    private final LineNumberGutter gutter;
    private final Timer highlightTimer;
    private final List<Object> diagnosticTags = new ArrayList<>();
    private final Set<Integer> errorLines = new HashSet<>();
    private final Set<Integer> warningLines = new HashSet<>();
    private Object currentLineTag;
    private final List<Object> bracketTags = new ArrayList<>();
    private Theme theme;
    private int editorFontSize;
    private boolean javaFile = true;
    private boolean loading;
    private boolean dirty;
    private Listener listener;
    private CompoundEdit activeCompound;
    private CompletionPopup completionPopup;
    private IntConsumer zoomRequestHandler;
    private int lastGutterDigits = -1;
    private int lastCaretLine = -1;

    public CodeEditor(Theme theme, int editorFontSize) {
        super(new BorderLayout());
        this.theme = theme;
        this.editorFontSize = editorFontSize;
        setOpaque(true);
        setBackground(theme.editorBg);

        textPane = new NoWrapTextPane();
        document = textPane.getStyledDocument();
        textPane.setEditable(true);
        textPane.setFocusTraversalKeysEnabled(false);
        textPane.setMargin(new Insets(10, 10, 10, 18));
        textPane.setFont(Ui.editorFont(Font.PLAIN, editorFontSize));

        gutter = new LineNumberGutter();
        scrollPane = new JScrollPane(textPane);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setViewportBorder(null);
        scrollPane.setRowHeaderView(gutter);
        scrollPane.getVerticalScrollBar().setUnitIncrement(18);
        scrollPane.getHorizontalScrollBar().setUnitIncrement(18);
        scrollPane.setOpaque(true);
        add(scrollPane, BorderLayout.CENTER);

        highlightTimer = new Timer(110, e -> rehighlightNow());
        highlightTimer.setRepeats(false);

        document.addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                documentChanged();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                documentChanged();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                // 样式变化不改变内容
            }
        });
        document.addUndoableEditListener(event -> {
            UndoableEdit edit = event.getEdit();
            if (activeCompound != null) {
                activeCompound.addEdit(edit);
            } else {
                undoManager.addEdit(edit);
            }
        });
        undoManager.setLimit(600);
        textPane.addCaretListener(this::caretMoved);
        installInputBindings();
        installAutoPairing();
        installMouseBehavior();
        applyParagraphAttributes();
        applyTheme(theme);
    }

    private void installInputBindings() {
        InputMap inputMap = textPane.getInputMap();
        ActionMap actionMap = textPane.getActionMap();

        bind(inputMap, actionMap, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "smart-enter", this::smartEnter);
        bind(inputMap, actionMap, KeyStroke.getKeyStroke(KeyEvent.VK_TAB, 0), "indent-selection", this::indentSelection);
        bind(inputMap, actionMap, KeyStroke.getKeyStroke(KeyEvent.VK_TAB, InputEvent.SHIFT_DOWN_MASK),
                "unindent-selection", this::unindentSelection);
        bind(inputMap, actionMap, KeyStroke.getKeyStroke(KeyEvent.VK_SLASH, InputEvent.CTRL_DOWN_MASK),
                "toggle-comment", this::toggleComment);
        bind(inputMap, actionMap, KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK),
                "undo-edit", () -> undo());
        bind(inputMap, actionMap, KeyStroke.getKeyStroke(KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK),
                "redo-edit", () -> redo());
        bind(inputMap, actionMap, KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK),
                "redo-edit-shift", () -> redo());
        bind(inputMap, actionMap, KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0),
                "smart-backspace", this::smartBackspace);
        bind(inputMap, actionMap, KeyStroke.getKeyStroke(KeyEvent.VK_D, InputEvent.CTRL_DOWN_MASK),
                "duplicate-line", this::duplicateLine);
    }

    private static void bind(InputMap inputMap, ActionMap actionMap, KeyStroke key, String name, Runnable action) {
        inputMap.put(key, name);
        actionMap.put(name, new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                action.run();
            }
        });
    }

    private void installAutoPairing() {
        textPane.addKeyListener(new KeyAdapter() {
            @Override
            public void keyTyped(KeyEvent e) {
                if (!textPane.isEditable() || e.isControlDown() || e.isAltDown() || e.isMetaDown()) {
                    return;
                }
                char ch = e.getKeyChar();
                if (ch == KeyEvent.CHAR_UNDEFINED || ch == '\n' || ch == '\r') {
                    return;
                }
                closeCompletion();
                String text = getText();
                int start = textPane.getSelectionStart();
                int end = textPane.getSelectionEnd();
                boolean hasSelection = start != end;
                char opened = 0;
                char closed = 0;
                switch (ch) {
                    case '{' -> {
                        opened = '{';
                        closed = '}';
                    }
                    case '(' -> {
                        opened = '(';
                        closed = ')';
                    }
                    case '[' -> {
                        opened = '[';
                        closed = ']';
                    }
                    case '"' -> {
                        opened = '"';
                        closed = '"';
                    }
                    case '\'' -> {
                        opened = '\'';
                        closed = '\'';
                    }
                    default -> {
                    }
                }
                if (opened != 0) {
                    if (hasSelection) {
                        String selected = text.substring(start, end);
                        textPane.replaceSelection(opened + selected + closed);
                        textPane.select(start + 1, end + 1);
                        e.consume();
                        return;
                    }
                    if ((opened == '"' || opened == '\'') && start < text.length() && text.charAt(start) == closed) {
                        textPane.setCaretPosition(start + 1);
                        e.consume();
                        return;
                    }
                    if (start > 0 && text.charAt(start - 1) == '\\') {
                        return;
                    }
                    try {
                        document.insertString(start, "" + opened + closed, null);
                        textPane.setCaretPosition(start + 1);
                        e.consume();
                    } catch (BadLocationException ignored) {
                    }
                    return;
                }
                if (ch == '}' || ch == ')' || ch == ']') {
                    if (!hasSelection && start < text.length() && text.charAt(start) == ch) {
                        textPane.setCaretPosition(start + 1);
                        e.consume();
                    }
                }
            }
        });
    }

    private void installMouseBehavior() {
        textPane.addMouseWheelListener((MouseWheelEvent e) -> {
            if (e.isControlDown() && zoomRequestHandler != null) {
                zoomRequestHandler.accept(e.getWheelRotation() < 0 ? 1 : -1);
                e.consume();
            }
        });
        MouseAdapter popupListener = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                maybeShowPopup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                maybeShowPopup(e);
            }
        };
        textPane.addMouseListener(popupListener);
    }

    private void maybeShowPopup(MouseEvent e) {
        if (!e.isPopupTrigger()) {
            return;
        }
        closeCompletion();
        JPopupMenu menu = new JPopupMenu();
        menu.setBackground(theme.surface);
        menu.setForeground(theme.text);
        menu.setBorder(BorderFactory.createLineBorder(theme.borderStrong));
        menu.setFont(Ui.uiFont(Font.PLAIN, 13));
        boolean hasSelection = textPane.getSelectionStart() != textPane.getSelectionEnd();

        menu.add(menuItem(I18n.t("editor.menu.cut"), hasSelection, () -> textPane.cut()));
        menu.add(menuItem(I18n.t("editor.menu.copy"), hasSelection, () -> textPane.copy()));
        menu.add(menuItem(I18n.t("editor.menu.paste"), canPaste(), () -> textPane.paste()));
        menu.add(menuItem(I18n.t("editor.menu.selectAll"), true, textPane::selectAll));
        menu.addSeparator();
        menu.add(menuItem(I18n.t("editor.menu.undo"), canUndo(), this::undo));
        menu.add(menuItem(I18n.t("editor.menu.redo"), canRedo(), this::redo));
        menu.addSeparator();
        menu.add(menuItem(I18n.t("editor.menu.toggleComment"), true, this::toggleComment));
        menu.add(menuItem(I18n.t("editor.menu.duplicateLine"), true, this::duplicateLine));
        menu.add(menuItem(I18n.t("editor.menu.complete"), javaFile, this::showCompletion));
        if (hasSelection) {
            menu.addSeparator();
            menu.add(menuItem(I18n.t("editor.menu.deleteSelection"), true, () -> textPane.replaceSelection("")));
        }
        stylePopup(menu);
        menu.show(e.getComponent(), e.getX(), e.getY());
    }

    private JMenuItem menuItem(String text, boolean enabled, Runnable action) {
        JMenuItem item = new JMenuItem(text);
        item.setEnabled(enabled);
        item.setFont(Ui.uiFont(Font.PLAIN, 13));
        item.setBackground(theme.surface);
        item.setForeground(theme.text);
        item.addActionListener(e -> action.run());
        return item;
    }

    private static void stylePopup(JPopupMenu menu) {
        for (Component component : menu.getComponents()) {
            if (component instanceof JMenuItem item && !(component instanceof JSeparator)) {
                item.setFont(Ui.uiFont(Font.PLAIN, 13));
                item.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
            }
        }
    }

    private boolean canPaste() {
        try {
            return Toolkit.getDefaultToolkit().getSystemClipboard().isDataFlavorAvailable(DataFlavor.stringFlavor);
        } catch (Exception e) {
            return true;
        }
    }

    // ------------------------------------------------------------------
    // 主题、字体与内容
    // ------------------------------------------------------------------

    public void applyTheme(Theme newTheme) {
        this.theme = newTheme;
        setBackground(newTheme.editorBg);
        textPane.setBackground(newTheme.editorBg);
        textPane.setForeground(newTheme.editorFg);
        textPane.setCaretColor(newTheme.caret);
        textPane.setSelectionColor(newTheme.selection);
        textPane.setSelectedTextColor(newTheme.text);
        scrollPane.setBackground(newTheme.editorBg);
        scrollPane.getViewport().setBackground(newTheme.editorBg);
        if (scrollPane.getRowHeader() != null) {
            scrollPane.getRowHeader().setBackground(newTheme.editorGutterBg);
        }
        Ui.styleScrollBars(scrollPane, newTheme);
        gutter.applyTheme(newTheme);
        rehighlightNow();
        refreshHighlights();
        gutter.revalidate();
        gutter.repaint();
    }

    public void setEditorFontSize(int size) {
        int newSize = Math.max(11, Math.min(36, size));
        if (newSize == editorFontSize) {
            return;
        }
        editorFontSize = newSize;
        textPane.setFont(Ui.editorFont(Font.PLAIN, editorFontSize));
        gutter.fontChanged();
        applyParagraphAttributes();
        refreshHighlights();
        scrollPane.revalidate();
        gutter.revalidate();
        gutter.repaint();
    }

    public int getEditorFontSize() {
        return editorFontSize;
    }

    private void applyParagraphAttributes() {
        if (document.getLength() == 0) {
            updateParagraphAttributes(0, 0);
            return;
        }
        updateParagraphAttributes(0, document.getLength());
    }

    private void updateParagraphAttributes(int start, int length) {
        if (length < 0) {
            return;
        }
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setLineSpacing(attrs, 0.20f);
        FontMetrics fm = textPane.getFontMetrics(textPane.getFont());
        int charWidth = Math.max(1, fm.charWidth(' '));
        TabStop[] stops = new TabStop[80];
        for (int i = 0; i < stops.length; i++) {
            stops[i] = new TabStop((i + 1) * TAB_SIZE * charWidth);
        }
        StyleConstants.setTabSet(attrs, new TabSet(stops));
        try {
            document.setParagraphAttributes(start, length, attrs, true);
        } catch (Exception ignored) {
        }
    }

    public void setText(String text) {
        closeCompletion();
        highlightTimer.stop();
        loading = true;
        try {
            int oldLength = document.getLength();
            if (oldLength > 0) {
                document.remove(0, oldLength);
            }
            if (text != null && !text.isEmpty()) {
                document.insertString(0, text, null);
            }
        } catch (BadLocationException e) {
            throw new IllegalStateException(e);
        } finally {
            loading = false;
        }
        undoManager.discardAllEdits();
        dirty = false;
        errorLines.clear();
        warningLines.clear();
        applyParagraphAttributes();
        textPane.setCaretPosition(0);
        rehighlightNow();
        refreshHighlights();
        updateGutterMetrics(true);
        gutter.repaint();
        if (listener != null) {
            listener.onEditorChanged(this);
            listener.onCaretChanged(this, 1, 1);
        }
    }

    public void setEditable(boolean editable) {
        textPane.setEditable(editable);
        textPane.setFocusTraversalKeysEnabled(!editable);
        textPane.setCursor(Cursor.getPredefinedCursor(editable ? Cursor.TEXT_CURSOR : Cursor.DEFAULT_CURSOR));
    }

    public boolean isEditable() {
        return textPane.isEditable();
    }

    public String getText() {
        try {
            return document.getText(0, document.getLength());
        } catch (BadLocationException e) {
            return "";
        }
    }

    public StyledDocument getDocument() {
        return document;
    }

    public JTextPane getTextPane() {
        return textPane;
    }

    public void setJavaFile(boolean javaFile) {
        this.javaFile = javaFile;
        rehighlightNow();
    }

    public boolean isJavaFile() {
        return javaFile;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void markClean() {
        dirty = false;
        if (listener != null) {
            listener.onEditorChanged(this);
        }
    }

    public void markDirty() {
        if (!dirty) {
            dirty = true;
            if (listener != null) {
                listener.onEditorChanged(this);
            }
        }
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setZoomRequestHandler(IntConsumer zoomRequestHandler) {
        this.zoomRequestHandler = zoomRequestHandler;
    }

    public boolean canUndo() {
        return undoManager.canUndo();
    }

    public boolean canRedo() {
        return undoManager.canRedo();
    }

    public void undo() {
        closeCompletion();
        if (undoManager.canUndo()) {
            undoManager.undo();
        }
    }

    public void redo() {
        closeCompletion();
        if (undoManager.canRedo()) {
            undoManager.redo();
        }
    }

    private void beginGroup() {
        if (activeCompound == null) {
            activeCompound = new CompoundEdit();
        }
    }

    private void endGroup() {
        if (activeCompound == null) {
            return;
        }
        CompoundEdit edit = activeCompound;
        activeCompound = null;
        edit.end();
        if (edit.isSignificant()) {
            undoManager.addEdit(edit);
        }
    }

    private void documentChanged() {
        if (loading) {
            return;
        }
        dirty = true;
        clearDiagnosticMarkers();
        highlightTimer.restart();
        textPane.revalidate();
        updateGutterMetrics(false);
        refreshHighlights();
        if (listener != null) {
            listener.onEditorChanged(this);
        }
    }

    private void updateGutterMetrics(boolean force) {
        int digits = Integer.toString(getLineCount()).length();
        if (force || digits != lastGutterDigits) {
            lastGutterDigits = digits;
            gutter.revalidate();
            if (scrollPane.getRowHeader() != null) {
                scrollPane.getRowHeader().revalidate();
            }
            scrollPane.revalidate();
        }
    }

    private void rehighlightNow() {
        if (javaFile) {
            JavaHighlighter.apply(document, getText(), theme);
        } else {
            SimpleAttributeSet plain = new SimpleAttributeSet();
            StyleConstants.setForeground(plain, theme.editorFg);
            StyleConstants.setBold(plain, false);
            StyleConstants.setItalic(plain, false);
            document.setCharacterAttributes(0, document.getLength(), plain, true);
        }
    }

    // ------------------------------------------------------------------
    // 光标、行号与高亮
    // ------------------------------------------------------------------

    private void caretMoved(CaretEvent event) {
        closeCompletionIfCaretJumped(event.getDot());
        refreshHighlights();
        if (listener != null) {
            listener.onCaretChanged(this, getCaretLine(), getCaretColumn());
        }
    }

    private void closeCompletionIfCaretJumped(int newDot) {
        // 这里不主动关闭：用户点击补全列表时焦点转移不会改变光标。
    }

    public int getCaretLine() {
        return document.getDefaultRootElement().getElementIndex(clampCaret(textPane.getCaretPosition())) + 1;
    }

    public int getCaretColumn() {
        int caret = clampCaret(textPane.getCaretPosition());
        Element line = document.getDefaultRootElement().getElement(document.getDefaultRootElement().getElementIndex(caret));
        return caret - line.getStartOffset() + 1;
    }

    private int clampCaret(int caret) {
        return Math.max(0, Math.min(document.getLength(), caret));
    }

    private static Rectangle2D lineRect(JTextComponent component, int offset) {
        try {
            return component.modelToView2D(offset);
        } catch (BadLocationException e) {
            return null;
        }
    }

    private void refreshHighlights() {
        Highlighter highlighter = textPane.getHighlighter();
        if (currentLineTag != null) {
            highlighter.removeHighlight(currentLineTag);
            currentLineTag = null;
        }
        for (Object tag : diagnosticTags) {
            highlighter.removeHighlight(tag);
        }
        diagnosticTags.clear();
        for (Object tag : bracketTags) {
            highlighter.removeHighlight(tag);
        }
        bracketTags.clear();

        Element root = document.getDefaultRootElement();
        int lineCount = root.getElementCount();
        int caret = clampCaret(textPane.getCaretPosition());
        int lineIndex = root.getElementIndex(caret);
        lastCaretLine = lineIndex + 1;
        try {
            Element current = root.getElement(lineIndex);
            currentLineTag = highlighter.addHighlight(current.getStartOffset(),
                    Math.max(current.getStartOffset(), lineEnd(current)), new BackgroundPainter(theme.editorLine));
        } catch (BadLocationException ignored) {
        }
        for (int lineNumber : errorLines) {
            addDiagnosticHighlight(highlighter, root, lineCount, lineNumber, theme.error, true);
        }
        for (int lineNumber : warningLines) {
            if (!errorLines.contains(lineNumber)) {
                addDiagnosticHighlight(highlighter, root, lineCount, lineNumber, theme.warning, false);
            }
        }
        if (javaFile && textPane.getSelectionStart() == textPane.getSelectionEnd()) {
            addBracketHighlights(highlighter, caret);
        }
        gutter.repaint();
    }

    private int lineEnd(Element line) {
        int end = Math.min(line.getEndOffset(), document.getLength());
        if (end > line.getStartOffset()) {
            try {
                if (document.getText(end - 1, 1).charAt(0) == '\n') {
                    end--;
                }
            } catch (BadLocationException ignored) {
            }
        }
        return Math.max(line.getStartOffset(), Math.min(document.getLength(), end));
    }

    private void addDiagnosticHighlight(Highlighter highlighter, Element root, int lineCount, int lineNumber,
                                        Color color, boolean error) {
        if (lineNumber < 1 || lineNumber > lineCount) {
            return;
        }
        try {
            Element line = root.getElement(lineNumber - 1);
            Color fill = Ui.alpha(color, theme.dark ? 0.10f : 0.07f);
            diagnosticTags.add(highlighter.addHighlight(line.getStartOffset(),
                    Math.max(line.getStartOffset(), lineEnd(line)), new BackgroundPainter(fill)));
        } catch (BadLocationException ignored) {
        }
    }

    private void addBracketHighlights(Highlighter highlighter, int caret) {
        String text = getText();
        int position = -1;
        for (int candidate : new int[]{caret - 1, caret}) {
            if (candidate >= 0 && candidate < text.length() && isBracket(text.charAt(candidate))) {
                position = candidate;
                break;
            }
        }
        if (position < 0) {
            return;
        }
        char ch = text.charAt(position);
        int direction;
        char match;
        if (ch == '{' || ch == '(' || ch == '[') {
            direction = 1;
            match = ch == '{' ? '}' : ch == '(' ? ')' : ']';
        } else {
            direction = -1;
            match = ch == '}' ? '{' : ch == ')' ? '(' : '[';
        }
        int depth = 0;
        int limit = 20000;
        int steps = 0;
        for (int i = position; i >= 0 && i < text.length() && steps < limit; i += direction, steps++) {
            char c = text.charAt(i);
            if (c == ch) {
                depth++;
            } else if (c == match) {
                depth--;
                if (depth == 0) {
                    try {
                        bracketTags.add(highlighter.addHighlight(position, position + 1,
                                new BackgroundPainter(Ui.alpha(theme.accent, 0.30f))));
                        bracketTags.add(highlighter.addHighlight(i, i + 1,
                                new BackgroundPainter(Ui.alpha(theme.accent, 0.30f))));
                    } catch (BadLocationException ignored) {
                    }
                    return;
                }
            }
        }
    }

    private static boolean isBracket(char c) {
        return c == '{' || c == '}' || c == '(' || c == ')' || c == '[' || c == ']';
    }

    private static final class BackgroundPainter implements Highlighter.HighlightPainter {
        private final Color color;

        BackgroundPainter(Color color) {
            this.color = color;
        }

        @Override
        public void paint(Graphics g, int p0, int p1, Shape bounds, JTextComponent component) {
            Rectangle2D rect = lineRect(component, p0);
            if (rect == null) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setColor(color);
            int y = (int) Math.floor(rect.getY());
            int height = Math.max(1, (int) Math.ceil(rect.getHeight()));
            g2.fillRect(0, y, component.getWidth(), height);
            g2.dispose();
        }
    }

    public void setDiagnosticLines(Set<Integer> errors, Set<Integer> warnings) {
        errorLines.clear();
        warningLines.clear();
        if (errors != null) {
            errorLines.addAll(errors);
        }
        if (warnings != null) {
            warningLines.addAll(warnings);
        }
        errorLines.removeIf(line -> line == null || line < 1);
        warningLines.removeIf(line -> line == null || line < 1);
        refreshHighlights();
        gutter.repaint();
    }

    private void clearDiagnosticMarkers() {
        if (errorLines.isEmpty() && warningLines.isEmpty()) {
            return;
        }
        errorLines.clear();
        warningLines.clear();
        gutter.repaint();
    }

    public int getLineCount() {
        return document.getDefaultRootElement().getElementCount();
    }

    private final class LineNumberGutter extends JComponent {
        private Font numberFont;
        private Font currentFont;

        LineNumberGutter() {
            setOpaque(true);
            setBackground(theme.editorGutterBg);
            setFont(Ui.editorFont(Font.PLAIN, Math.max(11, editorFontSize - 1)));
            setToolTipText(null);
        }

        void applyTheme(Theme newTheme) {
            setBackground(newTheme.editorGutterBg);
            repaint();
        }

        void fontChanged() {
            updateFonts();
            repaint();
        }

        private void updateFonts() {
            int size = Math.max(11, editorFontSize - 1);
            numberFont = Ui.editorFont(Font.PLAIN, size);
            currentFont = Ui.editorFont(Font.BOLD, size);
            setFont(numberFont);
        }

        @Override
        public Dimension getPreferredSize() {
            if (numberFont == null) {
                updateFonts();
            }
            FontMetrics fm = getFontMetrics(numberFont);
            int digits = Integer.toString(Math.max(1, getLineCount())).length();
            int width = 20 + digits * fm.charWidth('0') + 14;
            int height;
            Dimension paneSize = textPane.getPreferredSize();
            height = paneSize != null ? paneSize.height : 0;
            return new Dimension(width, Math.max(1, height));
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (numberFont == null) {
                updateFonts();
            }
            Graphics2D g2 = Ui.smooth(g);
            int width = getWidth();
            int height = getHeight();
            g2.setColor(theme.editorGutterBg);
            g2.fillRect(0, 0, width, height);
            Element root = document.getDefaultRootElement();
            int lineCount = root.getElementCount();
            Rectangle clip = g.getClipBounds();
            if (clip == null) {
                clip = new Rectangle(0, 0, width, height);
            }
            int first = lineAtY(root, lineCount, clip.y);
            int last = Math.min(lineCount - 1, lineAtY(root, lineCount, clip.y + clip.height) + 1);
            int currentLine = root.getElementIndex(clampCaret(textPane.getCaretPosition())) + 1;
            for (int line = first; line <= last; line++) {
                int lineNumber = line + 1;
                Element element = root.getElement(line);
                Rectangle2D rect = lineRect(textPane, element.getStartOffset());
                if (rect == null) {
                    continue;
                }
                int y = (int) rect.getY();
                int h = Math.max(1, (int) rect.getHeight());
                boolean isCurrent = lineNumber == currentLine;
                boolean isError = errorLines.contains(lineNumber);
                boolean isWarning = warningLines.contains(lineNumber);
                Font font = isCurrent ? currentFont : numberFont;
                g2.setFont(font);
                FontMetrics fm = g2.getFontMetrics(font);
                String label = Integer.toString(lineNumber);
                int x = width - 12 - fm.stringWidth(label);
                int baseline = y + (h - fm.getHeight()) / 2 + fm.getAscent();
                g2.setColor(isError ? theme.error : isWarning ? theme.warning
                        : isCurrent ? theme.editorGutterCurrent : theme.editorGutterFg);
                g2.drawString(label, x, baseline);
                if (isError || isWarning) {
                    g2.setColor(isError ? theme.error : theme.warning);
                    int dotY = y + (h - 5) / 2;
                    g2.fillOval(7, dotY, 5, 5);
                }
            }
            g2.setColor(theme.border);
            g2.drawLine(width - 1, 0, width - 1, height);
            g2.dispose();
        }

        private int lineAtY(Element root, int lineCount, int y) {
            int low = 0;
            int high = lineCount - 1;
            int answer = 0;
            while (low <= high) {
                int mid = (low + high) >>> 1;
                Element element = root.getElement(mid);
                Rectangle2D rect = lineRect(textPane, element.getStartOffset());
                if (rect != null && rect.getY() <= y) {
                    answer = mid;
                    low = mid + 1;
                } else {
                    high = mid - 1;
                }
            }
            return answer;
        }
    }

    private static final class NoWrapTextPane extends JTextPane {
        @Override
        public boolean getScrollableTracksViewportWidth() {
            Container parent = getParent();
            if (parent instanceof JViewport viewport) {
                return getUI().getPreferredSize(this).width <= viewport.getWidth();
            }
            return super.getScrollableTracksViewportWidth();
        }
    }

    // ------------------------------------------------------------------
    // 编辑操作
    // ------------------------------------------------------------------

    private void smartEnter() {
        if (!textPane.isEditable()) {
            return;
        }
        closeCompletion();
        if (textPane.getSelectionStart() != textPane.getSelectionEnd()) {
            textPane.replaceSelection("");
        }
        int caret = clampCaret(textPane.getCaretPosition());
        Element root = document.getDefaultRootElement();
        Element line = root.getElement(root.getElementIndex(caret));
        int lineStart = line.getStartOffset();
        String before;
        String after;
        try {
            before = document.getText(lineStart, caret - lineStart);
            int lineEnd = lineEnd(line);
            after = caret < lineEnd ? document.getText(caret, lineEnd - caret) : "";
        } catch (BadLocationException e) {
            return;
        }
        String indent = leadingWhitespace(before);
        String trimmedBefore = before.stripTrailing();
        char lastChar = trimmedBefore.isEmpty() ? 0 : trimmedBefore.charAt(trimmedBefore.length() - 1);
        boolean opensBlock = lastChar == '{' || lastChar == '[' || lastChar == '(';
        String closeChar = lastChar == '{' ? "}" : lastChar == '[' ? "]" : lastChar == '(' ? ")" : "";
        String innerIndent = indent + (opensBlock ? "    " : "");
        boolean closeNext = opensBlock && after.stripLeading().startsWith(closeChar) && !closeChar.isEmpty();
        String insert = "\n" + innerIndent + (closeNext ? "\n" + indent : "");
        int caretOffset = caret + 1 + innerIndent.length();
        beginGroup();
        try {
            document.insertString(caret, insert, null);
        } catch (BadLocationException e) {
            return;
        } finally {
            endGroup();
        }
        textPane.setCaretPosition(caretOffset);
    }

    private static String leadingWhitespace(String value) {
        int i = 0;
        while (i < value.length() && (value.charAt(i) == ' ' || value.charAt(i) == '\t')) {
            i++;
        }
        return value.substring(0, i);
    }

    private void smartBackspace() {
        if (!textPane.isEditable()) {
            return;
        }
        int start = textPane.getSelectionStart();
        int end = textPane.getSelectionEnd();
        if (start != end) {
            textPane.replaceSelection("");
            return;
        }
        String text = getText();
        int caret = clampCaret(start);
        if (caret > 0 && caret < text.length()) {
            char before = text.charAt(caret - 1);
            char after = text.charAt(caret);
            boolean pair = (before == '{' && after == '}')
                    || (before == '(' && after == ')')
                    || (before == '[' && after == ']')
                    || (before == '"' && after == '"')
                    || (before == '\'' && after == '\'');
            if (pair) {
                try {
                    document.remove(caret - 1, 2);
                    textPane.setCaretPosition(caret - 1);
                } catch (BadLocationException ignored) {
                }
                return;
            }
        }
        try {
            textPane.getActionMap().get(javax.swing.text.DefaultEditorKit.deletePrevCharAction).actionPerformed(
                    new java.awt.event.ActionEvent(textPane, java.awt.event.ActionEvent.ACTION_PERFORMED, ""));
        } catch (Exception ignored) {
        }
    }

    private void indentSelection() {
        if (!textPane.isEditable()) {
            return;
        }
        closeCompletion();
        int start = textPane.getSelectionStart();
        int end = textPane.getSelectionEnd();
        if (start == end) {
            insertAtCaret("    ");
            return;
        }
        Element root = document.getDefaultRootElement();
        int firstLine = root.getElementIndex(start);
        int lastLine = root.getElementIndex(Math.max(start, end - (isAtLineStart(end, root) ? 1 : 0)));
        beginGroup();
        try {
            for (int lineIndex = lastLine; lineIndex >= firstLine; lineIndex--) {
                Element line = root.getElement(lineIndex);
                document.insertString(line.getStartOffset(), "    ", null);
            }
        } catch (BadLocationException ignored) {
        } finally {
            endGroup();
        }
        int added = (lastLine - firstLine + 1) * 4;
        selectQuietly(Math.min(document.getLength(), start + 4), Math.min(document.getLength(), end + added));
    }

    private boolean isAtLineStart(int offset, Element root) {
        if (offset <= 0) {
            return true;
        }
        Element line = root.getElement(root.getElementIndex(Math.min(offset, document.getLength())));
        return line.getStartOffset() == offset;
    }

    private void unindentSelection() {
        if (!textPane.isEditable()) {
            return;
        }
        closeCompletion();
        int start = textPane.getSelectionStart();
        int end = textPane.getSelectionEnd();
        Element root = document.getDefaultRootElement();
        int firstLine = root.getElementIndex(start);
        int lastLine = end == start ? firstLine
                : root.getElementIndex(Math.max(start, end - (isAtLineStart(end, root) ? 1 : 0)));
        int removedFirst = 0;
        int removedTotal = 0;
        beginGroup();
        try {
            for (int lineIndex = lastLine; lineIndex >= firstLine; lineIndex--) {
                Element line = root.getElement(lineIndex);
                int lineStart = line.getStartOffset();
                int available = Math.min(TAB_SIZE, Math.min(document.getLength() - lineStart, lineEnd(line) - lineStart));
                if (available <= 0) {
                    continue;
                }
                String prefix = document.getText(lineStart, available);
                int remove = 0;
                if (prefix.startsWith("\t")) {
                    remove = 1;
                } else {
                    while (remove < available && prefix.charAt(remove) == ' ') {
                        remove++;
                    }
                }
                if (remove > 0) {
                    document.remove(lineStart, remove);
                    removedTotal += remove;
                }
            }
        } catch (BadLocationException ignored) {
        } finally {
            endGroup();
        }
        if (start == end) {
            int lineStart = root.getElement(root.getElementIndex(Math.min(start, document.getLength()))).getStartOffset();
            textPane.setCaretPosition(Math.max(lineStart, start - Math.min(TAB_SIZE, start - lineStart)));
        } else {
            selectQuietly(Math.max(0, start - 1), Math.max(0, end - removedTotal));
        }
    }

    private void insertAtCaret(String value) {
        int start = textPane.getSelectionStart();
        int end = textPane.getSelectionEnd();
        if (start != end) {
            textPane.replaceSelection(value);
            return;
        }
        try {
            document.insertString(start, value, null);
            textPane.setCaretPosition(start + value.length());
        } catch (BadLocationException ignored) {
        }
    }

    private void duplicateLine() {
        if (!textPane.isEditable()) {
            return;
        }
        closeCompletion();
        Element root = document.getDefaultRootElement();
        int caret = clampCaret(textPane.getCaretPosition());
        Element line = root.getElement(root.getElementIndex(caret));
        int start = line.getStartOffset();
        int end = Math.min(document.getLength(), line.getEndOffset());
        try {
            String lineText = document.getText(start, end - start);
            if (!lineText.endsWith("\n")) {
                lineText += "\n";
            }
            document.insertString(end, lineText, null);
            textPane.setCaretPosition(Math.min(document.getLength(), caret + lineText.length()));
        } catch (BadLocationException ignored) {
        }
    }

    private void toggleComment() {
        if (!textPane.isEditable()) {
            return;
        }
        closeCompletion();
        Element root = document.getDefaultRootElement();
        int selStart = textPane.getSelectionStart();
        int selEnd = textPane.getSelectionEnd();
        boolean hasSelection = selStart != selEnd;
        int firstLine = root.getElementIndex(selStart);
        int lastLine = hasSelection
                ? root.getElementIndex(Math.max(selStart, selEnd - (isAtLineStart(selEnd, root) ? 1 : 0)))
                : firstLine;
        List<Element> lines = new ArrayList<>();
        for (int lineIndex = firstLine; lineIndex <= lastLine; lineIndex++) {
            lines.add(root.getElement(lineIndex));
        }
        boolean allCommented = true;
        boolean hasNonBlank = false;
        for (Element line : lines) {
            String content = lineText(line);
            if (content.isBlank()) {
                continue;
            }
            hasNonBlank = true;
            if (!content.stripLeading().startsWith("//")) {
                allCommented = false;
                break;
            }
        }
        if (!hasNonBlank) {
            allCommented = false;
        }
        int caret = textPane.getCaretPosition();
        int caretDelta = 0;
        beginGroup();
        try {
            for (int i = lines.size() - 1; i >= 0; i--) {
                Element line = lines.get(i);
                String content = lineText(line);
                if (!hasNonBlank && content.isBlank() && line != lines.get(0)) {
                    continue;
                }
                int lineStart = line.getStartOffset();
                int leading = 0;
                while (leading < content.length() && (content.charAt(leading) == ' ' || content.charAt(leading) == '\t')) {
                    leading++;
                }
                if (allCommented) {
                    int commentIndex = content.indexOf("//", leading);
                    if (commentIndex < 0) {
                        continue;
                    }
                    int removeLength = 2;
                    if (commentIndex + 2 < content.length() && content.charAt(commentIndex + 2) == ' ') {
                        removeLength = 3;
                    }
                    int removeAt = lineStart + commentIndex;
                    document.remove(removeAt, removeLength);
                    if (removeAt < caret) {
                        caretDelta -= Math.min(removeLength, caret - removeAt);
                    }
                } else {
                    int insertAt = lineStart + leading;
                    if (content.isBlank() && !hasNonBlank) {
                        insertAt = lineStart;
                    }
                    document.insertString(insertAt, "// ", null);
                    if (insertAt <= caret) {
                        caretDelta += 3;
                    }
                }
            }
        } catch (BadLocationException ignored) {
        } finally {
            endGroup();
        }
        if (hasSelection) {
            int newFirstStart = root.getElement(firstLine).getStartOffset();
            int newLast = Math.min(root.getElementCount() - 1, lastLine);
            int newLastEnd = root.getElement(newLast).getEndOffset();
            selectQuietly(newFirstStart, Math.min(document.getLength(), newLastEnd));
        } else {
            textPane.setCaretPosition(Math.max(0, Math.min(document.getLength(), caret + caretDelta)));
        }
    }

    private String lineText(Element line) {
        try {
            int start = line.getStartOffset();
            int length = Math.max(0, Math.min(document.getLength(), line.getEndOffset()) - start);
            return document.getText(start, length);
        } catch (BadLocationException e) {
            return "";
        }
    }

    // ------------------------------------------------------------------
    // 自动补全
    // ------------------------------------------------------------------

    public void showCompletion() {
        if (!javaFile || !textPane.isEditable()) {
            return;
        }
        closeCompletion();
        int caret = clampCaret(textPane.getSelectionStart());
        String text = getText();
        String prefix = JavaLanguage.wordBeforeCaret(text, caret);
        if (!prefix.isEmpty() && Character.isDigit(prefix.charAt(0))) {
            return;
        }
        List<JavaLanguage.CompletionItem> items = JavaLanguage.suggestions(prefix, text);
        if (items.isEmpty()) {
            Toolkit.getDefaultToolkit().beep();
            return;
        }
        int start = Math.max(0, caret - prefix.length());
        completionPopup = new CompletionPopup(this, theme, items, start, prefix.length());
        completionPopup.showAt(caret);
    }

    public void closeCompletion() {
        if (completionPopup != null) {
            CompletionPopup popup = completionPopup;
            completionPopup = null;
            popup.close();
        }
    }

    void completionClosed(CompletionPopup popup) {
        if (completionPopup == popup) {
            completionPopup = null;
        }
    }

    void applyCompletion(JavaLanguage.CompletionItem item, int start, int replaceLength) {
        int caret = clampCaret(textPane.getCaretPosition());
        int prefixStart = Math.min(start, caret);
        String currentText = getText();
        Element root = document.getDefaultRootElement();
        Element line = root.getElement(root.getElementIndex(prefixStart));
        String linePrefix;
        try {
            linePrefix = document.getText(line.getStartOffset(), prefixStart - line.getStartOffset());
        } catch (BadLocationException e) {
            linePrefix = "";
        }
        String indent = leadingWhitespace(linePrefix);
        String insertion = item.insertText();
        int adjustedCaret = item.caretOffset();
        if (insertion.indexOf('\n') >= 0) {
            String[] parts = insertion.split("\n", -1);
            StringBuilder sb = new StringBuilder(parts[0]);
            int newlinesBeforeCaret = 0;
            int running = 0;
            for (int i = 1; i < parts.length; i++) {
                sb.append('\n').append(indent).append(parts[i]);
            }
            insertion = sb.toString();
            StringBuilder beforeCaret = new StringBuilder();
            String raw = item.insertText();
            int count = 0;
            for (int i = 0; i < Math.min(adjustedCaret, raw.length()); i++) {
                if (raw.charAt(i) == '\n') {
                    count++;
                }
            }
            adjustedCaret = adjustedCaret + count * indent.length();
            newlinesBeforeCaret = count;
            if (newlinesBeforeCaret < 0) {
                adjustedCaret = insertion.length();
            }
        }
        beginGroup();
        try {
            int removeLength = Math.min(replaceLength, document.getLength() - prefixStart);
            if (removeLength > 0) {
                document.remove(prefixStart, removeLength);
            }
            document.insertString(prefixStart, insertion, null);
        } catch (BadLocationException ignored) {
        } finally {
            endGroup();
        }
        textPane.setCaretPosition(Math.max(0, Math.min(document.getLength(), prefixStart + adjustedCaret)));
        textPane.requestFocusInWindow();
    }

    // ------------------------------------------------------------------
    // 查找替换
    // ------------------------------------------------------------------

    private static Pattern compilePattern(String needle, boolean caseSensitive, boolean regex) {
        int flags = caseSensitive ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
        try {
            return Pattern.compile(regex ? needle : Pattern.quote(needle), flags);
        } catch (PatternSyntaxException e) {
            String description = e.getDescription();
            throw new IllegalArgumentException(I18n.f("editor.regex.invalid",
                    description == null ? "syntax error" : description));
        }
    }

    public boolean findNext(String needle, boolean caseSensitive, boolean regex, boolean wrap, boolean backwards) {
        if (needle == null || needle.isEmpty()) {
            return false;
        }
        Pattern pattern = compilePattern(needle, caseSensitive, regex);
        String text = getText();
        int selStart = textPane.getSelectionStart();
        int selEnd = textPane.getSelectionEnd();
        boolean hasSelection = selStart != selEnd;
        int[] found = null;
        Matcher matcher = pattern.matcher(text);
        if (!backwards) {
            int from = hasSelection ? selEnd : clampCaret(textPane.getCaretPosition());
            while (matcher.find(from)) {
                if (matcher.end() > matcher.start()) {
                    found = new int[]{matcher.start(), matcher.end()};
                    break;
                }
                from = matcher.start() + 1;
                if (from > text.length()) {
                    break;
                }
            }
            if (found == null && wrap) {
                matcher.reset();
                while (matcher.find()) {
                    if (matcher.end() > matcher.start()) {
                        found = new int[]{matcher.start(), matcher.end()};
                        break;
                    }
                }
            }
        } else {
            int until = hasSelection ? selStart : clampCaret(textPane.getCaretPosition());
            matcher.reset();
            while (matcher.find()) {
                if (matcher.end() > matcher.start() && matcher.end() <= until) {
                    found = new int[]{matcher.start(), matcher.end()};
                }
                if (matcher.start() >= until) {
                    break;
                }
            }
            if (found == null && wrap) {
                matcher.reset();
                while (matcher.find()) {
                    if (matcher.end() > matcher.start()) {
                        found = new int[]{matcher.start(), matcher.end()};
                    }
                }
            }
        }
        if (found == null) {
            return false;
        }
        selectQuietly(found[0], found[1]);
        scrollOffsetToVisible(found[0]);
        return true;
    }

    public int replaceAll(String needle, String replacement, boolean caseSensitive, boolean regex) {
        if (needle == null || needle.isEmpty()) {
            return 0;
        }
        Pattern pattern = compilePattern(needle, caseSensitive, regex);
        String text = getText();
        Matcher matcher = pattern.matcher(text);
        StringBuffer buffer = new StringBuffer();
        int count = 0;
        while (matcher.find()) {
            String replacementValue = regex ? replacement : Matcher.quoteReplacement(replacement == null ? "" : replacement);
            matcher.appendReplacement(buffer, replacementValue);
            if (matcher.end() > matcher.start()) {
                count++;
            }
        }
        matcher.appendTail(buffer);
        if (count == 0) {
            return 0;
        }
        int oldCaret = clampCaret(textPane.getCaretPosition());
        String newText = buffer.toString();
        beginGroup();
        try {
            document.remove(0, document.getLength());
            document.insertString(0, newText, null);
        } catch (BadLocationException e) {
            return 0;
        } finally {
            endGroup();
        }
        applyParagraphAttributes();
        textPane.setCaretPosition(Math.min(oldCaret, document.getLength()));
        return count;
    }

    public boolean replaceCurrentSelection(String needle, String replacement, boolean caseSensitive, boolean regex) {
        String selected = getSelectedText();
        if (selected.isEmpty() || needle == null || needle.isEmpty()) {
            return false;
        }
        Pattern pattern = compilePattern(needle, caseSensitive, regex);
        Matcher matcher = pattern.matcher(selected);
        if (!matcher.matches()) {
            return false;
        }
        String replacementValue;
        if (regex) {
            try {
                replacementValue = matcher.replaceFirst(replacement == null ? "" : replacement);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(I18n.f("editor.replacement.invalid", e.getMessage()));
            }
        } else {
            replacementValue = replacement == null ? "" : replacement;
        }
        textPane.replaceSelection(replacementValue);
        return true;
    }

    /**
     * 用指定文本替换文档中的一个范围（供保存时的类名同步等操作使用）。
     */
    public void replaceRange(int start, int end, String replacement) {
        int length = document.getLength();
        int from = Math.max(0, Math.min(length, start));
        int to = Math.max(from, Math.min(length, end));
        beginGroup();
        try {
            if (to > from) {
                document.remove(from, to - from);
            }
            if (replacement != null && !replacement.isEmpty()) {
                document.insertString(from, replacement, null);
            }
        } catch (BadLocationException ignored) {
        } finally {
            endGroup();
        }
        textPane.setCaretPosition(Math.max(0, Math.min(document.getLength(), from + (replacement == null ? 0 : replacement.length()))));
    }

    public void toggleLineComment() {
        toggleComment();
    }

    public void duplicateCurrentLine() {
        duplicateLine();
    }

    public String getSelectedText() {
        int start = textPane.getSelectionStart();
        int end = textPane.getSelectionEnd();
        if (start == end) {
            return "";
        }
        try {
            return document.getText(start, end - start);
        } catch (BadLocationException e) {
            return "";
        }
    }

    // ------------------------------------------------------------------
    // 光标定位与滚动
    // ------------------------------------------------------------------

    public void gotoLine(int line) {
        closeCompletion();
        int lineCount = getLineCount();
        int target = Math.max(1, Math.min(line, lineCount));
        Element element = document.getDefaultRootElement().getElement(target - 1);
        int position = Math.min(element.getStartOffset(), document.getLength());
        textPane.setCaretPosition(position);
        textPane.requestFocusInWindow();
        scrollOffsetToVisible(position);
    }

    public void gotoPosition(int line, int column) {
        closeCompletion();
        int lineCount = getLineCount();
        int targetLine = Math.max(1, Math.min(line, lineCount));
        Element element = document.getDefaultRootElement().getElement(targetLine - 1);
        int start = element.getStartOffset();
        int end = Math.min(lineEnd(element), document.getLength());
        int targetColumn = Math.max(1, column);
        int position = Math.min(end, start + targetColumn - 1);
        if (end <= start) {
            position = start;
        }
        position = Math.max(start, Math.min(document.getLength(), position));
        textPane.setCaretPosition(position);
        textPane.requestFocusInWindow();
        scrollOffsetToVisible(position);
    }

    public void selectRange(int start, int end) {
        selectQuietly(start, end);
        textPane.requestFocusInWindow();
        scrollOffsetToVisible(Math.min(start, end));
    }

    private void selectQuietly(int start, int end) {
        int length = document.getLength();
        int s = Math.max(0, Math.min(length, start));
        int e = Math.max(s, Math.min(length, end));
        textPane.select(s, e);
    }

    private void scrollOffsetToVisible(int offset) {
        SwingUtilities.invokeLater(() -> {
            try {
                Rectangle2D rect = textPane.modelToView2D(Math.max(0, Math.min(document.getLength(), offset)));
                if (rect != null) {
                    int width = Math.max(1, textPane.getVisibleRect().width);
                    textPane.scrollRectToVisible(new Rectangle((int) rect.getX(), (int) rect.getY() - 40,
                            width, Math.max(60, (int) rect.getHeight() + 80)));
                }
            } catch (BadLocationException ignored) {
            }
        });
    }

    public void focusEditor() {
        textPane.requestFocusInWindow();
    }

    public JScrollPane getScrollPane() {
        return scrollPane;
    }
}
