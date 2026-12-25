package cn.javacn.editor.ui;

import cn.javacn.editor.i18n.I18n;

import javax.swing.*;
import javax.swing.plaf.UIResource;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;

/**
 * 扁平化标签栏：圆角顶部、选中标签与编辑区连成一体、悬停高亮。
 */
public final class FlatTabbedPaneUI extends BasicTabbedPaneUI {

    private final Theme theme;
    private MouseAdapter hoverListener;

    public FlatTabbedPaneUI(Theme theme) {
        this.theme = theme;
    }

    @Override
    public void installUI(JComponent c) {
        super.installUI(c);
        hoverListener = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                if (tabPane == null) {
                    return;
                }
                int index = tabForCoordinate(tabPane, e.getX(), e.getY());
                setRolloverTab(index);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                setRolloverTab(-1);
            }
        };
        if (tabPane != null) {
            tabPane.addMouseMotionListener(hoverListener);
            tabPane.addMouseListener(hoverListener);
        }
    }

    @Override
    public void uninstallUI(JComponent c) {
        if (tabPane != null && hoverListener != null) {
            tabPane.removeMouseMotionListener(hoverListener);
            tabPane.removeMouseListener(hoverListener);
        }
        super.uninstallUI(c);
    }

    @Override
    protected void installDefaults() {
        super.installDefaults();
        tabAreaInsets = new Insets(6, 6, 0, 6);
        tabInsets = new Insets(0, 0, 0, 0);
        contentBorderInsets = new Insets(0, 0, 0, 0);
    }

    @Override
    protected int calculateTabHeight(int tabPlacement, int tabIndex, int fontHeight) {
        Component component = tabPane.getTabComponentAt(tabIndex);
        if (component != null && component.getPreferredSize().height > 0) {
            return component.getPreferredSize().height;
        }
        return 36;
    }

    @Override
    protected void paintTabArea(Graphics g, int tabPlacement, int selectedIndex) {
        if (tabPlacement != TOP) {
            super.paintTabArea(g, tabPlacement, selectedIndex);
            return;
        }
        int width = tabPane.getWidth();
        int height = tabAreaInsets.top + maxTabHeight + tabAreaInsets.bottom;
        Graphics2D g2 = Ui.smooth(g);
        g2.setColor(theme.tabStripBg);
        g2.fillRect(0, 0, width, height);
        g2.setColor(theme.border);
        g2.drawLine(0, height - 1, width, height - 1);
        g2.dispose();
        super.paintTabArea(g, tabPlacement, selectedIndex);
    }

    @Override
    protected void paintTabBackground(Graphics g, int tabPlacement, int tabIndex, int x, int y, int width,
                                      int height, boolean isSelected) {
        if (tabPlacement != TOP) {
            return;
        }
        boolean hovered = tabIndex == getRolloverTab();
        Graphics2D g2 = Ui.smooth(g);
        if (isSelected) {
            g2.setColor(theme.tabActiveBg);
            g2.fill(tabShape(x, y, width, height, 10));
        } else if (hovered) {
            g2.setColor(theme.tabInactiveHover);
            g2.fill(tabShape(x, y, width, height - 2, 9));
        }
        g2.dispose();
    }

    private static Shape tabShape(int x, int y, int width, int height, int radius) {
        double r = Math.min(radius, Math.min(width / 2.0, height));
        Path2D path = new Path2D.Double();
        path.moveTo(x, y + height);
        path.lineTo(x, y + r);
        path.quadTo(x, y, x + r, y);
        path.lineTo(x + width - r, y);
        path.quadTo(x + width, y, x + width, y + r);
        path.lineTo(x + width, y + height);
        path.closePath();
        return path;
    }

    @Override
    protected void paintTabBorder(Graphics g, int tabPlacement, int tabIndex, int x, int y, int width, int height,
                                  boolean isSelected) {
        // 不绘制额外边框
    }

    @Override
    protected void paintContentBorder(Graphics g, int tabPlacement, int selectedIndex) {
        // 不绘制内容边框
    }

    @Override
    protected JButton createScrollButton(int direction) {
        Icons.Type type = switch (direction) {
            case SOUTH -> Icons.Type.CHEVRON_DOWN;
            case NORTH -> Icons.Type.CHEVRON_UP;
            case WEST -> Icons.Type.CHEVRON_LEFT;
            default -> Icons.Type.CHEVRON_RIGHT;
        };
        FlatButton button = new ScrollButton(theme, type);
        button.setFocusable(false);
        button.setToolTipText(direction == WEST ? I18n.t("tab.scrollLeft") : I18n.t("tab.scrollRight"));
        return button;
    }

    /**
     * JTabbedPane.add(Component) 会把非 UIResource 组件当成标签页添加；
     * 滚动按钮必须实现 UIResource，才不会出现在标签列表里。
     */
    private static final class ScrollButton extends FlatButton implements UIResource {
        ScrollButton(Theme theme, Icons.Type type) {
            super(theme, "", type, Style.GHOST);
            iconOnly(28);
        }
    }
}
