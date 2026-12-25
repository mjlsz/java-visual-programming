package cn.javacn.editor.ui;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockFactory;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.blocks.FieldDef;
import cn.javacn.editor.blocks.FieldKind;
import cn.javacn.editor.blocks.FieldOption;
import cn.javacn.editor.i18n.I18n;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 积木工作区：绘制积木树，支持从积木面板拖入、在积木之间重新排序/嵌套、
 * 字段编辑、右键菜单、撤销重做和键盘删除。
 */
public final class BlockCanvas extends JComponent {

    private static final int MARGIN_X = 28;
    private static final int MARGIN_Y = 24;
    private static final int RIGHT_PAD = 72;
    private static final int BOTTOM_PAD = 72;
    private static final int GRID = 18;
    private static final int MAX_HISTORY = 120;
    private static final int DRAG_THRESHOLD = 4;
    private static final int STATEMENT_DROP_SLOP = 10;
    private static final int STATEMENT_NEAR = 28;
    private static final int SLOT_DROP_SLOP = 6;

    private final BlockRenderer renderer;
    private Theme theme;
    private Block root;
    private BlockRenderer.BlockLayout layout;
    private Block selected;
    private Runnable onChange;
    private Runnable onSelectionChange;
    private final Deque<Block> undoStack = new ArrayDeque<>();
    private final Deque<Block> redoStack = new ArrayDeque<>();

    // 画布内拖动
    private Block pressBlock;
    private BlockRenderer.BlockLayout pressLayout;
    private Point pressPoint;
    private boolean draggingExisting;
    private BlockGhostWindow ghost;
    private int ghostOffsetX;
    private int ghostOffsetY;
    private DropTarget dropTarget;

    // 从积木面板拖入
    private DropTarget paletteTarget;

    // 字段编辑
    private JTextField fieldEditor;
    private Block editingBlock;
    private FieldDef editingField;

    private static final class DropTarget {
        final BlockRenderer.StackLayout stack;
        final int index;
        final int visualGap;
        final BlockRenderer.SlotLayout slot;

        private DropTarget(BlockRenderer.StackLayout stack, int index, int visualGap) {
            this.stack = stack;
            this.index = index;
            this.visualGap = visualGap;
            this.slot = null;
        }

        private DropTarget(BlockRenderer.SlotLayout slot) {
            this.stack = null;
            this.index = 0;
            this.visualGap = -1;
            this.slot = slot;
        }

        boolean isStatement() {
            return stack != null;
        }
    }

    private record SourceStack(BlockRenderer.StackLayout stack, int index) {
    }

    public BlockCanvas(Theme theme, BlockRenderer renderer, Block root) {
        this.theme = theme;
        this.renderer = renderer;
        this.root = root == null ? BlockFactory.newRoot() : root;
        setLayout(null);
        setOpaque(true);
        setFocusable(true);
        setBackground(theme.editorBg);
        rebuildLayout();
        installMouseHandling();
        installKeyBindings();
    }

    // ------------------------------------------------------------------
    // 对外状态与命令
    // ------------------------------------------------------------------

    public void setOnChange(Runnable listener) {
        this.onChange = listener;
    }

    public void setOnSelectionChange(Runnable listener) {
        this.onSelectionChange = listener;
    }

    public Block getRoot() {
        return root;
    }

