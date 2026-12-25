package cn.javacn.editor.ui;

import cn.javacn.editor.blocks.Block;

import javax.swing.JPanel;
import javax.swing.JWindow;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Window;

/**
 * 拖拽积木时跟随鼠标的半透明预览窗口。
 */
final class BlockGhostWindow {

    private final JWindow window;

    BlockGhostWindow(Window owner, BlockRenderer renderer, Block block) {
        BlockRenderer.BlockLayout layout = renderer.layout(block, 0, 0, false, false);
        this.window = new JWindow(owner);
        window.setFocusableWindowState(false);
        window.setBackground(new Color(0, 0, 0, 0));
        JPanel panel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = Ui.smooth(g);
                g2.translate(1, 1);
                renderer.paint(g2, layout, null, false);
                g2.dispose();
            }
        };
        panel.setOpaque(false);
        panel.setPreferredSize(new Dimension(layout.width + 4, layout.height + 4));
        window.setContentPane(panel);
        window.pack();
    }

    void showAt(int screenX, int screenY, int offsetX, int offsetY) {
        window.setLocation(screenX - offsetX, screenY - offsetY);
        if (!window.isVisible()) {
            window.setVisible(true);
        }
    }

    void dispose() {
        window.dispose();
    }
}
