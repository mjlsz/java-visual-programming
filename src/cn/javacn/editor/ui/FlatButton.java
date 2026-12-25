package cn.javacn.editor.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;

/**
 * 统一的扁平圆角按钮，支持图标、悬停、按下、禁用与选中状态。
 */
public class FlatButton extends JButton {

    public enum Style {
        PRIMARY, SECONDARY, GHOST, TOOLBAR
    }

    private Theme theme;
    private Icons.Type iconType;
    private final Style style;
    private int buttonHeight;
    private int horizontalPadding = 11;
    private int iconSize = 17;
    private int iconTextGap = 6;
    private boolean compact;

    public FlatButton(Theme theme, String text, Icons.Type iconType, Style style) {
        super(text == null ? "" : text);
        this.theme = theme;
        this.iconType = iconType;
        this.style = style;
        this.buttonHeight = style == Style.PRIMARY ? 38 : 32;
        setFont(Ui.uiFont(Font.PLAIN, 13));
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setBorder(BorderFactory.createEmptyBorder());
        addChangeListener(e -> repaint());
    }

    public FlatButton compact() {
        this.compact = true;
        this.horizontalPadding = 8;
        this.buttonHeight = 30;
        return this;
    }

    public FlatButton iconOnly(int size) {
        this.compact = true;
        this.horizontalPadding = 0;
        this.buttonHeight = size;
        this.iconSize = Math.min(18, size - 12);
        this.iconTextGap = 0;
        return this;
    }

    public FlatButton withHeight(int height) {
        this.buttonHeight = height;
        return this;
    }

    public FlatButton withPadding(int padding) {
        this.horizontalPadding = padding;
        return this;
    }

    public FlatButton withIconSize(int size) {
        this.iconSize = size;
        return this;
    }

    public FlatButton withIconGap(int gap) {
        this.iconTextGap = gap;
        return this;
    }

    public void setIconType(Icons.Type iconType) {
        this.iconType = iconType;
        repaint();
    }

    public void setTheme(Theme theme) {
        this.theme = theme;
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics fm = getFontMetrics(getFont());
        String text = getText();
        boolean hasText = text != null && !text.isEmpty();
        boolean hasIcon = iconType != null;
        if (!hasText) {
            return new Dimension(buttonHeight, buttonHeight);
        }
        int width = horizontalPadding * 2 + fm.stringWidth(text);
        if (hasIcon) {
            width += iconSize + iconTextGap;
        }
        return new Dimension(width, buttonHeight);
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
        int w = getWidth();
        int h = getHeight();
        boolean enabled = isEnabled();
        boolean hover = getModel().isRollover() && enabled;
        boolean down = getModel().isPressed() && enabled;
        boolean selected = isSelected();

        Color bg = null;
        Color border = null;
        Color fg = theme.text;
        switch (style) {
            case PRIMARY -> {
                bg = down ? theme.accentPressed : hover ? theme.accentHover : theme.accent;
                fg = theme.onAccent;
                if (!enabled) {
                    bg = Ui.mix(theme.accent, theme.surface, 0.55f);
                    fg = Ui.alpha(theme.onAccent, 0.75f);
                }
            }
            case SECONDARY -> {
                bg = down ? theme.pressed : hover ? theme.hover : theme.surface;
                border = hover ? theme.borderStrong : theme.border;
                fg = theme.text;
                if (!enabled) {
                    fg = theme.muted;
                    border = theme.border;
                }
            }
            case GHOST -> {
                bg = down ? theme.pressed : hover ? theme.hover : null;
                fg = enabled ? theme.textSecondary : theme.muted;
                if (selected) {
                    bg = theme.accentSoft;
                    fg = theme.accent;
                }
            }
            case TOOLBAR -> {
                bg = down ? theme.pressed : hover ? theme.hover : null;
                fg = enabled ? theme.text : theme.muted;
                if (selected) {
                    bg = theme.accentSoft;
                    fg = theme.accent;
                }
            }
        }

        double radius = Math.min(10, h * 0.32);
        if (bg != null) {
            Ui.fillRound(g2, 0, 0, w, h, radius, bg);
        }
        if (border != null) {
            g2.setColor(border);
            g2.setStroke(new BasicStroke(1f));
            g2.draw(new RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, radius, radius));
        }
        if (isFocusOwner()) {
            g2.setColor(Ui.alpha(theme.accent, 0.55f));
            g2.setStroke(new BasicStroke(1.5f));
            g2.draw(new RoundRectangle2D.Double(1.25, 1.25, w - 2.5, h - 2.5, radius, radius));
        }

        String text = getText() == null ? "" : getText();
        FontMetrics fm = g2.getFontMetrics(getFont());
        boolean hasText = !text.isEmpty();
        boolean hasIcon = iconType != null;
        int contentWidth = hasText ? fm.stringWidth(text) : 0;
        if (hasText && hasIcon) {
            contentWidth += iconSize + iconTextGap;
        } else if (hasIcon) {
            contentWidth = iconSize;
        }
        int x = (w - contentWidth) / 2;
        if (hasIcon) {
            Icon icon = Icons.of(iconType, fg, iconSize);
            int iconY = (h - iconSize) / 2;
            icon.paintIcon(this, g, x, iconY);
            x += iconSize + iconTextGap;
        }
        if (hasText) {
            g2.setFont(getFont());
            g2.setColor(fg);
            int textY = (h - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(text, x, textY);
        }
        g2.dispose();
    }
}
