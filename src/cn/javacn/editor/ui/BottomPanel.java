package cn.javacn.editor.ui;

import cn.javacn.editor.core.JavaCompilerService;
import cn.javacn.editor.i18n.I18n;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import javax.swing.event.ListSelectionEvent;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 底部面板：输出控制台（支持标准输入）、编译问题列表。
 */
public final class BottomPanel extends JPanel {

    public enum OutputKind {
        OUTPUT, STDERR, INFO, SUCCESS, ERROR, WARNING, SYSTEM, INPUT
    }

    private static final int MAX_LOG_CHARS = 320_000;
    private record LogEntry(String text, OutputKind kind) {
    }

    private Theme theme;
    private final List<LogEntry> logs = new ArrayList<>();
    private int totalLogChars;
    private final List<JavaCompilerService.DiagnosticInfo> issues = new ArrayList<>();
    private Consumer<String> inputSender;
    private Runnable hideAction;
    private Consumer<JavaCompilerService.DiagnosticInfo> issueActivator;
    private boolean consoleSelected = true;
    private boolean running;

    private final JPanel header;
    private final FlatButton outputTab;
    private final FlatButton problemTab;
    private final JLabel runningLabel;
    private final FlatButton clearButton;
    private final FlatButton hideButton;
    private final CardLayout consoleCards = new CardLayout();
    private final JPanel consoleCard;
    private final JLabel consoleEmptyLabel;
    private final JTextPane outputArea;
    private final JScrollPane outputScroll;
    private final HintTextField inputField;
    private final FlatButton sendButton;
    private final JLabel inputLabel;
    private final JPanel inputRow;
    private final CardLayout cards = new CardLayout();
    private final JPanel body;
    private final CardLayout problemsCards = new CardLayout();
    private final JPanel problemsCard;
    private final JLabel problemsEmptyLabel;
    private final DefaultTableModel problemsModel;
    private final JTable problemsTable;
    private final JScrollPane problemsScroll;
    private final JLabel problemDetail;
    private final JLabel problemHint;

