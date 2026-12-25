package cn.javacn.editor.ui;

import cn.javacn.editor.i18n.I18n;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import java.awt.*;

/**
 * 底部状态栏：左侧为操作结果，右侧为光标位置、编码、换行符和语言模式。
 */
public final class StatusBar extends JPanel {

    public enum Tone {
        READY, INFO, SUCCESS, ERROR, RUNNING
    }

    private Theme theme;
    private final StatusDot dot = new StatusDot();
    private final JLabel messageLabel = new JLabel(I18n.t("status.ready"));
    private final JLabel positionLabel = new JLabel(I18n.f("status.position", 1, 1));
    private final JLabel encodingLabel = new JLabel("UTF-8");
    private final JLabel lineSeparatorLabel = new JLabel("CRLF");
    private final JLabel languageLabel = new JLabel("Java");
    private final JLabel separatorOne = new JLabel("│");
    private final JLabel separatorTwo = new JLabel("│");
    private final JLabel separatorThree = new JLabel("│");
    private final JPanel rightPanel = new JPanel();
    private Tone tone = Tone.READY;

    public StatusBar(Theme theme) {
        super(new BorderLayout(8, 0));
        this.theme = theme;
        setOpaque(true);
        setPreferredSize(new Dimension(200, 28));
        setBorder(new CompoundBorder(new MatteBorder(1, 0, 0, 0, theme.border),
                new EmptyBorder(0, 12, 0, 10)));

        JPanel left = new JPanel(new BorderLayout(8, 0));
        left.setOpaque(false);
        dot.setPreferredSize(new Dimension(8, 8));
        left.add(dot, BorderLayout.WEST);
        left.add(messageLabel, BorderLayout.CENTER);
        add(left, BorderLayout.CENTER);

        rightPanel.setOpaque(false);
        rightPanel.setLayout(new BoxLayout(rightPanel, BoxLayout.X_AXIS));
        rightPanel.add(positionLabel);
        rightPanel.add(separatorOne);
        rightPanel.add(encodingLabel);
        rightPanel.add(separatorTwo);
        rightPanel.add(lineSeparatorLabel);
        rightPanel.add(separatorThree);
        rightPanel.add(languageLabel);
        add(rightPanel, BorderLayout.EAST);
        rightPanel.setVisible(false);

        messageLabel.setFont(Ui.uiFont(Font.PLAIN, 12));
        positionLabel.setFont(Ui.uiFont(Font.PLAIN, 12));
        encodingLabel.setFont(Ui.uiFont(Font.PLAIN, 12));
        lineSeparatorLabel.setFont(Ui.uiFont(Font.PLAIN, 12));
        languageLabel.setFont(Ui.uiFont(Font.PLAIN, 12));
        for (JLabel separator : new JLabel[]{separatorOne, separatorTwo, separatorThree}) {
            separator.setFont(Ui.uiFont(Font.PLAIN, 11));
            separator.setBorder(new EmptyBorder(0, 8, 0, 8));
        }
        positionLabel.setToolTipText(I18n.t("status.tooltip.position"));
        encodingLabel.setToolTipText(I18n.t("status.tooltip.encoding"));
        lineSeparatorLabel.setToolTipText(I18n.t("status.tooltip.lineSeparator"));
        languageLabel.setToolTipText(I18n.t("status.tooltip.language"));
        applyTheme(theme);
    }

    public void setMessage(String message, Tone tone) {
        this.tone = tone == null ? Tone.READY : tone;
        messageLabel.setText(message == null || message.isEmpty() ? I18n.t("status.ready") : message);
        updateToneColors();
    }

    public void setPosition(int line, int column) {
        positionLabel.setText(I18n.f("status.position", line, column));
    }

    public void setDocumentInfo(boolean hasDocument, String encoding, String lineSeparator, boolean javaFile) {
        rightPanel.setVisible(hasDocument);
        if (hasDocument) {
            encodingLabel.setText(encoding == null ? "" : encoding);
            lineSeparatorLabel.setText(lineSeparator == null ? "" : lineSeparator);
            languageLabel.setText(javaFile ? I18n.t("status.language.java") : I18n.t("status.language.plain"));
        }
        revalidate();
    }

    public void applyTheme(Theme newTheme) {
        this.theme = newTheme;
        setBackground(newTheme.surface);
        setBorder(new CompoundBorder(new MatteBorder(1, 0, 0, 0, newTheme.border),
                new EmptyBorder(0, 12, 0, 10)));
        encodingLabel.setForeground(newTheme.textSecondary);
        lineSeparatorLabel.setForeground(newTheme.textSecondary);
        languageLabel.setForeground(newTheme.textSecondary);
        for (JLabel separator : new JLabel[]{separatorOne, separatorTwo, separatorThree}) {
            separator.setForeground(newTheme.borderStrong);
        }
        positionLabel.setForeground(newTheme.textSecondary);
        updateToneColors();
        repaint();
    }

    private void updateToneColors() {
        Color dotColor;
        Color textColor;
        switch (tone) {
            case INFO -> {
                dotColor = theme.accent;
                textColor = theme.textSecondary;
            }
            case SUCCESS -> {
                dotColor = theme.success;
                textColor = theme.success;
            }
            case ERROR -> {
                dotColor = theme.error;
                textColor = theme.error;
            }
            case RUNNING -> {
                dotColor = theme.accent;
                textColor = theme.accent;
            }
            default -> {
                dotColor = theme.muted;
                textColor = theme.textSecondary;
            }
        }
        dot.setDotColor(dotColor);
        messageLabel.setForeground(textColor);
    }

    private static final class StatusDot extends JComponent {
        private Color dotColor = Color.GRAY;

        StatusDot() {
            setOpaque(false);
        }

        void setDotColor(Color dotColor) {
            this.dotColor = dotColor;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int size = 7;
            g2.setColor(dotColor);
            g2.fillOval((getWidth() - size) / 2, (getHeight() - size) / 2, size, size);
            g2.dispose();
        }
    }
}
