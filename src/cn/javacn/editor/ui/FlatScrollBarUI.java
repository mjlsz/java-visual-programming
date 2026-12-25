package cn.javacn.editor.ui;

import javax.swing.*;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.*;

/**
 * 细窄、无箭头的扁平滚动条。
 */
public final class FlatScrollBarUI extends BasicScrollBarUI {

    private Theme theme;

    public FlatScrollBarUI(Theme theme) {
        this.theme = theme;
    }

    public void setTheme(Theme theme) {
        this.theme = theme;
        if (scrollbar != null) {
            scrollbar.repaint();
        }
    }

    @Override
    protected void paintTrack(Graphics g, JComponent c, Rectangle trackBounds) {
        g.setColor(theme.scrollTrack);
        g.fillRect(trackBounds.x, trackBounds.y, trackBounds.width, trackBounds.height);
        if (scrollbar != null) {
            g.setColor(theme.border);
            if (scrollbar.getOrientation() == JScrollBar.VERTICAL) {
                g.drawLine(trackBounds.x, trackBounds.y, trackBounds.x, trackBounds.y + trackBounds.height);
            } else {
                g.drawLine(trackBounds.x, trackBounds.y, trackBounds.x + trackBounds.width, trackBounds.y);
            }
        }
    }

    @Override
    protected void paintThumb(Graphics g, JComponent c, Rectangle thumbBounds) {
        if (scrollbar == null || thumbBounds.isEmpty() || !scrollbar.isEnabled()) {
            return;
        }
        Graphics2D g2 = Ui.smooth(g);
        boolean vertical = scrollbar.getOrientation() == JScrollBar.VERTICAL;
        boolean hover = isThumbRollover();
        Color color = hover ? Ui.mix(theme.scrollThumb, theme.textSecondary, 0.35f) : theme.scrollThumb;
        g2.setColor(color);
        if (vertical) {
            int width = Math.max(4, thumbBounds.width - 6);
            g2.fillRoundRect(thumbBounds.x + 3, thumbBounds.y + 2, width, thumbBounds.height - 4, width, width);
        } else {
            int height = Math.max(4, thumbBounds.height - 6);
            g2.fillRoundRect(thumbBounds.x + 2, thumbBounds.y + 3, thumbBounds.width - 4, height, height, height);
        }
        g2.dispose();
    }

    @Override
    protected JButton createDecreaseButton(int orientation) {
        return zeroButton();
    }

    @Override
    protected JButton createIncreaseButton(int orientation) {
        return zeroButton();
    }

    private JButton zeroButton() {
        JButton button = new JButton();
        Dimension zero = new Dimension(0, 0);
        button.setPreferredSize(zero);
        button.setMinimumSize(zero);
        button.setMaximumSize(zero);
        button.setFocusable(false);
        button.setBorder(BorderFactory.createEmptyBorder());
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        return button;
    }
}
