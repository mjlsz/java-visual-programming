package cn.javacn.editor.ui;

import cn.javacn.editor.core.FileSupport;
import cn.javacn.editor.i18n.I18n;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 欢迎页：新建/打开入口、快速开始与最近打开。
 */
public final class WelcomePanel extends JPanel implements Scrollable {

    public interface Host {
        void newUntitledJava();

        void openFileDialog();

        void openFolderDialog();

        void openSampleProject();

        void openRecentPath(Path path);

        void clearRecentHistory();
    }

    private final Host host;
    private Theme theme;
    private List<String> recentFiles = new ArrayList<>();

    public WelcomePanel(Theme theme, Host host) {
        super(new GridBagLayout());
        this.theme = theme;
        this.host = host;
        setOpaque(true);
        rebuildContent();
    }

    public void setRecentFiles(List<String> files) {
        this.recentFiles = files == null ? new ArrayList<>() : new ArrayList<>(files);
        rebuildContent();
    }

    public void applyTheme(Theme newTheme) {
        this.theme = newTheme;
        rebuildContent();
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
        return 28;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
        return Math.max(100, visibleRect.height - 80);
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        Container parent = getParent();
        return parent instanceof JViewport viewport && viewport.getHeight() >= getPreferredSize().height;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Ui.smooth(g);
        int w = getWidth();
        int h = getHeight();
        g2.setPaint(new GradientPaint(0, 0, theme.welcomeStart, w, h, theme.welcomeEnd));
        g2.fillRect(0, 0, w, h);
        // 背景装饰圆形
        g2.setColor(Ui.alpha(theme.accent, 0.055f));
        g2.fill(new Ellipse2D.Double(w - 260, -150, 420, 420));
        g2.setColor(Ui.alpha(theme.accent, 0.035f));
        g2.fill(new Ellipse2D.Double(-170, h - 220, 360, 360));
        g2.setColor(Ui.alpha(theme.accent, 0.045f));
        g2.setFont(Ui.uiFont(Font.BOLD, Math.min(230, Math.max(120, h / 3))));
        g2.drawString("{}", w - 240, h - 56);
        g2.dispose();
    }

