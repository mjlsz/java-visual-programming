package cn.javacn.editor.ui;

import cn.javacn.editor.core.OutlineItem;
import cn.javacn.editor.i18n.I18n;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;

/**
 * 右侧代码大纲，列出类、接口、枚举、记录、方法与构造方法。
 */
public final class OutlinePanel extends JPanel {

    private Theme theme;
    private final DefaultListModel<OutlineItem> model = new DefaultListModel<>();
    private final OutlineList list = new OutlineList(model);
    private final JLabel countLabel = new JLabel("");
    private final JLabel emptyLabel = new JLabel("", SwingConstants.CENTER);
    private final CardLayout cards = new CardLayout();
    private final JPanel cardPanel = new JPanel(cards);
    private final JPanel headerPanel;
    private final JScrollPane scrollPane;
    private Consumer<OutlineItem> selectionHandler;
    private boolean javaFile = true;
    private boolean hasFile = false;

    public OutlinePanel(Theme theme) {
        super(new BorderLayout());
        this.theme = theme;
        setOpaque(true);
        setBackground(theme.sidebar);

        headerPanel = new JPanel(new BorderLayout());
        headerPanel.setOpaque(true);
        headerPanel.setBackground(theme.sidebar);
        headerPanel.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 1, 0, theme.border),
                new EmptyBorder(0, 12, 0, 12)));
        headerPanel.setPreferredSize(new Dimension(180, 38));
        JLabel title = new JLabel(I18n.t("outline.title"));
        title.setFont(Ui.uiFont(Font.BOLD, 13));
        title.setForeground(theme.text);
        countLabel.setFont(Ui.uiFont(Font.PLAIN, 11));
        countLabel.setForeground(theme.muted);
        headerPanel.add(title, BorderLayout.WEST);
        headerPanel.add(countLabel, BorderLayout.EAST);
        add(headerPanel, BorderLayout.NORTH);

        list.setBackground(theme.sidebar);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFixedCellHeight(27);
        list.setCellRenderer(new OutlineRenderer());
        list.setFocusable(true);
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int index = list.locationToIndex(e.getPoint());
                if (index < 0) {
                    return;
                }
                Rectangle bounds = list.getCellBounds(index, index);
                if (bounds != null && bounds.contains(e.getPoint())) {
                    activate(list.getModel().getElementAt(index));
                }
            }
        });
        list.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "open-outline-item");
        list.getActionMap().put("open-outline-item", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                OutlineItem item = list.getSelectedValue();
                if (item != null) {
                    activate(item);
                }
            }
        });

        scrollPane = new JScrollPane(list);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setViewportBorder(null);
        scrollPane.getViewport().setBackground(theme.sidebar);
        scrollPane.setBackground(theme.sidebar);
        Ui.styleScrollBars(scrollPane, theme);

        JPanel emptyPanel = new JPanel(new GridBagLayout());
        emptyPanel.setOpaque(true);
        emptyPanel.setBackground(theme.sidebar);
        emptyLabel.setFont(Ui.uiFont(Font.PLAIN, 12));
        emptyLabel.setForeground(theme.textSecondary);
        emptyLabel.setBorder(new EmptyBorder(0, 18, 0, 18));
        emptyPanel.add(emptyLabel);

        cardPanel.add(emptyPanel, "empty");
        cardPanel.add(scrollPane, "list");
        add(cardPanel, BorderLayout.CENTER);
        showEmpty(I18n.t("outline.emptyNoFile"));
    }

    public void setSelectionHandler(Consumer<OutlineItem> selectionHandler) {
        this.selectionHandler = selectionHandler;
    }

    private void activate(OutlineItem item) {
        if (item == null) {
            return;
        }
        if (selectionHandler != null) {
            selectionHandler.accept(item);
        }
    }

    public void setItems(List<OutlineItem> items, boolean javaFile, boolean hasFile) {
        this.javaFile = javaFile;
        this.hasFile = hasFile;
        model.clear();
        if (items != null) {
            for (OutlineItem item : items) {
                model.addElement(item);
            }
        }
        countLabel.setText(!hasFile ? "" : javaFile ? I18n.f("outline.count", model.getSize()) : "");
        if (!hasFile) {
            showEmpty(I18n.t("outline.emptyNoFile"));
        } else if (!javaFile) {
            showEmpty(I18n.t("outline.emptyNotJava"));
        } else if (model.isEmpty()) {
            showEmpty(I18n.t("outline.emptyNoStructure"));
        } else {
            cards.show(cardPanel, "list");
            list.clearSelection();
            if (!model.isEmpty()) {
                list.ensureIndexIsVisible(0);
            }
            SwingUtilities.invokeLater(() -> {
                if (scrollPane.getVerticalScrollBar() != null) {
                    scrollPane.getVerticalScrollBar().setValue(0);
                }
            });
        }
    }

    private void showEmpty(String message) {
        emptyLabel.setText("<html><div style='text-align:center;width:156px'>" + escapeHtml(message) + "</div></html>");
        cards.show(cardPanel, "empty");
    }

    private static String escapeHtml(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    public void applyTheme(Theme newTheme) {
        this.theme = newTheme;
        setBackground(newTheme.sidebar);
        cardPanel.setBackground(newTheme.sidebar);
        headerPanel.setBackground(newTheme.sidebar);
        headerPanel.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 1, 0, newTheme.border),
                new EmptyBorder(0, 12, 0, 12)));
        for (Component child : headerPanel.getComponents()) {
            if (child instanceof JLabel label) {
                label.setForeground(label == countLabel ? newTheme.muted : newTheme.text);
            }
        }
        list.setBackground(newTheme.sidebar);
        scrollPane.getViewport().setBackground(newTheme.sidebar);
        scrollPane.setBackground(newTheme.sidebar);
        Ui.styleScrollBars(scrollPane, newTheme);
        emptyLabel.setForeground(newTheme.textSecondary);
        countLabel.setForeground(newTheme.muted);
        if (emptyLabel.getParent() != null) {
            emptyLabel.getParent().setBackground(newTheme.sidebar);
        }
        list.repaint();
        repaint();
    }

    private String textFor(OutlineItem item) {
        if (item.kind() == OutlineItem.Kind.METHOD || item.kind() == OutlineItem.Kind.CONSTRUCTOR) {
            return item.name() + "(" + (item.detail() == null ? "" : item.detail()) + ")";
        }
        return item.name();
    }

    private Color colorFor(OutlineItem.Kind kind) {
        return switch (kind) {
            case CLASS -> theme.accent;
            case INTERFACE -> theme.success;
            case ENUM -> theme.warning;
            case RECORD -> theme.syntaxKeyword;
            case METHOD -> theme.syntaxMethod;
            case CONSTRUCTOR -> theme.syntaxConstant;
        };
    }

    private final class OutlineRenderer extends JPanel implements ListCellRenderer<OutlineItem> {
        private OutlineItem item;
        private boolean selected;

        OutlineRenderer() {
            setOpaque(true);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends OutlineItem> list, OutlineItem value,
                                                      int index, boolean isSelected, boolean cellHasFocus) {
            this.item = value;
            this.selected = isSelected;
            setToolTipText(I18n.f("outline.tooltip", textFor(value), value.line()));
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (item == null) {
                return;
            }
            Graphics2D g2 = Ui.smooth(g);
            g2.setColor(selected ? theme.accentSoft : theme.sidebar);
            g2.fillRect(0, 0, getWidth(), getHeight());

            int depth = Math.min(4, Math.max(0, item.depth()));
            int badgeX = 10 + depth * 12;
            int badgeSize = 17;
            int badgeY = (getHeight() - badgeSize) / 2;
            Color color = colorFor(item.kind());
            g2.setColor(Ui.alpha(color, 0.16f));
            g2.fillRoundRect(badgeX, badgeY, badgeSize, badgeSize, 6, 6);
            g2.setFont(Ui.uiFont(Font.BOLD, 10));
            FontMetrics badgeMetrics = g2.getFontMetrics();
            String badge = item.kind().badge();
            int badgeTextX = badgeX + (badgeSize - badgeMetrics.stringWidth(badge)) / 2;
            int badgeTextY = badgeY + (badgeSize - badgeMetrics.getHeight()) / 2 + badgeMetrics.getAscent();
            g2.setColor(color);
            g2.drawString(badge, badgeTextX, badgeTextY);

            boolean type = item.kind() == OutlineItem.Kind.CLASS || item.kind() == OutlineItem.Kind.INTERFACE
                    || item.kind() == OutlineItem.Kind.ENUM || item.kind() == OutlineItem.Kind.RECORD;
            Font font = Ui.uiFont(type ? Font.BOLD : Font.PLAIN, 12);
            g2.setFont(font);
            FontMetrics metrics = g2.getFontMetrics();
            int textX = badgeX + badgeSize + 7;
            int textY = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
            g2.setColor(selected ? theme.text : theme.textSecondary);
            Shape clip = g2.getClip();
            g2.clipRect(textX, 0, Math.max(0, getWidth() - textX - 6), getHeight());
            g2.drawString(textFor(item), textX, textY);
            g2.setClip(clip);
            g2.dispose();
        }
    }

    private final class OutlineList extends JList<OutlineItem> {
        OutlineList(ListModel<OutlineItem> model) {
            super(model);
        }

        @Override
        public String getToolTipText(MouseEvent event) {
            int index = locationToIndex(event.getPoint());
            if (index < 0) {
                return null;
            }
            Rectangle bounds = getCellBounds(index, index);
            if (bounds == null || !bounds.contains(event.getPoint())) {
                return null;
            }
            OutlineItem item = getModel().getElementAt(index);
            return I18n.f("outline.tooltip", textFor(item), item.line());
        }
    }
}
