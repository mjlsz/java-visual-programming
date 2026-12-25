package cn.javacn.editor.ui;

import cn.javacn.editor.i18n.I18n;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.KeyEvent;

/**
 * 查找/替换对话框（非模态）。仅依赖 CodeEditor 的查找接口。
 */
public final class FindReplaceDialog extends JDialog {

    private enum Tone {
        NORMAL, SUCCESS, ERROR
    }

    private Theme theme;
    private CodeEditor editor;
    private final JTextField findField = new JTextField();
    private final JTextField replaceField = new JTextField();
    private final FlatCheckBox caseBox;
    private final FlatCheckBox regexBox;
    private final JLabel statusLabel = new JLabel(" ");
    private final JLabel hintLabel = new JLabel(I18n.t("find.hint"));
    private final JPanel findRow = new JPanel(new BorderLayout(10, 0));
    private final JPanel replaceRow = new JPanel(new BorderLayout(10, 0));
    private final FlatButton nextButton;
    private final FlatButton previousButton;
    private final FlatButton replaceButton;
    private final FlatButton replaceAllButton;
    private final FlatButton closeButton;
    private final JLabel findLabel;
    private final JLabel replaceLabel;
    private boolean replaceMode;

    public FindReplaceDialog(Frame owner, Theme theme) {
        super(owner, I18n.t("find.title"), false);
        this.theme = theme;
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        setResizable(false);

        caseBox = new FlatCheckBox(theme, I18n.t("find.caseSensitive"));
        regexBox = new FlatCheckBox(theme, I18n.t("find.regex"));
        nextButton = new FlatButton(theme, I18n.t("find.next"), Icons.Type.SEARCH, FlatButton.Style.PRIMARY)
                .withHeight(34).withIconSize(15).withPadding(12);
        previousButton = new FlatButton(theme, I18n.t("find.previous"), null, FlatButton.Style.SECONDARY)
                .withHeight(34).withPadding(12);
        replaceButton = new FlatButton(theme, I18n.t("find.replace"), Icons.Type.REPLACE, FlatButton.Style.SECONDARY)
                .withHeight(34).withIconSize(15).withPadding(12);
        replaceAllButton = new FlatButton(theme, I18n.t("find.replaceAll"), null, FlatButton.Style.SECONDARY)
                .withHeight(34).withPadding(12);
        closeButton = new FlatButton(theme, I18n.t("find.close"), null, FlatButton.Style.GHOST)
                .withHeight(34).withPadding(12);

        findLabel = new JLabel(I18n.t("find.label.find"));
        replaceLabel = new JLabel(I18n.t("find.label.replace"));
        findLabel.setPreferredSize(new Dimension(76, 30));
        replaceLabel.setPreferredSize(new Dimension(76, 30));
        findLabel.setFont(Ui.uiFont(Font.PLAIN, 13));
        replaceLabel.setFont(Ui.uiFont(Font.PLAIN, 13));
        findField.setColumns(30);
        replaceField.setColumns(30);

        findRow.setOpaque(false);
        replaceRow.setOpaque(false);
        findRow.add(findLabel, BorderLayout.WEST);
        findRow.add(findField, BorderLayout.CENTER);
        replaceRow.add(replaceLabel, BorderLayout.WEST);
        replaceRow.add(replaceField, BorderLayout.CENTER);
        findRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        replaceRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        findRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        replaceRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel fields = new JPanel();
        fields.setOpaque(false);
        fields.setLayout(new BoxLayout(fields, BoxLayout.Y_AXIS));
        fields.add(findRow);
        fields.add(Box.createVerticalStrut(8));
        fields.add(replaceRow);
        fields.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel options = new JPanel();
        options.setOpaque(false);
        options.setLayout(new BoxLayout(options, BoxLayout.X_AXIS));
        options.add(caseBox);
        options.add(Box.createHorizontalStrut(18));
        options.add(regexBox);
        options.add(Box.createHorizontalGlue());
        options.setAlignmentX(Component.LEFT_ALIGNMENT);
        options.setMaximumSize(new Dimension(Integer.MAX_VALUE, 29));

        hintLabel.setFont(Ui.uiFont(Font.PLAIN, 11));
        hintLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        statusLabel.setFont(Ui.uiFont(Font.PLAIN, 12));
        statusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 0));

        JPanel buttonPanel = new JPanel();
        buttonPanel.setOpaque(false);
        buttonPanel.setLayout(new BoxLayout(buttonPanel, BoxLayout.X_AXIS));
        buttonPanel.add(nextButton);
        buttonPanel.add(Box.createHorizontalStrut(8));
        buttonPanel.add(previousButton);
        buttonPanel.add(Box.createHorizontalStrut(8));
        buttonPanel.add(replaceButton);
        buttonPanel.add(Box.createHorizontalStrut(8));
        buttonPanel.add(replaceAllButton);
        buttonPanel.add(Box.createHorizontalGlue());
        buttonPanel.add(closeButton);
        buttonPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        buttonPanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        buttonPanel.setPreferredSize(new Dimension(620, 36));

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(new EmptyBorder(16, 18, 14, 18));
        content.add(fields);
        content.add(Box.createVerticalStrut(10));
        content.add(options);
        content.add(Box.createVerticalStrut(4));
        content.add(hintLabel);
        content.add(Box.createVerticalStrut(6));
        content.add(statusLabel);
        content.add(Box.createVerticalStrut(10));
        content.add(buttonPanel);
        setContentPane(content);

        nextButton.addActionListener(e -> find(false));
        previousButton.addActionListener(e -> find(true));
        replaceButton.addActionListener(e -> replaceOne());
        replaceAllButton.addActionListener(e -> replaceAll());
        closeButton.addActionListener(e -> setVisible(false));
        findField.addActionListener(e -> find(false));

        getRootPane().setDefaultButton(nextButton);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close-find-dialog");
        getRootPane().getActionMap().put("close-find-dialog", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                setVisible(false);
            }
        });
        applyTheme(theme);
        setReplaceMode(false);
    }

    private JTextField styleField(JTextField field) {
        field.setFont(Ui.uiFont(Font.PLAIN, 13));
        field.setBackground(theme.editorBg);
        field.setForeground(theme.text);
        field.setCaretColor(theme.caret);
        field.setSelectionColor(theme.selection);
        field.setSelectedTextColor(theme.text);
        field.setBorder(new CompoundBorder(
                BorderFactory.createLineBorder(theme.borderStrong, 1, true),
                BorderFactory.createEmptyBorder(5, 9, 5, 9)));
        field.setPreferredSize(new Dimension(440, 32));
        return field;
    }

    private void setReplaceMode(boolean replaceMode) {
        this.replaceMode = replaceMode;
        replaceRow.setVisible(replaceMode);
        replaceButton.setVisible(replaceMode);
        replaceAllButton.setVisible(replaceMode);
        hintLabel.setVisible(replaceMode);
        setTitle(replaceMode ? I18n.t("find.replaceTitle") : I18n.t("find.title"));
        statusLabel.setText(" ");
    }

    public void showFor(CodeEditor target, boolean replaceMode) {
        if (target != null) {
            editor = target;
            String selected = target.getSelectedText();
            if (!selected.isEmpty() && !selected.contains("\n") && selected.length() <= 200) {
                findField.setText(selected);
            }
        }
        boolean wasVisible = isVisible();
        setReplaceMode(replaceMode);
        styleField(findField);
        styleField(replaceField);
        pack();
        if (!wasVisible) {
            setLocationRelativeTo(getOwner());
        }
        setVisible(true);
        toFront();
        SwingUtilities.invokeLater(() -> {
            findField.requestFocusInWindow();
            findField.selectAll();
        });
    }

    public void setTarget(CodeEditor target) {
        this.editor = target;
        if (target == null && isVisible()) {
            setStatus(I18n.t("find.noFileCurrent"), Tone.ERROR);
        }
    }

    public void applyTheme(Theme newTheme) {
        this.theme = newTheme;
        Color background = newTheme.surface;
        getContentPane().setBackground(background);
        for (Component c : getContentPane().getComponents()) {
            c.setBackground(background);
        }
        if (getContentPane() instanceof JComponent component) {
            component.setBackground(background);
            component.setOpaque(true);
            for (Component child : component.getComponents()) {
                if (child instanceof Container container) {
                    styleContainer(container, background);
                }
            }
        }
        findLabel.setForeground(newTheme.text);
        replaceLabel.setForeground(newTheme.text);
        hintLabel.setForeground(newTheme.muted);
        styleField(findField);
        styleField(replaceField);
        caseBox.setTheme(newTheme);
        regexBox.setTheme(newTheme);
        nextButton.setTheme(newTheme);
        previousButton.setTheme(newTheme);
        replaceButton.setTheme(newTheme);
        replaceAllButton.setTheme(newTheme);
        closeButton.setTheme(newTheme);
        setStatusFromTone();
        repaint();
    }

    private void styleContainer(Container container, Color background) {
        container.setBackground(background);
        if (container instanceof JComponent component) {
            component.setOpaque(false);
        }
        for (Component child : container.getComponents()) {
            if (child instanceof Container nested) {
                styleContainer(nested, background);
            }
        }
    }

    private Tone tone = Tone.NORMAL;

    private void setStatus(String message, Tone tone) {
        this.tone = tone;
        statusLabel.setText(message == null || message.isEmpty() ? " " : message);
        setStatusFromTone();
    }

    private void setStatusFromTone() {
        statusLabel.setForeground(tone == Tone.ERROR ? theme.error
                : tone == Tone.SUCCESS ? theme.success : theme.muted);
    }

    private boolean requireEditor() {
        if (editor == null) {
            setStatus(I18n.t("find.needFile"), Tone.ERROR);
            return false;
        }
        return true;
    }

    private boolean requireNeedle() {
        if (!requireEditor()) {
            return false;
        }
        if (findField.getText().isEmpty()) {
            setStatus(I18n.t("find.needText"), Tone.ERROR);
            findField.requestFocusInWindow();
            return false;
        }
        return true;
    }

    private void find(boolean backwards) {
        if (!requireNeedle()) {
            return;
        }
        try {
            boolean found = editor.findNext(findField.getText(), caseBox.isSelected(), regexBox.isSelected(),
                    true, backwards);
            if (found) {
                setStatus(backwards ? I18n.t("find.status.foundPrevious") : I18n.t("find.status.found"), Tone.NORMAL);
            } else {
                setStatus(I18n.f("find.notFound", findField.getText()), Tone.ERROR);
            }
        } catch (IllegalArgumentException e) {
            setStatus(e.getMessage(), Tone.ERROR);
        }
    }

    private void replaceOne() {
        if (!requireNeedle()) {
            return;
        }
        try {
            boolean replaced = editor.replaceCurrentSelection(findField.getText(), replaceField.getText(),
                    caseBox.isSelected(), regexBox.isSelected());
            if (replaced) {
                boolean found = editor.findNext(findField.getText(), caseBox.isSelected(), regexBox.isSelected(),
                        true, false);
                setStatus(found ? I18n.t("find.status.replacedNext") : I18n.t("find.status.replacedNoMore"),
                        Tone.SUCCESS);
            } else {
                boolean found = editor.findNext(findField.getText(), caseBox.isSelected(), regexBox.isSelected(),
                        true, false);
                if (found) {
                    setStatus(I18n.t("find.status.located"), Tone.NORMAL);
                } else {
                    setStatus(I18n.f("find.notFound", findField.getText()), Tone.ERROR);
                }
            }
        } catch (IllegalArgumentException e) {
            setStatus(e.getMessage(), Tone.ERROR);
        }
    }

    private void replaceAll() {
        if (!requireNeedle()) {
            return;
        }
        try {
            int count = editor.replaceAll(findField.getText(), replaceField.getText(),
                    caseBox.isSelected(), regexBox.isSelected());
            if (count > 0) {
                setStatus(I18n.f("find.status.replacedAll", count), Tone.SUCCESS);
            } else {
                setStatus(I18n.t("find.status.noMatches"), Tone.ERROR);
            }
        } catch (IllegalArgumentException e) {
            setStatus(e.getMessage(), Tone.ERROR);
        }
    }
}