    public Block getSelected() {
        return selected;
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    public boolean canDeleteSelection() {
        return selected != null && selected != root;
    }

    public boolean canDuplicateSelection() {
        return selected != null && selected.type.isStatement() && !selected.type.isHat();
    }

    public boolean canMoveSelection(boolean up) {
        if (selected == null || selected.type.isHat()) {
            return false;
        }
        SourceStack source = findSourceStack(selected);
        if (source == null) {
            return false;
        }
        int target = source.index + (up ? -1 : 1);
        return target >= 0 && target < source.stack.list.size();
    }

    public void setRoot(Block newRoot) {
        closeFieldEditor(false);
        cancelExistingDrag();
        paletteTarget = null;
        root = newRoot == null ? BlockFactory.newRoot() : newRoot;
        undoStack.clear();
        redoStack.clear();
        selected = null;
        rebuildLayout();
        fireSelectionChanged();
        requestFocusInWindow();
    }

    public void select(Block block) {
        Block next = block != null && containsBlock(root, block) ? block : null;
        if (next == selected) {
            return;
        }
        selected = next;
        repaint();
        fireSelectionChanged();
    }

    public void undo() {
        commitFieldEdit();
        if (undoStack.isEmpty()) {
            return;
        }
        redoStack.push(root.deepCopy());
        root = undoStack.pop();
        finishHistoryRestore();
    }

    public void redo() {
        commitFieldEdit();
        if (redoStack.isEmpty()) {
            return;
        }
        undoStack.push(root.deepCopy());
        root = redoStack.pop();
        finishHistoryRestore();
    }

    private void finishHistoryRestore() {
        closeFieldEditor(false);
        cancelExistingDrag();
        paletteTarget = null;
        selected = null;
        rebuildLayout();
        afterMutation();
    }

    public void deleteSelection() {
        commitFieldEdit();
        if (selected == null || selected == root) {
            return;
        }
        if (selected.type.isExpression()) {
            BlockRenderer.SlotLayout slot = findSlotFor(layout, selected);
            if (slot == null) {
                return;
            }
            pushUndo();
            slot.owner.block.inputs.put(slot.def.key(), null);
        } else {
            SourceStack source = findSourceStack(selected);
            if (source == null) {
                return;
            }
            pushUndo();
            source.stack.list.remove(selected);
        }
        selected = null;
        afterMutation();
        requestFocusInWindow();
    }

    public void duplicateSelection() {
        commitFieldEdit();
        if (selected == null || !selected.type.isStatement() || selected.type.isHat()) {
            return;
        }
        SourceStack source = findSourceStack(selected);
        if (source == null) {
            return;
        }
        Block copy = selected.deepCopy();
        pushUndo();
        source.stack.list.add(source.index + 1, copy);
        selected = copy;
        afterMutation();
        requestFocusInWindow();
    }

    public void moveSelection(boolean up) {
        commitFieldEdit();
        if (selected == null || selected.type.isHat()) {
            return;
        }
        SourceStack source = findSourceStack(selected);
        if (source == null) {
            return;
        }
        int target = source.index + (up ? -1 : 1);
        if (target < 0 || target >= source.stack.list.size()) {
            return;
        }
        pushUndo();
        source.stack.list.remove(source.index);
        source.stack.list.add(target, selected);
        afterMutation();
        requestFocusInWindow();
    }

    public void clearWorkspace() {
        commitFieldEdit();
        if (root.body.isEmpty()) {
            return;
        }
        pushUndo();
        root.body.clear();
        selected = null;
        afterMutation();
        requestFocusInWindow();
    }

    public void addStatementToMain(Block block) {
        if (block == null || !block.type.isStatement() || block.type.isHat()) {
            return;
        }
        commitFieldEdit();
        pushUndo();
        root.body.add(block);
        selected = block;
        afterMutation();
        requestFocusInWindow();
    }

    public void applyTheme(Theme newTheme) {
        commitFieldEdit();
        theme = newTheme;
        setBackground(newTheme.editorBg);
        repaint();
    }

    public void scrollToTop() {
        Container parent = getParent();
        if (parent instanceof JViewport viewport) {
            viewport.setViewPosition(new Point(0, 0));
        }
    }

    public void commitFieldEdit() {
        closeFieldEditor(true);
    }

    // ------------------------------------------------------------------
    // 历史记录与变更通知
    // ------------------------------------------------------------------

    private void pushUndo() {
        undoStack.push(root.deepCopy());
        while (undoStack.size() > MAX_HISTORY) {
            undoStack.removeLast();
        }
        redoStack.clear();
    }

    private void afterMutation() {
        rebuildLayout();
        if (onChange != null) {
            onChange.run();
        }
        fireSelectionChanged();
        repaint();
    }

    private void fireSelectionChanged() {
        if (onSelectionChange != null) {
            onSelectionChange.run();
        }
    }

    private void rebuildLayout() {
        layout = renderer.layout(root, MARGIN_X, MARGIN_Y, false, true);
        revalidate();
        repaint();
    }

    // ------------------------------------------------------------------
    // 绘制
    // ------------------------------------------------------------------

    @Override
    public Dimension getPreferredSize() {
        int width = layout == null ? 700 : layout.x + layout.width + RIGHT_PAD;
        int height = layout == null ? 520 : layout.y + layout.height + BOTTOM_PAD;
        Container parent = getParent();
        if (parent instanceof JViewport viewport) {
            width = Math.max(width, viewport.getWidth());
            height = Math.max(height, viewport.getHeight());
        }
        return new Dimension(Math.max(420, width), Math.max(300, height));
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        // 自定义 JComponent 没有 UI 委托，必须自己填满不透明背景；
        // 否则 JViewport 的缓冲会把其他位置的旧像素透出，出现窗口内容重影。
        g.setColor(getBackground());
        g.fillRect(0, 0, getWidth(), getHeight());
        Graphics2D g2 = Ui.smooth(g);
        paintGrid(g2);
        if (layout != null) {
            renderer.paint(g2, layout, selected, true);
        }
        DropTarget target = dropTarget != null ? dropTarget : paletteTarget;
        if (target != null) {
            paintDropTarget(g2, target);
        }
        g2.dispose();
    }

    private void paintGrid(Graphics2D g2) {
        Rectangle clip = g2.getClipBounds();
        if (clip == null) {
            clip = new Rectangle(0, 0, getWidth(), getHeight());
        }
        g2.setColor(Ui.alpha(theme.muted, theme.dark ? 70 : 75));
        int startX = Math.max(0, clip.x / GRID * GRID);
        int startY = Math.max(0, clip.y / GRID * GRID);
        for (int y = startY; y < clip.y + clip.height; y += GRID) {
            for (int x = startX; x < clip.x + clip.width; x += GRID) {
                g2.fillOval(x, y, 1, 1);
            }
        }
        g2.setColor(Ui.alpha(theme.border, 110));
        g2.drawLine(0, 0, getWidth(), 0);
        g2.drawLine(0, 0, 0, getHeight());
    }

    private void paintDropTarget(Graphics2D g2, DropTarget target) {
        if (target.isStatement()) {
            BlockRenderer.StackLayout stack = target.stack;
            int y;
            if (stack.empty || target.visualGap < 0 || stack.insertionY.isEmpty()) {
                y = stack.y + stack.height / 2;
            } else {
                int gap = Math.max(0, Math.min(stack.insertionY.size() - 1, target.visualGap));
                y = stack.insertionY.get(gap);
            }
            int x = stack.x - 4;
            int width = stack.width + 8;
            g2.setColor(new Color(255, 255, 255, 180));
            g2.fillRoundRect(x - 1, y - 4, width + 2, 9, 8, 8);
            g2.setColor(theme.accent);
            g2.fillRoundRect(x, y - 3, width, 7, 7, 7);
            g2.setColor(Ui.alpha(theme.accent, 80));
            g2.fillRoundRect(x, y - 1, width, 4, 4, 4);
        } else {
            Rectangle rect = target.slot.rect;
            Graphics2D g3 = (Graphics2D) g2.create();
            g3.setColor(Ui.alpha(theme.accent, 50));
            g3.fillRoundRect(rect.x - 3, rect.y - 3, rect.width + 6, rect.height + 6, 12, 12);
            g3.setColor(theme.accent);
            g3.setStroke(new java.awt.BasicStroke(2.4f));
            g3.drawRoundRect(rect.x - 3, rect.y - 3, rect.width + 6, rect.height + 6, 12, 12);
            g3.dispose();
        }
    }

    // ------------------------------------------------------------------
    // 命中测试
    // ------------------------------------------------------------------

    private BlockRenderer.FieldLayout fieldAt(Point p) {
        List<BlockRenderer.BlockLayout> blocks = new ArrayList<>();
        collectLayouts(layout, blocks, new ArrayList<>(), new ArrayList<>());
        BlockRenderer.FieldLayout best = null;
        for (BlockRenderer.BlockLayout block : blocks) {
            for (BlockRenderer.FieldLayout field : block.fields) {
                if (field.rect.contains(p) && (best == null || block.depth > best.owner.depth)) {
                    best = field;
                }
            }
        }
        return best;
    }

    private BlockRenderer.BlockLayout blockAt(Point p) {
        List<BlockRenderer.BlockLayout> blocks = new ArrayList<>();
        collectLayouts(layout, blocks, new ArrayList<>(), new ArrayList<>());
        BlockRenderer.BlockLayout best = null;
        for (BlockRenderer.BlockLayout block : blocks) {
            if (p.x < block.x || p.y < block.y || p.x > block.x + block.width || p.y > block.y + block.height) {
                continue;
            }
            if (best == null || block.depth > best.depth
                    || (block.depth == best.depth && (long) block.width * block.height
                    < (long) best.width * best.height)) {
                best = block;
            }
        }
        return best;
    }

    private void collectLayouts(BlockRenderer.BlockLayout current, List<BlockRenderer.BlockLayout> blocks,
                                List<BlockRenderer.StackLayout> stacks, List<BlockRenderer.SlotLayout> slots) {
        if (current == null) {
            return;
        }
        blocks.add(current);
        for (BlockRenderer.SlotLayout slot : current.slots) {
            slots.add(slot);
            if (slot.child != null) {
                collectLayouts(slot.child, blocks, stacks, slots);
            }
        }
        for (BlockRenderer.StackLayout stack : current.stacks) {
            stacks.add(stack);
            for (BlockRenderer.BlockLayout child : stack.children) {
                collectLayouts(child, blocks, stacks, slots);
            }
        }
    }

    private BlockRenderer.SlotLayout findSlotFor(BlockRenderer.BlockLayout current, Block target) {
        if (current == null) {
            return null;
        }
        for (BlockRenderer.SlotLayout slot : current.slots) {
            if (slot.child != null) {
                if (slot.child.block == target) {
                    return slot;
                }
                BlockRenderer.SlotLayout nested = findSlotFor(slot.child, target);
                if (nested != null) {
                    return nested;
                }
            }
        }
        for (BlockRenderer.StackLayout stack : current.stacks) {
            for (BlockRenderer.BlockLayout child : stack.children) {
                BlockRenderer.SlotLayout nested = findSlotFor(child, target);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    private SourceStack findSourceStack(Block target) {
        List<BlockRenderer.StackLayout> stacks = new ArrayList<>();
        collectLayouts(layout, new ArrayList<>(), stacks, new ArrayList<>());
        for (BlockRenderer.StackLayout stack : stacks) {
            for (int i = 0; i < stack.children.size(); i++) {
                if (stack.children.get(i).block == target) {
                    return new SourceStack(stack, i);
                }
            }
        }
        return null;
    }

    private static boolean containsBlock(Block current, Block target) {
        if (current == target) {
            return true;
        }
        for (Block child : current.inputs.values()) {
            if (child != null && containsBlock(child, target)) {
                return true;
            }
        }
        for (Block child : current.body) {
            if (containsBlock(child, target)) {
                return true;
            }
        }
        for (Block child : current.elseBody) {
            if (containsBlock(child, target)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 拖放目标
    // ------------------------------------------------------------------

    public void previewPaletteDrop(BlockType type, Point screenPoint) {
        Point p = toCanvasPoint(screenPoint);
        DropTarget target = targetFor(type, p, null);
        if (!sameTarget(paletteTarget, target)) {
            paletteTarget = target;
            repaint();
        }
    }

    public void finishPaletteDrop(BlockType type, Point screenPoint) {
        Point p = toCanvasPoint(screenPoint);
        DropTarget target = targetFor(type, p, null);
        paletteTarget = null;
        if (target == null) {
            repaint();
            return;
        }
        pushUndo();
        Block block = BlockFactory.newBlock(type);
        if (target.isStatement()) {
            int index = Math.max(0, Math.min(target.index, target.stack.list.size()));
            target.stack.list.add(index, block);
        } else {
            target.slot.owner.block.inputs.put(target.slot.def.key(), block);
        }
        selected = block;
        afterMutation();
        requestFocusInWindow();
    }

    public void cancelPaletteDrop() {
        if (paletteTarget != null) {
            paletteTarget = null;
            repaint();
        }
    }

    private static boolean sameTarget(DropTarget a, DropTarget b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null || a.isStatement() != b.isStatement()) {
            return false;
        }
        if (a.isStatement()) {
            return a.stack == b.stack && a.index == b.index;
        }
        return a.slot == b.slot;
    }

    private Point toCanvasPoint(Point screenPoint) {
        Point p = new Point(screenPoint);
        SwingUtilities.convertPointFromScreen(p, this);
        return p;
    }

    private DropTarget targetFor(BlockType type, Point p, Block moving) {
        if (layout == null || p == null || !getVisibleRect().contains(p)) {
            return null;
        }
        return type.isExpression() ? findExpressionTarget(p, moving) : findStatementTarget(p, moving);
    }

    private DropTarget findStatementTarget(Point p, Block moving) {
        List<BlockRenderer.StackLayout> stacks = new ArrayList<>();
        collectLayouts(layout, new ArrayList<>(), stacks, new ArrayList<>());
        SourceStack source = moving == null ? null : findSourceStack(moving);
        Candidate bestContained = null;
        Candidate bestNear = null;
        for (BlockRenderer.StackLayout stack : stacks) {
            if (moving != null && containsBlock(moving, stack.owner.block)) {
                continue;
            }
            Rectangle area = stack.dropArea;
            if (area == null) {
                continue;
            }
            int distance = distanceToRect(p, area);
            if (distance > STATEMENT_NEAR) {
                continue;
            }
            List<BlockRenderer.BlockLayout> effective = new ArrayList<>();
            for (BlockRenderer.BlockLayout child : stack.children) {
                if (child.block != moving) {
                    effective.add(child);
                }
            }
            int index = 0;
            for (BlockRenderer.BlockLayout child : effective) {
                if (p.y > child.y + child.height / 2) {
                    index++;
                }
            }
            int visualGap;
            if (effective.isEmpty()) {
                visualGap = -1;
            } else if (source != null && stack == source.stack) {
                visualGap = index <= source.index ? index : index + 1;
                if (visualGap > stack.insertionY.size() - 1) {
                    visualGap = stack.insertionY.size() - 1;
                }
            } else {
                visualGap = Math.min(index, stack.insertionY.size() - 1);
            }
            Candidate candidate = new Candidate(stack, index, visualGap, distance,
                    (long) area.width * area.height);
            if (distance == 0) {
                if (bestContained == null || betterContained(candidate, bestContained)) {
                    bestContained = candidate;
                }
            } else if (bestNear == null || betterNear(candidate, bestNear)) {
                bestNear = candidate;
            }
        }
        Candidate chosen = bestContained != null ? bestContained : bestNear;
        return chosen == null ? null : new DropTarget(chosen.stack, chosen.index, chosen.visualGap);
    }

    private static boolean betterContained(Candidate candidate, Candidate current) {
        if (candidate.stack.depth != current.stack.depth) {
            return candidate.stack.depth > current.stack.depth;
        }
        return candidate.area < current.area;
    }

    private static boolean betterNear(Candidate candidate, Candidate current) {
        if (candidate.distance != current.distance) {
            return candidate.distance < current.distance;
        }
        return candidate.stack.depth > current.stack.depth;
    }

    private DropTarget findExpressionTarget(Point p, Block moving) {
        List<BlockRenderer.SlotLayout> slots = new ArrayList<>();
        collectLayouts(layout, new ArrayList<>(), new ArrayList<>(), slots);
        BlockRenderer.SlotLayout best = null;
        for (BlockRenderer.SlotLayout slot : slots) {
            if (moving != null) {
                if (slot.child != null && slot.child.block == moving || containsBlock(moving, slot.owner.block)) {
                    continue;
                }
            }
            Rectangle hit = new Rectangle(slot.rect.x - SLOT_DROP_SLOP, slot.rect.y - SLOT_DROP_SLOP,
                    slot.rect.width + SLOT_DROP_SLOP * 2, slot.rect.height + SLOT_DROP_SLOP * 2);
            if (!hit.contains(p)) {
                continue;
            }
            if (best == null || slot.owner.depth > best.owner.depth
                    || (slot.owner.depth == best.owner.depth && slot.rect.width * slot.rect.height
                    < best.rect.width * best.rect.height)) {
                best = slot;
            }
        }
        return best == null ? null : new DropTarget(best);
    }

    private static int distanceToRect(Point p, Rectangle rect) {
        int dx = 0;
        if (p.x < rect.x) {
            dx = rect.x - p.x;
        } else if (p.x > rect.x + rect.width) {
            dx = p.x - (rect.x + rect.width);
        }
        int dy = 0;
        if (p.y < rect.y) {
            dy = rect.y - p.y;
        } else if (p.y > rect.y + rect.height) {
            dy = p.y - (rect.y + rect.height);
        }
        return Math.max(dx, dy);
    }

    private record Candidate(BlockRenderer.StackLayout stack, int index, int visualGap, int distance, long area) {
    }

    // ------------------------------------------------------------------
    // 鼠标与键盘
    // ------------------------------------------------------------------

    private void installMouseHandling() {
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) {
                    if (fieldEditor != null) {
                        commitFieldEdit();
                    }
                    showContextMenu(e);
                    e.consume();
                    return;
                }
                if (!SwingUtilities.isLeftMouseButton(e)) {
                    return;
                }
                if (fieldEditor != null) {
                    commitFieldEdit();
                    return;
                }
                BlockRenderer.FieldLayout field = fieldAt(e.getPoint());
                if (field != null) {
                    selected = field.owner.block;
                    repaint();
                    fireSelectionChanged();
                    if (field.def.kind() == FieldKind.DROPDOWN) {
                        showDropdown(field);
                    } else {
                        openFieldEditor(field);
                    }
                    pressBlock = null;
                    pressPoint = null;
                    return;
                }
                BlockRenderer.BlockLayout hit = blockAt(e.getPoint());
                if (hit == null || hit.block.type.isHat()) {
                    selected = null;
                    fireSelectionChanged();
                    repaint();
                    pressBlock = null;
                    pressPoint = null;
                    return;
                }
                selected = hit.block;
                pressBlock = hit.block;
                pressLayout = hit;
                pressPoint = e.getPoint();
                draggingExisting = false;
                repaint();
                fireSelectionChanged();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (pressBlock == null || pressLayout == null || pressPoint == null
                        || !SwingUtilities.isLeftMouseButton(e)) {
                    return;
                }
                if (!draggingExisting) {
                    if (e.getPoint().distance(pressPoint) < DRAG_THRESHOLD) {
                        return;
                    }
                    draggingExisting = true;
                    Block copy = pressBlock.deepCopy();
                    ghostOffsetX = Math.max(0, Math.min(pressLayout.width, pressPoint.x - pressLayout.x));
                    ghostOffsetY = Math.max(0, Math.min(pressLayout.height, pressPoint.y - pressLayout.y));
                    Window owner = SwingUtilities.getWindowAncestor(BlockCanvas.this);
                    ghost = new BlockGhostWindow(owner, renderer, copy);
                    setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                }
                Point screen = e.getLocationOnScreen();
                ghost.showAt(screen.x, screen.y, ghostOffsetX, ghostOffsetY);
                DropTarget target = targetFor(pressBlock.type, e.getPoint(), pressBlock);
                if (!sameTarget(dropTarget, target)) {
                    dropTarget = target;
                    repaint();
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (draggingExisting && pressBlock != null) {
                    if (ghost != null) {
                        ghost.dispose();
                        ghost = null;
                    }
                    DropTarget target = targetFor(pressBlock.type, e.getPoint(), pressBlock);
                    if (target != null) {
                        if (pressBlock.type.isExpression()) {
                            applyExpressionMove(pressBlock, target);
                        } else {
                            applyStatementMove(pressBlock, target);
                        }
                    }
                    draggingExisting = false;
                    pressBlock = null;
                    pressLayout = null;
                    pressPoint = null;
                    dropTarget = null;
                    setCursor(Cursor.getDefaultCursor());
                    repaint();
                    return;
                }
                pressBlock = null;
                pressLayout = null;
                pressPoint = null;
                draggingExisting = false;
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                if (fieldEditor != null) {
                    return;
                }
                if (fieldAt(e.getPoint()) != null) {
                    setCursor(Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR));
                    return;
                }
                BlockRenderer.BlockLayout hit = blockAt(e.getPoint());
                if (hit != null && !hit.block.type.isHat()) {
                    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                } else {
                    setCursor(Cursor.getDefaultCursor());
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    private void installKeyBindings() {
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "blocks.delete");
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0), "blocks.delete");
        getActionMap().put("blocks.delete", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                deleteSelection();
            }
        });
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "blocks.escape");
        getActionMap().put("blocks.escape", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (fieldEditor != null) {
                    closeFieldEditor(false);
                } else if (draggingExisting) {
                    cancelExistingDrag();
                } else {
                    select(null);
                }
            }
        });
    }

    private void applyStatementMove(Block moving, DropTarget target) {
        SourceStack source = findSourceStack(moving);
        if (source == null || target.stack == null) {
            return;
        }
        if (source.stack == target.stack && target.index == source.index) {
            return;
        }
        pushUndo();
        source.stack.list.remove(moving);
        int index = Math.max(0, Math.min(target.index, target.stack.list.size()));
        target.stack.list.add(index, moving);
        selected = moving;
        afterMutation();
    }

    private void applyExpressionMove(Block moving, DropTarget target) {
        if (target.slot == null || (target.slot.child != null && target.slot.child.block == moving)) {
            return;
        }
        BlockRenderer.SlotLayout source = findSlotFor(layout, moving);
        if (source == null) {
            return;
        }
        pushUndo();
        source.owner.block.inputs.put(source.def.key(), null);
        target.slot.owner.block.inputs.put(target.slot.def.key(), moving);
        selected = moving;
        afterMutation();
    }

    private void cancelExistingDrag() {
        if (ghost != null) {
            ghost.dispose();
            ghost = null;
        }
        draggingExisting = false;
        pressBlock = null;
        pressLayout = null;
        pressPoint = null;
        dropTarget = null;
        setCursor(Cursor.getDefaultCursor());
    }

    // ------------------------------------------------------------------
    // 字段编辑
    // ------------------------------------------------------------------

    private void openFieldEditor(BlockRenderer.FieldLayout field) {
        commitFieldEdit();
        Block block = field.owner.block;
        FieldDef def = field.def;
        JTextField editor = new JTextField(block.field(def.key()));
        editor.setFont(Ui.uiFont(Font.PLAIN, 13));
        editor.setBackground(new Color(255, 255, 255));
        editor.setForeground(new Color(15, 23, 42));
        editor.setCaretColor(theme.accent);
        editor.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(theme.accent, 1),
                BorderFactory.createEmptyBorder(2, 6, 2, 6)));
        int width = Math.max(field.rect.width, 88);
        editor.setBounds(field.rect.x, field.rect.y, Math.min(width, getWidth() - field.rect.x - 4), field.rect.height);
        fieldEditor = editor;
        editingBlock = block;
        editingField = def;
        add(editor);
        revalidate();
        repaint();
        editor.requestFocusInWindow();
        editor.selectAll();
        editor.addActionListener(event -> closeFieldEditor(true));
        editor.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    e.consume();
                    closeFieldEditor(false);
                }
            }
        });
        editor.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                closeFieldEditor(true);
            }
        });
    }

    private void closeFieldEditor(boolean save) {
        if (fieldEditor == null) {
            return;
        }
        JTextField editor = fieldEditor;
        Block block = editingBlock;
        FieldDef def = editingField;
        fieldEditor = null;
        editingBlock = null;
        editingField = null;
        String value = editor.getText();
        remove(editor);
        revalidate();
        repaint();
        if (save && block != null && def != null && containsBlock(root, block)) {
            String previous = block.field(def.key());
            String next = normalizeFieldValue(def, value, previous);
            if (!next.equals(previous)) {
                pushUndo();
                block.fields.put(def.key(), next);
                selected = block;
                afterMutation();
            }
        }
        if (isShowing()) {
            requestFocusInWindow();
        }
    }

    private static String normalizeFieldValue(FieldDef def, String value, String previous) {
        if (def.kind() == FieldKind.NUMBER) {
            String trimmed = value == null ? "" : value.trim();
            if (trimmed.isEmpty()) {
                return "0";
            }
            try {
                Integer.parseInt(trimmed);
                return trimmed;
            } catch (NumberFormatException e) {
                return previous;
            }
        }
        return value == null ? "" : value;
    }

    private void showDropdown(BlockRenderer.FieldLayout field) {
        commitFieldEdit();
        FieldDef def = field.def;
        Block block = field.owner.block;
        String current = block.field(def.key());
        JPopupMenu menu = new JPopupMenu();
        for (FieldOption option : def.options()) {
            JMenuItem item = new JMenuItem(option.display());
            if (option.value().equals(current)) {
                item.setFont(Ui.uiFont(Font.BOLD, 13));
            }
            item.addActionListener(event -> applyFieldValue(block, def, option.value()));
            menu.add(item);
        }
        stylePopup(menu);
        menu.show(this, field.rect.x, field.rect.y + field.rect.height);
    }

    private void applyFieldValue(Block block, FieldDef def, String value) {
        String previous = block.field(def.key());
        if (value == null || value.equals(previous)) {
            return;
        }
        pushUndo();
        block.fields.put(def.key(), value);
        selected = block;
        afterMutation();
    }

    // ------------------------------------------------------------------
    // 右键菜单
    // ------------------------------------------------------------------

    private void showContextMenu(MouseEvent e) {
        commitFieldEdit();
        BlockRenderer.BlockLayout hit = blockAt(e.getPoint());
        Block block = hit == null ? null : hit.block;
        if (block != null && !block.type.isHat()) {
            selected = block;
            fireSelectionChanged();
            repaint();
        } else if (block != null && block.type.isHat()) {
            selected = null;
            fireSelectionChanged();
            repaint();
        } else {
            selected = null;
            fireSelectionChanged();
            repaint();
        }
        JPopupMenu menu = new JPopupMenu();
        if (block != null && block.type.isHat()) {
            JMenuItem clear = new JMenuItem(I18n.t("blocks.clear"));
            clear.setEnabled(!root.body.isEmpty());
            clear.addActionListener(event -> clearWorkspace());
            menu.add(clear);
        } else if (block != null) {
            if (block.type.isStatement()) {
                JMenuItem duplicate = new JMenuItem(I18n.t("blocks.duplicate"));
                duplicate.setEnabled(canDuplicateSelection());
                duplicate.addActionListener(event -> duplicateSelection());
                menu.add(duplicate);
                JMenuItem up = new JMenuItem(I18n.t("blocks.moveUp"));
                up.setEnabled(canMoveSelection(true));
                up.addActionListener(event -> moveSelection(true));
                menu.add(up);
                JMenuItem down = new JMenuItem(I18n.t("blocks.moveDown"));
                down.setEnabled(canMoveSelection(false));
                down.addActionListener(event -> moveSelection(false));
                menu.add(down);
                menu.addSeparator();
            }
            JMenuItem delete = new JMenuItem(I18n.t("blocks.delete"));
            delete.setEnabled(canDeleteSelection());
            delete.addActionListener(event -> deleteSelection());
            menu.add(delete);
            menu.addSeparator();
            JMenuItem clear = new JMenuItem(I18n.t("blocks.clear"));
            clear.setEnabled(!root.body.isEmpty());
            clear.addActionListener(event -> clearWorkspace());
            menu.add(clear);
        } else {
            JMenuItem clear = new JMenuItem(I18n.t("blocks.clear"));
            clear.setEnabled(!root.body.isEmpty());
            clear.addActionListener(event -> clearWorkspace());
            menu.add(clear);
        }
        stylePopup(menu);
        menu.show(this, e.getX(), e.getY());
    }

    private void stylePopup(JPopupMenu menu) {
        menu.setBackground(theme.surface);
        menu.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(theme.dark ? theme.border : theme.borderStrong),
                BorderFactory.createEmptyBorder(4, 0, 4, 0)));
        for (java.awt.Component component : menu.getComponents()) {
            if (component instanceof JMenuItem item) {
                item.setFont(Ui.uiFont(Font.PLAIN, 13));
                item.setForeground(theme.text);
                item.setBackground(theme.surface);
                item.setOpaque(true);
                item.setBorder(BorderFactory.createEmptyBorder(5, 14, 5, 18));
            }
        }
    }
}
