package cn.javacn.editor.ui;

import javax.swing.Icon;
import java.awt.*;
import java.awt.geom.*;

/**
 * 自绘线性图标，统一使用 24×24 坐标系，颜色跟随主题。
 */
public final class Icons {

    public enum Type {
        NEW, OPEN, SAVE, UNDO, REDO, SEARCH, COMPILE, RUN, STOP,
        SUN, MOON, FOLDER, FOLDER_OPEN, FILE, JAVA, CLOSE,
        CHEVRON_LEFT, CHEVRON_RIGHT, CHEVRON_UP, CHEVRON_DOWN, REFRESH, NEW_FOLDER, NEW_FILE, TRASH, RENAME,
        COPY, EXTERNAL, CLEAR, SEND, INFO, ERROR, WARNING, CONSOLE, PLUS,
        CARET_DOWN, CARET_RIGHT, COLLAPSE, EXPAND, REPLACE,
        PANEL_LEFT, PANEL_RIGHT, PANEL_BOTTOM
    }

    private Icons() {
    }

    public static Icon of(Type type, Color color, int size) {
        return new VectorIcon(type, color, size);
    }

    private static final class VectorIcon implements Icon {
        private final Type type;
        private final Color color;
        private final int size;

        VectorIcon(Type type, Color color, int size) {
            this.type = type;
            this.color = color;
            this.size = size;
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = Ui.smooth(g);
            g2.translate(x, y);
            double s = size / 24.0;
            g2.scale(s, s);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            draw(g2, type);
            g2.dispose();
        }
    }