    private void rebuildContent() {
        removeAll();
        JPanel content = new JPanel();
        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(BorderFactory.createEmptyBorder(26, 36, 24, 36));

        RoundedPanel pill = new RoundedPanel(new FlowLayout(FlowLayout.CENTER, 0, 0), theme, 24,
                theme.accentSoft, null);
        pill.setBorder(BorderFactory.createEmptyBorder(5, 14, 5, 14));
        JLabel pillLabel = new JLabel(I18n.t("welcome.pill"));
        pillLabel.setFont(Ui.uiFont(Font.BOLD, 12));
        pillLabel.setForeground(theme.accent);
        pill.add(pillLabel);
        pill.setAlignmentX(Component.CENTER_ALIGNMENT);
        pill.setMaximumSize(pill.getPreferredSize());
        content.add(pill);
        content.add(Box.createVerticalStrut(16));

        JLabel title = new JLabel(I18n.t("welcome.title"), Ui.loadAppIcon(48), SwingConstants.LEFT);
        title.setFont(Ui.uiFont(Font.BOLD, 30));
        title.setForeground(theme.text);
        title.setIconTextGap(14);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        content.add(title);
        content.add(Box.createVerticalStrut(10));

        JLabel tagline = new JLabel(I18n.t("welcome.tagline"));
        tagline.setFont(Ui.uiFont(Font.PLAIN, 15));
        tagline.setForeground(theme.textSecondary);
        tagline.setAlignmentX(Component.CENTER_ALIGNMENT);
        content.add(tagline);
        content.add(Box.createVerticalStrut(22));

        JPanel actions = new JPanel();
        actions.setOpaque(false);
        actions.setLayout(new BoxLayout(actions, BoxLayout.X_AXIS));
        FlatButton newButton = new FlatButton(theme, I18n.t("welcome.newJava"), Icons.Type.NEW, FlatButton.Style.PRIMARY)
                .withHeight(42).withPadding(16).withIconSize(18).withIconGap(7);
        FlatButton openButton = new FlatButton(theme, I18n.t("welcome.openFile"), Icons.Type.OPEN, FlatButton.Style.SECONDARY)
                .withHeight(42).withPadding(16).withIconSize(18).withIconGap(7);
        FlatButton folderButton = new FlatButton(theme, I18n.t("welcome.openFolder"), Icons.Type.FOLDER_OPEN,
                FlatButton.Style.SECONDARY)
                .withHeight(42).withPadding(16).withIconSize(18).withIconGap(7);
        FlatButton sampleButton = new FlatButton(theme, I18n.t("welcome.openSample"), Icons.Type.JAVA,
                FlatButton.Style.SECONDARY)
                .withHeight(42).withPadding(16).withIconSize(18).withIconGap(7);
        for (FlatButton button : new FlatButton[]{newButton, openButton, folderButton, sampleButton}) {
            button.setFont(Ui.uiFont(Font.PLAIN, 14));
        }
        newButton.addActionListener(e -> host.newUntitledJava());
        openButton.addActionListener(e -> host.openFileDialog());
        folderButton.addActionListener(e -> host.openFolderDialog());
        sampleButton.addActionListener(e -> host.openSampleProject());
        actions.add(Box.createHorizontalGlue());
        actions.add(newButton);
        actions.add(Box.createHorizontalStrut(10));
        actions.add(openButton);
        actions.add(Box.createHorizontalStrut(10));
        actions.add(folderButton);
        actions.add(Box.createHorizontalStrut(10));
        actions.add(sampleButton);
        actions.add(Box.createHorizontalGlue());
        actions.setAlignmentX(Component.CENTER_ALIGNMENT);
        content.add(actions);
        content.add(Box.createVerticalStrut(12));

        JLabel tips = new JLabel(I18n.t("welcome.tips"));
        tips.setFont(Ui.uiFont(Font.PLAIN, 12));
        tips.setForeground(theme.muted);
        tips.setAlignmentX(Component.CENTER_ALIGNMENT);
        content.add(tips);
        content.add(Box.createVerticalStrut(22));

        JPanel cardsRow = new JPanel(new GridLayout(1, 2, 16, 0));
        cardsRow.setOpaque(false);
        cardsRow.setPreferredSize(new Dimension(760, 208));
        cardsRow.setMaximumSize(new Dimension(760, 208));
        cardsRow.setAlignmentX(Component.CENTER_ALIGNMENT);
        cardsRow.add(buildQuickStartCard());
        cardsRow.add(buildRecentCard());

        JPanel cardsWrapper = new JPanel();
        cardsWrapper.setOpaque(false);
        cardsWrapper.setLayout(new BoxLayout(cardsWrapper, BoxLayout.X_AXIS));
        cardsWrapper.add(Box.createHorizontalGlue());
        cardsWrapper.add(cardsRow);
        cardsWrapper.add(Box.createHorizontalGlue());
        cardsWrapper.setAlignmentX(Component.CENTER_ALIGNMENT);
        cardsWrapper.setMaximumSize(new Dimension(Integer.MAX_VALUE, 208));
        content.add(cardsWrapper);
        content.add(Box.createVerticalGlue());

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 1;
        gbc.weighty = 1;
        gbc.fill = GridBagConstraints.BOTH;
        gbc.anchor = GridBagConstraints.CENTER;
        add(content, gbc);
        revalidate();
        repaint();
    }

