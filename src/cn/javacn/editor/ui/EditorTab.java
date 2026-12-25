package cn.javacn.editor.ui;

import cn.javacn.editor.i18n.I18n;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.charset.Charset;
import java.nio.file.Path;

/**
 * 一个编辑器标签页的模型：源文件、编码、换行符，以及自绘的标签头。
 */
public final class EditorTab {

    private final CodeEditor editor;
    private final JPanel header;
    private final JLabel iconLabel = new JLabel();
    private final JLabel titleLabel = new JLabel();
    private final JLabel dirtyDot = new JLabel("●");
    private final FlatButton closeButton;
    private final Runnable closeAction;
    private final Runnable selectAction;

    private Path path;
    private Charset charset;
    private String lineSeparator;
    private boolean bom;
    private String title;
    private boolean javaFile;
    private boolean selected;
    private Theme theme;

    public EditorTab(Theme theme, CodeEditor editor, Path path, Charset charset, String lineSeparator, boolean bom,
                     String title, boolean javaFile, Runnable closeAction, Runnable selectAction) {
        this.theme = theme;
        this.editor = editor;
        this.path = path;
        this.charset = charset;
        this.lineSeparator = lineSeparator;
        this.bom = bom;
        this.title = title;
        this.javaFile = javaFile;
        this.closeAction = closeAction;
        this.selectAction = selectAction;
        this.header = new JPanel();
        this.closeButton = new FlatButton(theme, "", Icons.Type.CLOSE, FlatButton.Style.GHOST).iconOnly(24);
        buildHeader();
        updateAppearance();
    }

    private void buildHeader() {
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.X_AXIS));
        header.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 2));
        iconLabel.setAlignmentY(Component.CENTER_ALIGNMENT);
        titleLabel.setAlignmentY(Component.CENTER_ALIGNMENT);
        titleLabel.setFont(Ui.uiFont(Font.PLAIN, 13));
        titleLabel.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 0));
        dirtyDot.setAlignmentY(Component.CENTER_ALIGNMENT);
        dirtyDot.setFont(Ui.uiFont(Font.PLAIN, 10));
        dirtyDot.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 0));
        dirtyDot.setToolTipText(I18n.t("editor.tab.unsaved"));
        closeButton.setAlignmentY(Component.CENTER_ALIGNMENT);
        closeButton.setToolTipText(I18n.t("editor.tab.close"));
        closeButton.addActionListener(e -> closeAction.run());
        header.add(iconLabel);
        header.add(titleLabel);
        header.add(dirtyDot);
        header.add(Box.createHorizontalStrut(4));
        header.add(closeButton);
        installSelectOnClick(header);
        installSelectOnClick(iconLabel);
        installSelectOnClick(titleLabel);
        installSelectOnClick(dirtyDot);
    }

    private void installSelectOnClick(Component component) {
        component.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    selectAction.run();
                }
            }
        });
    }

    private String displayTitle() {
        if (title.length() <= 26) {
            return title;
        }
        return title.substring(0, 24) + "…";
    }

    private void updateAppearance() {
        titleLabel.setText(displayTitle());
        titleLabel.setForeground(selected ? theme.text : theme.textSecondary);
        dirtyDot.setForeground(theme.accent);
        dirtyDot.setVisible(editor.isDirty());
        String tooltip = path == null ? I18n.t("editor.tab.untitled") : path.toAbsolutePath().toString();
        header.setToolTipText(tooltip);
        titleLabel.setToolTipText(tooltip);
        iconLabel.setToolTipText(tooltip);
        iconLabel.setIcon(Icons.of(javaFile ? Icons.Type.JAVA : Icons.Type.FILE,
                selected ? theme.accent : theme.textSecondary, 16));
        closeButton.setTheme(theme);
        header.revalidate();
        header.repaint();
    }

    public void refresh() {
        updateAppearance();
    }

    public void setSelected(boolean selected) {
        if (this.selected != selected) {
            this.selected = selected;
            updateAppearance();
        }
    }

    public void applyTheme(Theme theme) {
        this.theme = theme;
        header.setBackground(theme.tabActiveBg);
        updateAppearance();
    }

    public void setPath(Path path) {
        this.path = path;
        updateAppearance();
    }

    public void setCharset(Charset charset) {
        this.charset = charset;
    }

    public void setLineSeparator(String lineSeparator) {
        this.lineSeparator = lineSeparator;
    }

    public void setBom(boolean bom) {
        this.bom = bom;
    }

    public void setTitle(String title) {
        this.title = title;
        updateAppearance();
    }

    public void setJavaFile(boolean javaFile) {
        this.javaFile = javaFile;
        editor.setJavaFile(javaFile);
        updateAppearance();
    }

    public CodeEditor getEditor() {
        return editor;
    }

    public JPanel getHeader() {
        return header;
    }

    public Path getPath() {
        return path;
    }

    public Charset getCharset() {
        return charset;
    }

    public String getLineSeparator() {
        return lineSeparator;
    }

    public boolean isBom() {
        return bom;
    }

    public String getTitle() {
        return title;
    }

    public boolean isJavaFile() {
        return javaFile;
    }

    public boolean isUntitled() {
        return path == null;
    }

    public boolean isDirty() {
        return editor.isDirty();
    }
}
