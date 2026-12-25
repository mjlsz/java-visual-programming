package cn.javacn.editor.ui;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockCategory;
import cn.javacn.editor.blocks.BlockFactory;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.i18n.I18n;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * 左侧积木分类面板。积木项可以直接拖到工作区，也可以双击把语句积木追加到主程序末尾。
 */
public final class BlockPalette extends JPanel {

    private final BlockCanvas canvas;
    private final BlockRenderer renderer;
    private Theme theme;
    private final JPanel header;
    private final JLabel titleLabel;
    private final JLabel hintLabel;
    private final JPanel content;
    private final JScrollPane scroll;
    private final List<BlockPaletteItem> items = new ArrayList<>();

    public BlockPalette(Theme theme, BlockRenderer renderer, BlockCanvas canvas) {
        super(new BorderLayout());
        this.theme = theme;
        this.renderer = renderer;
        this.canvas = canvas;

        header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createMatteBorder(0, 0, 1, 0, theme.border),
                javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        titleLabel = new JLabel(I18n.t("blocks.palette.title"));
        titleLabel.setFont(Ui.uiFont(Font.BOLD, 14));
        titleLabel.setAlignmentX(LEFT_ALIGNMENT);
        hintLabel = new JLabel("<html><body style='width:225px'>" + I18n.t("blocks.palette.hint") + "</body></html>");
        hintLabel.setFont(Ui.uiFont(Font.PLAIN, 11));
        hintLabel.setAlignmentX(LEFT_ALIGNMENT);
        header.add(titleLabel);
        header.add(Box.createVerticalStrut(3));
        header.add(hintLabel);
        header.setBackground(theme.panelHeader);
        add(header, BorderLayout.NORTH);

        content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 0, 12, 0));
        scroll = new JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        add(scroll, BorderLayout.CENTER);

        rebuild();
    }

    public void applyTheme(Theme newTheme) {
        this.theme = newTheme;
        header.setBackground(newTheme.panelHeader);
        header.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createMatteBorder(0, 0, 1, 0, newTheme.border),
                javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        rebuild();
    }

    private void rebuild() {
        titleLabel.setForeground(theme.text);
        hintLabel.setForeground(theme.muted);
        content.setBackground(theme.sidebar);
        content.removeAll();
        items.clear();
        scroll.setBackground(theme.sidebar);
        scroll.getViewport().setBackground(theme.sidebar);
        Ui.styleScrollBars(scroll, theme);

        BlockCategory current = null;
        for (BlockType type : BlockType.paletteOrder()) {
            if (type.isHat()) {
                continue;
            }
            if (type.category() != current) {
                current = type.category();
                content.add(new CategoryHeader(theme, current));
            }
            BlockPaletteItem item = new BlockPaletteItem(type);
            items.add(item);
            content.add(item);
        }
        content.add(Box.createVerticalGlue());
        content.revalidate();
        content.repaint();
    }

    private final class CategoryHeader extends JComponent {

        private final BlockCategory category;

        CategoryHeader(Theme theme, BlockCategory category) {
            this.category = category;
            setAlignmentX(LEFT_ALIGNMENT);
            setOpaque(false);
            setPreferredSize(new Dimension(10, 34));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
            setMinimumSize(new Dimension(10, 34));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            g2.setColor(BlockRenderer.categoryColor(category));
            g2.fillRoundRect(13, 11, 4, 14, 4, 4);
            g2.setFont(Ui.uiFont(Font.BOLD, 12));
            g2.setColor(theme.textSecondary);
            int baseline = (getHeight() - g2.getFontMetrics().getHeight()) / 2 + g2.getFontMetrics().getAscent();
            g2.drawString(category.label(), 26, baseline);
            g2.dispose();
        }
    }

    private final class BlockPaletteItem extends JComponent {

        private final BlockType type;
        private final Block previewBlock;
        private final BlockRenderer.BlockLayout previewLayout;
        private boolean hover;
        private boolean dragging;
        private Point pressPoint;
        private Block dragBlock;
        private BlockGhostWindow ghost;
        private int ghostOffsetX;
        private int ghostOffsetY;

        static final int ORIGIN_X = 12;
        static final int ORIGIN_Y = 6;
        static final int PADDING = 8;

        BlockPaletteItem(BlockType type) {
            this.type = type;
            this.previewBlock = BlockFactory.newPalettePreview(type);
            this.previewLayout = renderer.layout(previewBlock, 0, 0, true, false);
            setAlignmentX(LEFT_ALIGNMENT);
            setOpaque(false);
            int width = previewLayout.width + ORIGIN_X + PADDING;
            int height = previewLayout.height + ORIGIN_Y * 2;
            setPreferredSize(new Dimension(width, height));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
            setMinimumSize(new Dimension(80, height));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(I18n.t(type.isExpression()
                    ? "blocks.palette.tooltip.expression"
                    : "blocks.palette.tooltip.statement"));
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
                public void mousePressed(MouseEvent e) {
                    if (e.isConsumed() || !SwingUtilities.isLeftMouseButton(e)) {
                        return;
                    }
                    pressPoint = e.getPoint();
                    dragging = false;
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (dragging) {
                        dragging = false;
                        if (ghost != null) {
                            ghost.dispose();
                            ghost = null;
                        }
                        Point screen = screenPoint(e);
                        canvas.finishPaletteDrop(type, screen);
                    }
                    pressPoint = null;
                    dragBlock = null;
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)
                            && type.isStatement() && !type.isHat()) {
                        canvas.addStatementToMain(BlockFactory.newBlock(type));
                    }
                }
            });
            // addMouseListener 不会派发拖动事件，拖动由单独的 MouseMotionListener 处理。
            addMouseMotionListener(new MouseAdapter() {
                @Override
                public void mouseDragged(MouseEvent e) {
                    handleDrag(e);
                }
            });
        }

        private void handleDrag(MouseEvent e) {
            if (pressPoint == null || !SwingUtilities.isLeftMouseButton(e)) {
                return;
            }
            if (!dragging) {
                if (e.getPoint().distance(pressPoint) < 4) {
                    return;
                }
                dragging = true;
                dragBlock = BlockFactory.newBlock(type);
                ghostOffsetX = Math.max(0, Math.min(previewLayout.width, pressPoint.x - ORIGIN_X));
                ghostOffsetY = Math.max(0, Math.min(previewLayout.height, pressPoint.y - ORIGIN_Y));
                Window owner = SwingUtilities.getWindowAncestor(BlockPalette.this);
                ghost = new BlockGhostWindow(owner, renderer, dragBlock);
            }
            Point screen = screenPoint(e);
            ghost.showAt(screen.x, screen.y, ghostOffsetX, ghostOffsetY);
            canvas.previewPaletteDrop(type, screen);
        }

        private Point screenPoint(MouseEvent e) {
            Point screen = e.getLocationOnScreen();
            return new Point(screen);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = Ui.smooth(g);
            if (hover) {
                g2.setColor(theme.hover);
                g2.fillRoundRect(6, 2, getWidth() - 12, getHeight() - 4, 12, 12);
            }
            g2.translate(ORIGIN_X, ORIGIN_Y);
            renderer.paint(g2, previewLayout, null, false);
            g2.dispose();
        }
    }
}