    private static Path2D p(double... v) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(v[0], v[1]);
        for (int i = 2; i + 1 < v.length; i += 2) {
            path.lineTo(v[i], v[i + 1]);
        }
        return path;
    }

    private static void draw(Graphics2D g, Type type) {
        switch (type) {
            case NEW -> {
                g.draw(p(6, 3, 14, 3, 19, 8, 19, 21, 6, 21, 6, 3));
                g.draw(p(14, 3, 14, 8, 19, 8));
                g.draw(p(12.5, 11, 12.5, 17));
                g.draw(p(9.5, 14, 15.5, 14));
            }
            case OPEN -> {
                g.draw(p(3, 7, 3, 20, 21, 20, 21, 8, 11, 8, 9, 5, 3, 5, 3, 7));
            }
            case FOLDER -> {
                g.draw(p(3, 7, 3, 20, 21, 20, 21, 8, 11, 8, 9, 5, 3, 5, 3, 7));
            }
            case FOLDER_OPEN -> {
                g.draw(p(3, 7, 3, 20, 20, 20, 22, 10, 7, 10, 5, 20));
                g.draw(p(3, 7, 11, 7, 13, 10, 22, 10));
            }
            case FILE -> {
                g.draw(p(6, 3, 14, 3, 19, 8, 19, 21, 6, 21, 6, 3));
                g.draw(p(14, 3, 14, 8, 19, 8));
                g.draw(p(9, 12, 16, 12));
                g.draw(p(9, 16, 15, 16));
            }
            case JAVA -> {
                g.draw(p(5, 9, 16, 9, 15, 16));
                g.draw(new CubicCurve2D.Double(15, 16, 14.5, 19.5, 8.5, 19.5, 6, 16));
                g.draw(new CubicCurve2D.Double(16, 10.5, 21.5, 9, 21, 15, 15.5, 15));
                g.draw(new CubicCurve2D.Double(8, 6, 6.8, 4, 8, 3, 7.5, 2));
                g.draw(new CubicCurve2D.Double(12, 6, 10.8, 4, 12, 3, 11.5, 2));
                g.draw(p(4, 22, 18, 22));
            }
            case SAVE -> {
                g.draw(p(5, 4, 17, 4, 20, 7, 20, 20, 5, 20, 5, 4));
                g.draw(p(8, 4, 8, 9, 16, 9, 16, 4));
                g.draw(p(8, 14, 16, 14, 16, 20));
            }
            case UNDO -> {
                g.draw(p(8, 7, 14, 7));
                g.draw(new Arc2D.Double(9, 7, 10, 10, 90, -180, Arc2D.OPEN));
                g.draw(p(14, 17, 7, 17));
                g.draw(p(11, 4, 8, 7, 11, 10));
            }
            case REDO -> {
                g.draw(p(16, 7, 10, 7));
                g.draw(new Arc2D.Double(5, 7, 10, 10, 90, 180, Arc2D.OPEN));
                g.draw(p(10, 17, 17, 17));
                g.draw(p(13, 4, 16, 7, 13, 10));
            }
            case SEARCH -> {
                g.draw(new Ellipse2D.Double(4, 4, 12, 12));
                g.draw(p(14.5, 14.5, 20, 20));
            }
            case COMPILE -> {
                g.draw(new Ellipse2D.Double(8.2, 8.2, 7.6, 7.6));
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    g.draw(new Line2D.Double(12 + Math.cos(a) * 6.3, 12 + Math.sin(a) * 6.3,
                            12 + Math.cos(a) * 9, 12 + Math.sin(a) * 9));
                }
            }
            case RUN -> {
                Path2D triangle = p(7, 4, 20, 12, 7, 20);
                triangle.closePath();
                g.fill(triangle);
            }
            case STOP -> g.fill(new RoundRectangle2D.Double(6, 6, 12, 12, 2.5, 2.5));
            case SUN -> {
                g.draw(new Ellipse2D.Double(8, 8, 8, 8));
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    g.draw(new Line2D.Double(12 + Math.cos(a) * 6.5, 12 + Math.sin(a) * 6.5,
                            12 + Math.cos(a) * 9.2, 12 + Math.sin(a) * 9.2));
                }
            }
            case MOON -> {
                Path2D moon = new Path2D.Double();
                moon.moveTo(15.5, 3.5);
                moon.curveTo(8.5, 3.5, 4, 8, 4, 13);
                moon.curveTo(4, 18, 8, 21, 13, 21);
                moon.curveTo(16, 21, 18.5, 19.5, 20, 17.5);
                moon.curveTo(12.5, 18, 8.5, 12, 12, 6);
                moon.curveTo(13, 4.5, 14.3, 3.8, 15.5, 3.5);
                moon.closePath();
                g.fill(moon);
            }
            case CLOSE -> {
                g.draw(p(6, 6, 18, 18));
                g.draw(p(18, 6, 6, 18));
            }
            case CHEVRON_RIGHT -> g.draw(p(9, 6, 15, 12, 9, 18));
            case CHEVRON_LEFT -> g.draw(p(15, 6, 9, 12, 15, 18));
            case CHEVRON_UP -> g.draw(p(6, 15, 12, 9, 18, 15));
            case CHEVRON_DOWN -> g.draw(p(6, 9, 12, 15, 18, 9));
            case CARET_RIGHT -> {
                Path2D t = p(9, 6, 15, 12, 9, 18);
                t.closePath();
                g.fill(t);
            }
            case CARET_DOWN -> {
                Path2D t = p(6, 9, 18, 9, 12, 15);
                t.closePath();
                g.fill(t);
            }
            case REFRESH -> {
                g.draw(new Arc2D.Double(4, 4, 16, 16, 45, 280, Arc2D.OPEN));
                g.draw(p(15, 3.5, 19, 8, 13.5, 9));
            }
            case NEW_FOLDER -> {
                g.draw(p(3, 7, 3, 20, 17, 20, 17, 8, 11, 8, 9, 5, 3, 5, 3, 7));
                g.draw(p(20, 11, 20, 17));
                g.draw(p(17, 14, 23, 14));
            }
            case NEW_FILE -> {
                g.draw(p(5, 3, 13, 3, 18, 8, 18, 22, 5, 22, 5, 3));
                g.draw(p(13, 3, 13, 8, 18, 8));
                g.draw(p(11.5, 12, 11.5, 18));
                g.draw(p(8.5, 15, 14.5, 15));
            }
            case TRASH -> {
                g.draw(p(4, 6, 20, 6));
                g.draw(p(9, 6, 9, 4, 15, 4, 15, 6));
                g.draw(p(6, 6, 7, 21, 17, 21, 18, 6));
                g.draw(p(10, 10, 10, 17));
                g.draw(p(14, 10, 14, 17));
            }
            case RENAME -> {
                g.draw(p(5, 19, 6, 15, 16, 5, 19, 8, 9, 18, 5, 19));
                g.draw(p(14, 7, 17, 10));
                g.draw(p(5, 21, 19, 21));
            }
            case COPY -> {
                g.draw(new RoundRectangle2D.Double(8, 8, 12, 12, 2, 2));
                g.draw(p(16, 5, 16, 4, 4, 4, 4, 16, 5, 16));
            }
            case EXTERNAL -> {
                g.draw(p(13, 4, 20, 4, 20, 11));
                g.draw(p(20, 4, 11, 13));
                g.draw(p(9, 6, 5, 6, 5, 19, 18, 19, 18, 15));
            }
            case CLEAR -> {
                g.draw(p(4, 15, 12, 7, 18, 13, 11, 20, 5, 20, 4, 15));
                g.draw(p(8, 11, 14, 17));
                g.draw(p(4, 21, 20, 21));
            }
            case SEND -> {
                Path2D plane = p(3, 11, 21, 4, 14, 21, 11, 14);
                plane.closePath();
                g.draw(plane);
                g.draw(p(11, 14, 21, 4));
            }
            case INFO -> {
                g.draw(new Ellipse2D.Double(3.5, 3.5, 17, 17));
                g.draw(p(12, 10.5, 12, 17));
                g.fill(new Ellipse2D.Double(11, 6.5, 2, 2));
            }
            case ERROR -> {
                g.draw(new Ellipse2D.Double(3.5, 3.5, 17, 17));
                g.draw(p(9, 9, 15, 15));
                g.draw(p(15, 9, 9, 15));
            }
            case WARNING -> {
                Path2D tri = p(12, 3.5, 21.5, 20, 2.5, 20);
                tri.closePath();
                g.draw(tri);
                g.draw(p(12, 9, 12, 14));
                g.fill(new Ellipse2D.Double(11, 16, 2, 2));
            }
            case CONSOLE -> {
                g.draw(new RoundRectangle2D.Double(3, 5, 18, 14, 2, 2));
                g.draw(p(7, 10, 10, 12, 7, 14));
                g.draw(p(12.5, 15, 17, 15));
            }
            case PLUS -> {
                g.draw(p(12, 5, 12, 19));
                g.draw(p(5, 12, 19, 12));
            }
            case COLLAPSE -> g.draw(p(5, 9, 12, 15, 19, 9));
            case EXPAND -> g.draw(p(5, 15, 12, 9, 19, 15));
            case REPLACE -> {
                g.draw(p(4, 8, 17, 8, 14, 5));
                g.draw(p(20, 16, 7, 16, 10, 19));
            }
            case PANEL_LEFT -> {
                g.draw(new RoundRectangle2D.Double(3, 4, 18, 16, 2, 2));
                g.draw(p(9, 4, 9, 20));
                Path2D fill = p(4, 5, 8, 5, 8, 19, 4, 19);
                fill.closePath();
                g.fill(fill);
            }
            case PANEL_RIGHT -> {
                g.draw(new RoundRectangle2D.Double(3, 4, 18, 16, 2, 2));
                g.draw(p(15, 4, 15, 20));
                Path2D fill = p(16, 5, 20, 5, 20, 19, 16, 19);
                fill.closePath();
                g.fill(fill);
            }
            case PANEL_BOTTOM -> {
                g.draw(new RoundRectangle2D.Double(3, 4, 18, 16, 2, 2));
                g.draw(p(3, 14, 21, 14));
                Path2D fill = p(4, 15, 20, 15, 20, 19, 4, 19);
                fill.closePath();
                g.fill(fill);
            }
        }
    }
}