    public BottomPanel(Theme theme) {
        super(new BorderLayout());
        this.theme = theme;
        setOpaque(true);
        setBackground(theme.surface);

        outputTab = new FlatButton(theme, I18n.t("bottom.tab.output"), Icons.Type.CONSOLE, FlatButton.Style.GHOST)
                .compact().withHeight(28);
        problemTab = new FlatButton(theme, I18n.t("bottom.tab.problems"), Icons.Type.WARNING, FlatButton.Style.GHOST)
                .compact().withHeight(28);
        runningLabel = new JLabel(I18n.t("bottom.running"));
        runningLabel.setFont(Ui.uiFont(Font.PLAIN, 12));
        runningLabel.setVisible(false);
        clearButton = new FlatButton(theme, I18n.t("bottom.clearOutput"), Icons.Type.CLEAR, FlatButton.Style.GHOST)
                .compact().withHeight(28);
        hideButton = new FlatButton(theme, "", Icons.Type.COLLAPSE, FlatButton.Style.GHOST)
                .iconOnly(28);
        clearButton.setToolTipText(I18n.t("bottom.clearOutput.tooltip"));
        hideButton.setToolTipText(I18n.t("bottom.hide.tooltip"));
        clearButton.addActionListener(e -> clearOutput());
        hideButton.addActionListener(e -> {
            if (hideAction != null) {
                hideAction.run();
            }
        });
        outputTab.addActionListener(e -> selectOutputTab());
        problemTab.addActionListener(e -> selectProblemsTab());

        header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.X_AXIS));
        header.setOpaque(true);
        header.setBackground(theme.panelHeader);
        header.setBorder(new EmptyBorder(4, 10, 4, 8));
        header.setPreferredSize(new Dimension(300, 38));
        header.add(outputTab);
        header.add(Box.createHorizontalStrut(2));
        header.add(problemTab);
        header.add(Box.createHorizontalStrut(12));
        header.add(runningLabel);
        header.add(Box.createHorizontalGlue());
        header.add(clearButton);
        header.add(Box.createHorizontalStrut(4));
        header.add(hideButton);
        add(header, BorderLayout.NORTH);

        // ---------------- 输出控制台 ----------------
        outputArea = new JTextPane();
        outputArea.setEditable(false);
        outputArea.setFont(Ui.editorFont(Font.PLAIN, 13));
        outputArea.setMargin(new Insets(0, 0, 0, 0));
        outputArea.setBorder(new EmptyBorder(10, 12, 10, 12));
        outputScroll = new JScrollPane(outputArea);
        outputScroll.setBorder(BorderFactory.createEmptyBorder());
        outputScroll.getViewport().setBackground(theme.consoleBg);
        outputScroll.setBackground(theme.consoleBg);

        consoleEmptyLabel = new JLabel(I18n.t("bottom.console.empty"), SwingConstants.CENTER);
        JPanel consoleEmpty = new JPanel(new GridBagLayout());
        consoleEmpty.setOpaque(true);
        consoleEmpty.add(consoleEmptyLabel);

        consoleCard = new JPanel(consoleCards);
        consoleCard.add(consoleEmpty, "empty");
        consoleCard.add(outputScroll, "text");
        consoleCards.show(consoleCard, "empty");

        inputLabel = new JLabel(I18n.t("bottom.input.label"));
        inputLabel.setFont(Ui.uiFont(Font.PLAIN, 12));
        inputField = new HintTextField(I18n.t("bottom.input.hint"));
        inputField.setFont(Ui.uiFont(Font.PLAIN, 13));
        inputField.setEnabled(false);
        inputField.setEditable(false);
        inputField.addActionListener(e -> sendInput());
        sendButton = new FlatButton(theme, I18n.t("bottom.send"), Icons.Type.SEND, FlatButton.Style.PRIMARY)
                .withHeight(30).withIconSize(14).withPadding(11);
        sendButton.setEnabled(false);
        sendButton.addActionListener(e -> sendInput());
        inputRow = new JPanel();
        inputRow.setLayout(new BoxLayout(inputRow, BoxLayout.X_AXIS));
        inputRow.setBackground(theme.sidebar);
        inputRow.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(1, 0, 0, 0, theme.border),
                new EmptyBorder(7, 10, 7, 10)));
        inputRow.add(inputLabel);
        inputRow.add(Box.createHorizontalStrut(4));
        inputRow.add(inputField);
        inputRow.add(Box.createHorizontalStrut(8));
        inputRow.add(sendButton);
        inputField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        inputField.setPreferredSize(new Dimension(200, 30));

        JPanel consoleContainer = new JPanel(new BorderLayout());
        consoleContainer.setOpaque(false);
        consoleContainer.add(consoleCard, BorderLayout.CENTER);
        consoleContainer.add(inputRow, BorderLayout.SOUTH);

        // ---------------- 问题列表 ----------------
        problemsModel = new DefaultTableModel(new String[]{
                I18n.t("problem.column.type"), I18n.t("problem.column.line"),
                I18n.t("problem.column.file"), I18n.t("problem.column.message")}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }

            @Override
            public Class<?> getColumnClass(int columnIndex) {
                return String.class;
            }
        };
        problemsTable = new JTable(problemsModel);
        problemsTable.setRowHeight(27);
        problemsTable.setShowGrid(false);
        problemsTable.setIntercellSpacing(new Dimension(0, 0));
        problemsTable.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        problemsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        problemsTable.setFillsViewportHeight(true);
        problemsTable.setFont(Ui.uiFont(Font.PLAIN, 12));
        problemsTable.getColumnModel().getColumn(0).setPreferredWidth(58);
        problemsTable.getColumnModel().getColumn(0).setMaxWidth(70);
        problemsTable.getColumnModel().getColumn(1).setPreferredWidth(50);
        problemsTable.getColumnModel().getColumn(1).setMaxWidth(64);
        problemsTable.getColumnModel().getColumn(2).setPreferredWidth(120);
        problemsTable.getColumnModel().getColumn(2).setMaxWidth(180);
        problemsTable.getColumnModel().getColumn(3).setPreferredWidth(520);
        problemsTable.setDefaultRenderer(String.class, new ProblemCellRenderer());
        problemsTable.setDefaultRenderer(Object.class, new ProblemCellRenderer());
        JTableHeader tableHeader = problemsTable.getTableHeader();
        tableHeader.setReorderingAllowed(false);
        tableHeader.setResizingAllowed(true);
        tableHeader.setFont(Ui.uiFont(Font.PLAIN, 12));
        tableHeader.setPreferredSize(new Dimension(100, 28));
        problemsScroll = new JScrollPane(problemsTable);
        problemsScroll.setBorder(BorderFactory.createEmptyBorder());
        problemsScroll.getViewport().setBackground(theme.consoleBg);
        problemsScroll.setBackground(theme.consoleBg);

        problemsEmptyLabel = new JLabel(I18n.t("bottom.problems.empty"), SwingConstants.CENTER);
        JPanel problemsEmpty = new JPanel(new GridBagLayout());
        problemsEmpty.setOpaque(true);
        problemsEmpty.add(problemsEmptyLabel);

        problemHint = new JLabel(I18n.t("bottom.problems.hint"));
        problemHint.setFont(Ui.uiFont(Font.PLAIN, 12));
        problemHint.setBorder(new EmptyBorder(6, 12, 6, 12));
        problemDetail = new JLabel(" ");
        problemDetail.setFont(Ui.uiFont(Font.PLAIN, 12));
        problemDetail.setBorder(new EmptyBorder(0, 12, 6, 12));
        JPanel problemsFooter = new JPanel(new BorderLayout());
        problemsFooter.setOpaque(false);
        problemsFooter.add(problemHint, BorderLayout.NORTH);
        problemsFooter.add(problemDetail, BorderLayout.SOUTH);

        JPanel problemsContainer = new JPanel(new BorderLayout());
        problemsContainer.setOpaque(false);
        problemsContainer.add(problemsScroll, BorderLayout.CENTER);
        problemsContainer.add(problemsFooter, BorderLayout.SOUTH);

        problemsCard = new JPanel(problemsCards);
        problemsCard.add(problemsEmpty, "empty");
        problemsCard.add(problemsContainer, "table");

        problemsTable.getSelectionModel().addListSelectionListener(this::problemSelectionChanged);
        problemsTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() >= 2) {
                    activateSelectedProblem();
                }
            }
        });
        problemsTable.getInputMap(JComponent.WHEN_FOCUSED).put(
                KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "activate-problem");
        problemsTable.getActionMap().put("activate-problem", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                activateSelectedProblem();
            }
        });

        // ---------------- 总装 ----------------
        body = new JPanel(cards);
        body.add(consoleContainer, "console");
        body.add(problemsCard, "problems");
        add(body, BorderLayout.CENTER);
        cards.show(body, "console");
        setConsoleSelected(true);
        applyTheme(theme);
        updateConsoleState();
        updateProblemState();
    }

    public void setInputSender(Consumer<String> inputSender) {
        this.inputSender = inputSender;
    }

    public void setHideAction(Runnable hideAction) {
        this.hideAction = hideAction;
    }

    public void setIssueActivator(Consumer<JavaCompilerService.DiagnosticInfo> issueActivator) {
        this.issueActivator = issueActivator;
    }

    // ------------------------------------------------------------------
    // 输出
    // ------------------------------------------------------------------

    public void appendOutput(String text, OutputKind kind) {
        if (text == null || text.isEmpty()) {
            return;
        }
        LogEntry entry = new LogEntry(text, kind == null ? OutputKind.OUTPUT : kind);
        logs.add(entry);
        totalLogChars += text.length();
        if (totalLogChars > MAX_LOG_CHARS) {
            while (totalLogChars > MAX_LOG_CHARS - 40_000 && logs.size() > 1) {
                LogEntry removed = logs.remove(0);
                totalLogChars -= removed.text.length();
            }
            rebuildOutput();
        } else {
            appendToDocument(text, entry.kind);
        }
        updateConsoleState();
        outputArea.setCaretPosition(outputArea.getDocument().getLength());
    }

    public void clearOutput() {
        logs.clear();
        totalLogChars = 0;
        try {
            outputArea.getDocument().remove(0, outputArea.getDocument().getLength());
        } catch (BadLocationException ignored) {
        }
        updateConsoleState();
    }

    public boolean endsWithNewline() {
        if (logs.isEmpty()) {
            return true;
        }
        String text = logs.get(logs.size() - 1).text;
        return text.endsWith("\n") || text.endsWith("\r");
    }

    private void appendToDocument(String text, OutputKind kind) {
        StyledDocument doc = outputArea.getStyledDocument();
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setForeground(attrs, colorFor(kind));
        StyleConstants.setBold(attrs, kind == OutputKind.SUCCESS || kind == OutputKind.INPUT);
        try {
            doc.insertString(doc.getLength(), text, attrs);
        } catch (BadLocationException ignored) {
        }
    }

    private Color colorFor(OutputKind kind) {
        return switch (kind) {
            case OUTPUT -> theme.consoleFg;
            case STDERR, ERROR -> theme.error;
            case INFO -> theme.consoleInfo;
            case SUCCESS -> theme.success;
            case WARNING -> theme.warning;
            case SYSTEM -> theme.info;
            case INPUT -> theme.consoleFg;
        };
    }

    private void rebuildOutput() {
        StyledDocument doc = outputArea.getStyledDocument();
        try {
            doc.remove(0, doc.getLength());
            for (LogEntry entry : logs) {
                SimpleAttributeSet attrs = new SimpleAttributeSet();
                StyleConstants.setForeground(attrs, colorFor(entry.kind));
                StyleConstants.setBold(attrs, entry.kind == OutputKind.SUCCESS || entry.kind == OutputKind.INPUT);
                doc.insertString(doc.getLength(), entry.text, attrs);
            }
        } catch (BadLocationException ignored) {
        }
    }

    private void updateConsoleState() {
        consoleCards.show(consoleCard, logs.isEmpty() ? "empty" : "text");
    }

    // ------------------------------------------------------------------
    // 问题
    // ------------------------------------------------------------------

    public void setProblems(List<JavaCompilerService.DiagnosticInfo> diagnostics) {
        issues.clear();
        if (diagnostics != null) {
            issues.addAll(diagnostics);
        }
        problemsModel.setRowCount(0);
        for (JavaCompilerService.DiagnosticInfo info : issues) {
            problemsModel.addRow(new Object[]{
                    info.kind().label(),
                    Long.toString(info.line()),
                    info.fileName(),
                    info.message()
            });
        }
        problemTab.setText(issues.isEmpty() ? I18n.t("bottom.tab.problems")
                : I18n.f("bottom.tab.problemsCount", issues.size()));
        header.revalidate();
        problemDetail.setText(" ");
        problemHint.setText(issues.isEmpty() ? I18n.t("bottom.problems.hintEmpty")
                : I18n.t("bottom.problems.hint"));
        problemsTable.clearSelection();
        updateProblemState();
        header.repaint();
    }

    public void clearProblems() {
        setProblems(List.of());
    }

    private void updateProblemState() {
        problemsCards.show(problemsCard, issues.isEmpty() ? "empty" : "table");
    }

    private void problemSelectionChanged(ListSelectionEvent e) {
        if (e.getValueIsAdjusting()) {
            return;
        }
        int row = problemsTable.getSelectedRow();
        if (row < 0 || row >= issues.size()) {
            problemDetail.setText(" ");
            return;
        }
        JavaCompilerService.DiagnosticInfo info = issues.get(row);
        problemDetail.setText(I18n.f("bottom.problem.detail", info.kind().label(), info.line(),
                info.column(), info.message()));
    }

    private void activateSelectedProblem() {
        int row = problemsTable.getSelectedRow();
        if (row < 0 || row >= issues.size() || issueActivator == null) {
            return;
        }
        issueActivator.accept(issues.get(row));
    }

    // ------------------------------------------------------------------
    // 标签页、输入与运行状态
    // ------------------------------------------------------------------

    private void setConsoleSelected(boolean selected) {
        consoleSelected = selected;
        outputTab.setSelected(selected);
        problemTab.setSelected(!selected);
        cards.show(body, selected ? "console" : "problems");
    }

    public void selectOutputTab() {
        setConsoleSelected(true);
    }

    public void selectProblemsTab() {
        setConsoleSelected(false);
    }

    public boolean isConsoleSelected() {
        return consoleSelected;
    }

    public void setRunning(boolean running) {
        this.running = running;
        inputField.setEnabled(running);
        inputField.setEditable(running);
        sendButton.setEnabled(running);
        runningLabel.setVisible(running);
        if (!running) {
            inputField.setText("");
        } else {
            SwingUtilities.invokeLater(() -> {
                if (this.running) {
                    inputField.requestFocusInWindow();
                }
            });
        }
    }

    private void sendInput() {
        if (!running) {
            return;
        }
        String text = inputField.getText();
        try {
            if (inputSender != null) {
                inputSender.accept(text);
            }
            inputField.setText("");
            inputField.requestFocusInWindow();
        } catch (RuntimeException e) {
            appendOutput(I18n.f("bottom.sendFailed", e.getMessage()) + "\n", OutputKind.ERROR);
        }
    }

    public void focusInput() {
        if (running) {
            inputField.requestFocusInWindow();
        }
    }

    // ------------------------------------------------------------------
    // 主题
    // ------------------------------------------------------------------

    public void applyTheme(Theme newTheme) {
        this.theme = newTheme;
        setBackground(newTheme.surface);
        header.setBackground(newTheme.panelHeader);
        header.setBorder(new EmptyBorder(4, 10, 4, 8));
        outputTab.setTheme(newTheme);
        problemTab.setTheme(newTheme);
        clearButton.setTheme(newTheme);
        hideButton.setTheme(newTheme);
        sendButton.setTheme(newTheme);
        runningLabel.setForeground(newTheme.accent);
        outputArea.setBackground(newTheme.consoleBg);
        outputArea.setForeground(newTheme.consoleFg);
        outputArea.setCaretColor(newTheme.consoleFg);
        outputArea.setSelectionColor(newTheme.selection);
        outputArea.setSelectedTextColor(newTheme.text);
        Ui.styleScrollBars(outputScroll, newTheme);
        outputScroll.getViewport().setBackground(newTheme.consoleBg);
        outputScroll.setBackground(newTheme.consoleBg);
        consoleEmptyLabel.setForeground(newTheme.textSecondary);
        consoleEmptyLabel.setFont(Ui.uiFont(Font.PLAIN, 13));
        consoleEmptyLabel.getParent().setBackground(newTheme.consoleBg);
        inputRow.setBackground(newTheme.sidebar);
        inputRow.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(1, 0, 0, 0, newTheme.border),
                new EmptyBorder(7, 10, 7, 10)));
        inputLabel.setForeground(newTheme.textSecondary);
        inputField.setTheme(newTheme);
        inputField.setBackground(newTheme.editorBg);
        inputField.setForeground(newTheme.text);
        inputField.setCaretColor(newTheme.caret);
        inputField.setSelectionColor(newTheme.selection);
        inputField.setSelectedTextColor(newTheme.text);
        inputField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(newTheme.borderStrong, 1, true),
                new EmptyBorder(5, 9, 5, 9)));
        inputField.setDisabledTextColor(newTheme.muted);
        problemsEmptyLabel.setForeground(newTheme.textSecondary);
        problemsEmptyLabel.setFont(Ui.uiFont(Font.PLAIN, 13));
        problemsEmptyLabel.getParent().setBackground(newTheme.consoleBg);
        problemHint.setForeground(newTheme.consoleInfo);
        problemDetail.setForeground(newTheme.textSecondary);
        problemsTable.setBackground(newTheme.consoleBg);
        problemsTable.setForeground(newTheme.text);
        problemsTable.setSelectionBackground(newTheme.accentSoft);
        problemsTable.setSelectionForeground(newTheme.text);
        problemsTable.setGridColor(newTheme.border);
        problemsTable.getTableHeader().setBackground(newTheme.sidebar);
        problemsTable.getTableHeader().setForeground(newTheme.textSecondary);
        problemsTable.getTableHeader().setFont(Ui.uiFont(Font.PLAIN, 12));
        problemsScroll.getViewport().setBackground(newTheme.consoleBg);
        problemsScroll.setBackground(newTheme.consoleBg);
        Ui.styleScrollBars(problemsScroll, newTheme);
        problemsTable.repaint();
        problemsTable.getTableHeader().repaint();
        if (logs.isEmpty()) {
            rebuildOutput();
        } else {
            rebuildOutput();
            outputArea.setCaretPosition(outputArea.getDocument().getLength());
        }
        updateProblemState();
        updateConsoleState();
        repaint();
    }

    private final class ProblemCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            Component component = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (component instanceof JLabel label) {
                label.setBorder(new EmptyBorder(0, 10, 0, 8));
                label.setFont(Ui.uiFont(Font.PLAIN, 12));
                Color foreground = theme.text;
                if (column == 0 && row < issues.size()) {
                    JavaCompilerService.Kind kind = issues.get(row).kind();
                    foreground = kind == JavaCompilerService.Kind.ERROR ? theme.error
                            : kind == JavaCompilerService.Kind.WARNING ? theme.warning : theme.info;
                } else if (column == 1) {
                    label.setHorizontalAlignment(SwingConstants.RIGHT);
                    foreground = theme.textSecondary;
                } else if (column == 2) {
                    foreground = theme.textSecondary;
                }
                if (isSelected) {
                    label.setBackground(theme.accentSoft);
                    label.setForeground(foreground);
                } else {
                    label.setBackground(theme.consoleBg);
                    label.setForeground(foreground);
                }
                label.setOpaque(true);
                if (value != null) {
                    label.setToolTipText(value.toString());
                }
            }
            return component;
        }
    }

    /**
     * 带占位提示的输入框。
     */
    private final class HintTextField extends JTextField {
        private String hint;

        HintTextField(String hint) {
            this.hint = hint;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getText().isEmpty() && (!isFocusOwner() || !isEnabled()) && hint != null && !hint.isEmpty()) {
                Graphics2D g2 = Ui.smooth(g);
                g2.setFont(getFont());
                g2.setColor(Ui.alpha(theme.muted, isEnabled() ? 0.95f : 0.75f));
                Insets insets = getInsets();
                FontMetrics fm = g2.getFontMetrics();
                int y = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
                String display = hint;
                int available = getWidth() - insets.left - insets.right;
                while (fm.stringWidth(display) > available && display.length() > 1) {
                    display = display.substring(0, display.length() - 2);
                }
                if (display.length() < hint.length()) {
                    display += "…";
                }
                g2.drawString(display, insets.left, y);
                g2.dispose();
            }
        }

        void setTheme(Theme newTheme) {
            // 绘制占位提示时直接读取外部 theme
            repaint();
        }
    }
}
