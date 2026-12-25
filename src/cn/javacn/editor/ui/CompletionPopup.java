package cn.javacn.editor.ui;

import cn.javacn.editor.core.JavaLanguage;

import javax.swing.*;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * 自动补全弹出列表。
 */
public final class CompletionPopup {

    private final CodeEditor editor;
    private final JPopupMenu menu;
    private final JList<JavaLanguage.CompletionItem> list;
    private final int prefixStart;
    private final int replaceLength;
    private boolean closed;

    CompletionPopup(CodeEditor editor, Theme theme, List<JavaLanguage.CompletionItem> items,
                    int prefixStart, int replaceLength) {
        this.editor = editor;
        this.prefixStart = prefixStart;
        this.replaceLength = replaceLength;
        this.menu = new JPopupMenu();
        this.menu.setLayout(new BorderLayout());
        this.menu.setBackground(theme.surface);
        this.menu.setBorder(BorderFactory.createLineBorder(theme.borderStrong));
        this.menu.setFocusable(true);

        this.list = new JList<>(items.toArray(new JavaLanguage.CompletionItem[0]));
        this.list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        this.list.setSelectedIndex(0);
        this.list.setCellRenderer(new CompletionRenderer(theme));
        this.list.setFixedCellHeight(31);
        this.list.setBackground(theme.surface);
        this.list.setForeground(theme.text);
        this.list.setFont(Ui.uiFont(Font.PLAIN, 13));
        this.list.setVisibleRowCount(Math.min(10, items.size()));
        this.list.setFocusable(true);

        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setViewportBorder(null);
        scroll.getViewport().setBackground(theme.surface);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        int rows = Math.min(10, items.size());
        scroll.setPreferredSize(new Dimension(390, rows * 31 + 2));
        menu.add(scroll, BorderLayout.CENTER);

        InputMap inputMap = list.getInputMap(JComponent.WHEN_FOCUSED);
        ActionMap actionMap = list.getActionMap();
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "complete-item");
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_TAB, 0), "complete-item");
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancel-completion");
        actionMap.put("complete-item", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                choose();
            }
        });
        actionMap.put("cancel-completion", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                close();
            }
        });

        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() >= 2) {
                    choose();
                }
            }
        });
        menu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                markClosedFromMenu();
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
                markClosedFromMenu();
            }
        });
    }

    public void showAt(int caretOffset) {
        Rectangle2D rect = null;
        try {
            rect = editor.getTextPane().modelToView2D(caretOffset);
        } catch (Exception ignored) {
        }
        if (rect == null) {
            close();
            return;
        }
        int x = (int) rect.getX();
        int y = (int) (rect.getY() + rect.getHeight() + 2);
        int popupHeight = menu.getPreferredSize().height;
        Rectangle visible = editor.getTextPane().getVisibleRect();
        if (y + popupHeight > visible.y + visible.height) {
            y = (int) rect.getY() - popupHeight - 2;
        }
        int popupWidth = menu.getPreferredSize().width;
        if (x + popupWidth > visible.x + visible.width) {
            x = Math.max(0, visible.x + visible.width - popupWidth);
        }
        menu.show(editor.getTextPane(), x, y);
        SwingUtilities.invokeLater(() -> {
            if (!closed) {
                list.requestFocusInWindow();
                list.ensureIndexIsVisible(0);
            }
        });
    }

    private void choose() {
        if (closed) {
            return;
        }
        JavaLanguage.CompletionItem item = list.getSelectedValue();
        if (item == null) {
            close();
            return;
        }
        int start = prefixStart;
        int length = replaceLength;
        close();
        editor.applyCompletion(item, start, length);
    }

    void close() {
        if (closed) {
            return;
        }
        closed = true;
        menu.setVisible(false);
        editor.completionClosed(this);
    }

    private void markClosedFromMenu() {
        if (!closed) {
            closed = true;
            editor.completionClosed(this);
        }
    }

    private static final class CompletionRenderer extends JPanel implements ListCellRenderer<JavaLanguage.CompletionItem> {
        private final JLabel nameLabel = new JLabel();
        private final JLabel detailLabel = new JLabel();
        private final Theme theme;

        CompletionRenderer(Theme theme) {
            super(new BorderLayout(10, 0));
            this.theme = theme;
            setOpaque(true);
            setBorder(BorderFactory.createEmptyBorder(0, 11, 0, 11));
            nameLabel.setFont(Ui.uiFont(Font.PLAIN, 13));
            detailLabel.setFont(Ui.uiFont(Font.PLAIN, 11));
            detailLabel.setHorizontalAlignment(SwingConstants.RIGHT);
            add(nameLabel, BorderLayout.WEST);
            add(detailLabel, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends JavaLanguage.CompletionItem> list,
                                                      JavaLanguage.CompletionItem value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            nameLabel.setText(value.label());
            detailLabel.setText(value.detail());
            if (isSelected) {
                setBackground(theme.accentSoft);
                nameLabel.setForeground(theme.accent);
                detailLabel.setForeground(theme.textSecondary);
            } else {
                setBackground(theme.surface);
                nameLabel.setForeground(theme.text);
                detailLabel.setForeground(theme.muted);
            }
            return this;
        }
    }
}
