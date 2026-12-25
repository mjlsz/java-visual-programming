package cn.javacn.editor.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;

/**
 * 圆角面板，用作欢迎页卡片与各类分组容器。
 */
public class RoundedPanel extends JPanel {

    private int radius;
    private Color fillColor;
    private Color borderColor;

    public RoundedPanel(LayoutManager layout, Theme theme, int radius, Color fillColor, Color borderColor) {
        super(layout);
        this.radius = radius;
        this.fillColor = fillColor;
        this.borderColor = borderColor;
        setOpaque(false);
    }

    public void setColors(Color fillColor, Color borderColor) {
        this.fillColor = fillColor;
        this.borderColor = borderColor;
        repaint();
    }

    public void setRadius(int radius) {
        this.radius = radius;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Ui.smooth(g);
        int w = getWidth();
        int h = getHeight();
        if (fillColor != null) {
            g2.setColor(fillColor);
            g2.fill(new RoundRectangle2D.Double(0, 0, w, h, radius, radius));
        }
        if (borderColor != null) {
            g2.setColor(borderColor);
            g2.setStroke(new BasicStroke(1f));
            g2.draw(new RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, radius, radius));
        }
        g2.dispose();
    }
}
