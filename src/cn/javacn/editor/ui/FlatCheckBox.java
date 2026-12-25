package cn.javacn.editor.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/**
 * 自绘复选框，保证在浅色与深色主题下都清晰一致。
 */
public class FlatCheckBox extends JCheckBox {

    private Theme theme;

    public FlatCheckBox(Theme theme, String text) {
        super(text);
        this.theme = theme;
        setOpaque(false);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setFont(Ui.uiFont(Font.PLAIN, 13));
        setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        addChangeListener(e -> repaint());
    }

    public void setTheme(Theme theme) {
        this.theme = theme;
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics fm = getFontMetrics(getFont());
        return new Dimension(24 + fm.stringWidth(getText()) + 4, 28);
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Ui.smooth(g);
        int h = getHeight();
        int boxSize = 16;
        int boxY = (h - boxSize) / 2;
        double radius = 4;
        boolean selected = isSelected();
        if (selected) {
            g2.setColor(theme.accent);
            g2.fill(new RoundRectangle2D.Double(0, boxY, boxSize, boxSize, radius, radius));
            g2.setColor(theme.onAccent);
            g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Path2D check = new Path2D.Double();
            check.moveTo(4, boxY + 8.2);
            check.lineTo(7, boxY + 11.2);
            check.lineTo(12.2, boxY + 5.2);
            g2.draw(check);
        } else {
            g2.setColor(theme.editorBg);
            g2.fill(new RoundRectangle2D.Double(0.5, boxY + 0.5, boxSize - 1, boxSize - 1, radius, radius));
            g2.setColor(theme.borderStrong);
            g2.setStroke(new BasicStroke(1.2f));
            g2.draw(new RoundRectangle2D.Double(0.5, boxY + 0.5, boxSize - 1, boxSize - 1, radius, radius));
        }
        FontMetrics fm = g2.getFontMetrics(getFont());
        g2.setFont(getFont());
        g2.setColor(isEnabled() ? theme.text : theme.muted);
        int baseline = (h - fm.getHeight()) / 2 + fm.getAscent();
        g2.drawString(getText(), 24, baseline);
        if (isFocusOwner()) {
            g2.setColor(Ui.alpha(theme.accent, 0.6f));
            g2.setStroke(new BasicStroke(1.2f));
            g2.drawRoundRect(23, (h - fm.getHeight()) / 2, fm.stringWidth(getText()) + 4, fm.getHeight(), 6, 6);
        }
        g2.dispose();
    }
}