    private JPanel buildQuickStartCard() {
        RoundedPanel card = new RoundedPanel(null, theme, 16, theme.surface, theme.border);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));

        JLabel title = new JLabel(I18n.t("welcome.quickTitle"));
        title.setFont(Ui.uiFont(Font.BOLD, 14));
        title.setForeground(theme.text);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(title);
        card.add(Box.createVerticalStrut(12));

        card.add(stepRow(1, I18n.t("welcome.step1")));
        card.add(Box.createVerticalStrut(9));
        card.add(stepRow(2, I18n.t("welcome.step2")));
        card.add(Box.createVerticalStrut(9));
        card.add(stepRow(3, I18n.t("welcome.step3")));
        card.add(Box.createVerticalGlue());

        JLabel footer = new JLabel(I18n.t("welcome.quickFooter"));
        footer.setFont(Ui.uiFont(Font.PLAIN, 11));
        footer.setForeground(theme.muted);
        footer.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(footer);
        return card;
    }

    private JPanel stepRow(int number, String text) {
        JPanel row = new JPanel();
        row.setOpaque(false);
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        NumberBadge badge = new NumberBadge(theme, number);
        badge.setAlignmentY(Component.TOP_ALIGNMENT);
        JLabel label = new JLabel("<html><div style='width:200px'>" + text + "</div></html>");
        label.setFont(Ui.uiFont(Font.PLAIN, 12));
        label.setForeground(theme.text);
        label.setAlignmentY(Component.TOP_ALIGNMENT);
        label.setBorder(BorderFactory.createEmptyBorder(1, 0, 0, 0));
        row.add(badge);
        row.add(Box.createHorizontalStrut(9));
        row.add(label);
        row.add(Box.createHorizontalGlue());
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        return row;
    }

    private JPanel buildRecentCard() {
        RoundedPanel card = new RoundedPanel(new BorderLayout(), theme, 16, theme.surface, theme.border);
        card.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JLabel title = new JLabel(I18n.t("welcome.recentTitle"));
        title.setFont(Ui.uiFont(Font.BOLD, 14));
        title.setForeground(theme.text);
        header.add(title, BorderLayout.WEST);
        if (!recentFiles.isEmpty()) {
            FlatButton clear = new FlatButton(theme, I18n.t("welcome.recentClear"), null, FlatButton.Style.GHOST)
                    .compact().withHeight(24).withPadding(6);
            clear.setFont(Ui.uiFont(Font.PLAIN, 11));
            clear.addActionListener(e -> host.clearRecentHistory());
            header.add(clear, BorderLayout.EAST);
        }
        card.add(header, BorderLayout.NORTH);

        JPanel list = new JPanel();
        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        if (recentFiles.isEmpty()) {
            JLabel empty = new JLabel("<html><div style='text-align:center;width:240px'>"
                    + "<span style='font-size:12px'>" + I18n.t("welcome.recentEmpty") + "</span><br>"
                    + "<span style='font-size:11px'>" + I18n.t("welcome.recentEmptyHint") + "</span></div></html>",
                    SwingConstants.CENTER);
            empty.setForeground(theme.textSecondary);
            list.setLayout(new GridBagLayout());
            list.add(empty);
        } else {
            int count = Math.min(5, recentFiles.size());
            for (int i = 0; i < count; i++) {
                Path path;
                try {
                    path = Path.of(recentFiles.get(i));
                } catch (Exception e) {
                    continue;
                }
                list.add(new RecentRow(path));
                if (i < count - 1) {
                    list.add(Box.createVerticalStrut(2));
                }
            }
        }
        card.add(list, BorderLayout.CENTER);
        return card;
    }

    private static String shorten(String value, int max) {
        if (value == null) {
            return "";
        }
        if (value.length() <= max) {
            return value;
        }
        return value.substring(0, Math.max(0, max - 1)) + "…";
    }

    private final class RecentRow extends JPanel {
        private final Path path;
        private boolean hover;

        RecentRow(Path path) {
            super(new BorderLayout(9, 0));
            this.path = path;
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 29));

            boolean directory = Files.isDirectory(path);
            boolean exists = Files.exists(path);
            boolean java = !directory && FileSupport.isJavaFile(path);
            JLabel icon = new JLabel(Icons.of(directory ? Icons.Type.FOLDER_OPEN : java ? Icons.Type.JAVA : Icons.Type.FILE,
                    directory ? theme.warning : java ? theme.accent : theme.textSecondary, 16));
            add(icon, BorderLayout.WEST);

            JPanel texts = new JPanel();
            texts.setOpaque(false);
            texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
            String name = FileSupport.fileName(path);
            if (name.isEmpty()) {
                name = path.toString();
            }
            JLabel nameLabel = new JLabel(shorten(name, 26) + (exists ? "" : I18n.t("welcome.recentMissing")));
            nameLabel.setFont(Ui.uiFont(Font.PLAIN, 12));
            nameLabel.setForeground(exists ? theme.text : theme.muted);
            JLabel parentLabel = new JLabel(shorten(parentOf(path), 42));
            parentLabel.setFont(Ui.uiFont(Font.PLAIN, 10));
            parentLabel.setForeground(theme.muted);
            texts.add(nameLabel);
            texts.add(parentLabel);
            add(texts, BorderLayout.CENTER);
            setToolTipText(path.toString());
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e)) {
                        host.openRecentPath(path);
                    }
                }
            });
        }

        private String parentOf(Path path) {
            Path parent = path.getParent();
            return parent == null ? "" : parent.toString();
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (hover) {
                Graphics2D g2 = Ui.smooth(g);
                g2.setColor(theme.hover);
                g2.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 8, 8));
                g2.dispose();
            }
        }
    }

    private static final class NumberBadge extends JComponent {
        private final Theme theme;
        private final int number;

        NumberBadge(Theme theme, int number) {
            this.theme = theme;
            this.number = number;
            setOpaque(false);
            setPreferredSize(new Dimension(20, 20));
            setMaximumSize(new Dimension(20, 20));
            setMinimumSize(new Dimension(20, 20));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            g2.setColor(theme.accentSoft);
            g2.fillOval(0, 0, 20, 20);
            g2.setColor(theme.accent);
            g2.setFont(Ui.uiFont(Font.BOLD, 11));
            FontMetrics fm = g2.getFontMetrics();
            String text = Integer.toString(number);
            g2.drawString(text, (20 - fm.stringWidth(text)) / 2, (20 - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
    }
}
