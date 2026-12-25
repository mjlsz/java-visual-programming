package cn.javacn.editor.ui;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockCategory;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.blocks.FieldDef;
import cn.javacn.editor.blocks.FieldKind;
import cn.javacn.editor.blocks.FieldOption;
import cn.javacn.editor.blocks.InputDef;
import cn.javacn.editor.i18n.I18n;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 积木的测量、布局与绘制。工作区、积木面板和拖拽预览共用这一个渲染器。
 */
public final class BlockRenderer {

    public static final int EXPR_H = 34;
    public static final int BAR_H = 40;
    public static final int ROOT_BAR_H = 44;
    public static final int ROOT_MIN_BODY = 88;
    public static final int BODY_MIN_H = 38;
    public static final int COMPACT_BODY_H = 12;
    public static final int ELSE_BAR_H = 32;
    public static final int FOOTER_H = 16;
    public static final int TAB_H = 5;
    public static final int NOTCH_H = 5;
    public static final int NOTCH_X = 14;
    public static final int NOTCH_W = 18;
    public static final int BODY_INDENT = 14;
    public static final int SPINE = 8;
    public static final int ROOT_FOOTER = 8;
    public static final int FIELD_H = 26;
    public static final int SLOT_EMPTY_W = 68;
    public static final int SLOT_PAD = 3;
    public static final int EXPR_PAD_X = 8;
    public static final int STATEMENT_PAD_X = 12;
    public static final int BODY_TOP_PAD = 6;
    public static final int BODY_VERTICAL_PAD = 12;
    public static final int ROOT_MIN_WIDTH = 270;

    private static final Color FIELD_BG = new Color(255, 255, 255, 242);
    private static final Color FIELD_BORDER = new Color(15, 23, 42, 60);
    private static final Color FIELD_TEXT = new Color(15, 23, 42);
    private static final Color SHADOW = new Color(15, 23, 42, 42);
    private static final Color SLOT_EMPTY_BG = new Color(0, 0, 0, 46);
    private static final Color SLOT_EMPTY_BORDER = new Color(255, 255, 255, 105);

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(field|slot):([^}]+)\\}");

    private enum SegmentKind {
        TEXT, FIELD, SLOT
    }

    private static final class Segment {
        final SegmentKind kind;
        final String text;
        final FieldDef field;
        final InputDef input;

        private Segment(SegmentKind kind, String text, FieldDef field, InputDef input) {
            this.kind = kind;
            this.text = text;
            this.field = field;
            this.input = input;
        }

        static Segment text(String text) {
            return new Segment(SegmentKind.TEXT, text, null, null);
        }

        static Segment field(FieldDef field) {
            return new Segment(SegmentKind.FIELD, null, field, null);
        }

        static Segment slot(InputDef input) {
            return new Segment(SegmentKind.SLOT, null, null, input);
        }
    }

    private record Size(int width, int height) {
    }

    public static final class FieldLayout {
        public final BlockLayout owner;
        public final FieldDef def;
        public final Rectangle rect;

        FieldLayout(BlockLayout owner, FieldDef def, Rectangle rect) {
            this.owner = owner;
            this.def = def;
            this.rect = rect;
        }
    }

    public static final class SlotLayout {
        public final BlockLayout owner;
        public final InputDef def;
        public final Rectangle rect;
        public BlockLayout child;

        SlotLayout(BlockLayout owner, InputDef def, Rectangle rect) {
            this.owner = owner;
            this.def = def;
            this.rect = rect;
        }
    }

    public static final class StackLayout {
        public final BlockLayout owner;
        public final List<Block> list;
        public final String name;
        public final int depth;
        public int x;
        public int y;
        public int width;
        public int height;
        public boolean empty;
        public Rectangle dropArea;
        public final List<BlockLayout> children = new ArrayList<>();
        public final List<Integer> insertionY = new ArrayList<>();

        StackLayout(BlockLayout owner, List<Block> list, String name, int depth) {
            this.owner = owner;
            this.list = list;
            this.name = name;
            this.depth = depth;
        }
    }

    public static final class BlockLayout {
        public final Block block;
        public final int x;
        public final int y;
        public final int width;
        public final int height;
        public final int depth;
        public int barHeight;
        public int bodyY;
        public int bodyHeight;
        public int elseY = -1;
        public int elseHeight;
        public int footerY;
        public StackLayout bodyStack;
        public StackLayout elseStack;
        public final List<FieldLayout> fields = new ArrayList<>();
        public final List<SlotLayout> slots = new ArrayList<>();
        public final List<StackLayout> stacks = new ArrayList<>();

        BlockLayout(Block block, int x, int y, int width, int height, int depth) {
            this.block = block;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.depth = depth;
        }
    }

    private final Font labelFont;
    private final Font fieldFont;
    private final Font hintFont;
    private final FontMetrics labelMetrics;
    private final FontMetrics fieldMetrics;
    private final FontMetrics hintMetrics;
    private final Map<BlockType, List<Segment>> segments = new EnumMap<>(BlockType.class);

    public BlockRenderer() {
        labelFont = Ui.uiFont(Font.BOLD, 13);
        fieldFont = Ui.uiFont(Font.PLAIN, 13);
        hintFont = Ui.uiFont(Font.PLAIN, 12);
        BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = scratch.createGraphics();
        g.setFont(labelFont);
        labelMetrics = g.getFontMetrics();
        g.setFont(fieldFont);
        fieldMetrics = g.getFontMetrics();
        g.setFont(hintFont);
        hintMetrics = g.getFontMetrics();
        g.dispose();
    }

    public static Color categoryColor(BlockCategory category) {
        return switch (category) {
            case START -> new Color(0x4F46E5);
            case OUTPUT -> new Color(0x2563EB);
            case INPUT -> new Color(0x0891B2);
            case VARIABLE -> new Color(0xEA580C);
            case CONTROL -> new Color(0xA16207);
            case OPERATOR -> new Color(0x16A34A);
            case JAVA -> new Color(0x7C3AED);
        };
    }

    public static Color darken(Color color, float ratio) {
        return Ui.mix(color, Color.BLACK, ratio);
    }

    // ------------------------------------------------------------------
    // 测量与布局
    // ------------------------------------------------------------------

    public BlockLayout layout(Block root, int x, int y, boolean compact, boolean showHints) {
        IdentityHashMap<Block, Size> cache = new IdentityHashMap<>();
        return position(root, x, y, cache, compact, 0);
    }

    public BlockLayout layoutPreview(Block block) {
        return layout(block, 0, 0, true, false);
    }

    private Size measure(Block block, IdentityHashMap<Block, Size> cache, boolean compact) {
        Size cached = cache.get(block);
        if (cached != null) {
            return cached;
        }
        Size size;
        if (block.type.isExpression()) {
            int width = measureSegmentsWidth(block, cache, compact) + EXPR_PAD_X * 2;
            size = new Size(width, EXPR_H);
        } else if (block.type == BlockType.START) {
            int header = measureSegmentsWidth(block, cache, compact) + STATEMENT_PAD_X * 2;
            int maxChild = maxChildWidth(block.body, cache, compact);
            int bodyHeight = block.body.isEmpty() ? ROOT_MIN_BODY : stackHeight(block.body, cache, compact) + BODY_VERTICAL_PAD;
            int width = Math.max(ROOT_MIN_WIDTH, Math.max(header, maxChild + BODY_INDENT * 2));
            size = new Size(width, ROOT_BAR_H + bodyHeight + ROOT_FOOTER);
        } else {
            int header = measureSegmentsWidth(block, cache, compact) + STATEMENT_PAD_X * 2;
            int maxChild = Math.max(maxChildWidth(block.body, cache, compact),
                    maxChildWidth(block.elseBody, cache, compact));
            int width = Math.max(header, maxChild + BODY_INDENT * 2);
            int height;
            if (!block.type.hasBody()) {
                height = BAR_H + TAB_H;
            } else {
                int bodyHeight = block.body.isEmpty() ? (compact ? COMPACT_BODY_H : BODY_MIN_H)
                        : stackHeight(block.body, cache, compact) + BODY_VERTICAL_PAD;
                int elsePart = 0;
                if (block.type.hasElse()) {
                    int elseHeight = block.elseBody.isEmpty() ? (compact ? COMPACT_BODY_H : BODY_MIN_H)
                            : stackHeight(block.elseBody, cache, compact) + BODY_VERTICAL_PAD;
                    elsePart = ELSE_BAR_H + elseHeight;
                }
                height = BAR_H + bodyHeight + elsePart + FOOTER_H + TAB_H;
            }
            size = new Size(width, height);
        }
        cache.put(block, size);
        return size;
    }

    private int maxChildWidth(List<Block> children, IdentityHashMap<Block, Size> cache, boolean compact) {
        int max = 0;
        for (Block child : children) {
            max = Math.max(max, measure(child, cache, compact).width);
        }
        return max;
    }

    private int stackHeight(List<Block> children, IdentityHashMap<Block, Size> cache, boolean compact) {
        int total = 0;
        for (int i = 0; i < children.size(); i++) {
            total += measure(children.get(i), cache, compact).height;
            if (i + 1 < children.size()) {
                total -= TAB_H;
            }
        }
        return total;
    }

    private List<Segment> segments(BlockType type) {
        return segments.computeIfAbsent(type, t -> {
            String template = I18n.t(t.templateKey());
            List<Segment> list = new ArrayList<>();
            Matcher matcher = PLACEHOLDER.matcher(template);
            int last = 0;
            while (matcher.find()) {
                if (matcher.start() > last) {
                    list.add(Segment.text(template.substring(last, matcher.start())));
                }
                String kind = matcher.group(1);
                String key = matcher.group(2);
                if ("field".equals(kind)) {
                    FieldDef field = t.field(key);
                    if (field != null) {
                        list.add(Segment.field(field));
                    } else {
                        list.add(Segment.text(matcher.group()));
                    }
                } else {
                    InputDef input = t.input(key);
                    if (input != null) {
                        list.add(Segment.slot(input));
                    } else {
                        list.add(Segment.text(matcher.group()));
                    }
                }
                last = matcher.end();
            }
            if (last < template.length()) {
                list.add(Segment.text(template.substring(last)));
            }
            return List.copyOf(list);
        });
    }

    private int measureSegmentsWidth(Block block, IdentityHashMap<Block, Size> cache, boolean compact) {
        int width = 0;
        for (Segment segment : segments(block.type)) {
            switch (segment.kind) {
                case TEXT -> width += labelMetrics.stringWidth(segment.text);
                case FIELD -> width += fieldWidth(block, segment.field) + 4;
                case SLOT -> width += slotWidth(block, segment.input, cache, compact) + 4;
            }
        }
        return width;
    }

    private int fieldWidth(Block block, FieldDef def) {
        String value = block.field(def.key());
        if (def.kind() == FieldKind.DROPDOWN) {
            int max = 0;
            for (FieldOption option : def.options()) {
                max = Math.max(max, fieldMetrics.stringWidth(option.display()));
            }
            return Math.max(40, max + 30);
        }
        int width = fieldMetrics.stringWidth(value == null ? "" : value) + 18;
        return Math.max(def.minWidth(), Math.min(def.maxWidth(), width));
    }

    private int slotWidth(Block block, InputDef input, IdentityHashMap<Block, Size> cache, boolean compact) {
        Block child = block.input(input.key());
        if (child == null) {
            return SLOT_EMPTY_W;
        }
        return measure(child, cache, compact).width + SLOT_PAD * 2;
    }

    private BlockLayout position(Block block, int x, int y, IdentityHashMap<Block, Size> cache,
                                 boolean compact, int depth) {
        Size size = measure(block, cache, compact);
        BlockLayout layout = new BlockLayout(block, x, y, size.width, size.height, depth);
        if (block.type.isExpression()) {
            layout.barHeight = EXPR_H;
            placeSegments(block, layout, x, y, EXPR_H, cache, compact, true);
            return layout;
        }
        if (block.type == BlockType.START) {
            layout.barHeight = ROOT_BAR_H;
            placeSegments(block, layout, x, y, ROOT_BAR_H, cache, compact, false);
            layout.bodyY = y + ROOT_BAR_H;
            layout.bodyHeight = size.height - ROOT_BAR_H - ROOT_FOOTER;
            layout.footerY = layout.bodyY + layout.bodyHeight;
            int stackX = x + BODY_INDENT;
            int stackWidth = size.width - BODY_INDENT * 2;
            if (block.body.isEmpty()) {
                layout.bodyStack = emptyStack(layout, block.body, "body", stackX, layout.bodyY, stackWidth,
                        layout.bodyHeight, depth, x);
            } else {
                layout.bodyStack = placeStack(layout, block.body, "body", stackX, layout.bodyY + BODY_TOP_PAD,
                        stackWidth, layout.bodyY, layout.bodyHeight, cache, compact, depth, x);
            }
            layout.stacks.add(layout.bodyStack);
            return layout;
        }
        // 语句积木
        layout.barHeight = BAR_H;
        placeSegments(block, layout, x, y, BAR_H, cache, compact, false);
        if (!block.type.hasBody()) {
            layout.bodyY = y + BAR_H;
            layout.footerY = layout.bodyY;
            return layout;
        }
        layout.bodyY = y + BAR_H;
        int stackX = x + BODY_INDENT;
        int stackWidth = size.width - BODY_INDENT * 2;
        if (block.body.isEmpty()) {
            layout.bodyHeight = compact ? COMPACT_BODY_H : BODY_MIN_H;
            layout.bodyStack = emptyStack(layout, block.body, "body", stackX, layout.bodyY, stackWidth,
                    layout.bodyHeight, depth, x);
        } else {
            int stackH = stackHeight(block.body, cache, compact);
            layout.bodyHeight = stackH + BODY_VERTICAL_PAD;
            layout.bodyStack = placeStack(layout, block.body, "body", stackX, layout.bodyY + BODY_TOP_PAD,
                    stackWidth, layout.bodyY, layout.bodyHeight, cache, compact, depth, x);
        }
        layout.stacks.add(layout.bodyStack);
        int footerY = layout.bodyY + layout.bodyHeight;
        if (block.type.hasElse()) {
            layout.elseY = footerY;
            int elseTop = footerY + ELSE_BAR_H;
            if (block.elseBody.isEmpty()) {
                layout.elseHeight = compact ? COMPACT_BODY_H : BODY_MIN_H;
                layout.elseStack = emptyStack(layout, block.elseBody, "else", stackX, elseTop, stackWidth,
                        layout.elseHeight, depth, x);
                layout.elseStack.dropArea = new Rectangle(x + BODY_INDENT - 6, elseTop,
                        size.width - 2 * (BODY_INDENT - 6), layout.elseHeight);
            } else {
                int stackH = stackHeight(block.elseBody, cache, compact);
                layout.elseHeight = stackH + BODY_VERTICAL_PAD;
                layout.elseStack = placeStack(layout, block.elseBody, "else", stackX, elseTop + BODY_TOP_PAD,
                        stackWidth, elseTop, layout.elseHeight, cache, compact, depth, x);
            }
            layout.stacks.add(layout.elseStack);
            footerY = elseTop + layout.elseHeight;
        }
        layout.footerY = footerY;
        return layout;
    }

    private StackLayout emptyStack(BlockLayout owner, List<Block> list, String name, int x, int y, int width,
                                   int bodyHeight, int depth, int blockX) {
        StackLayout stack = new StackLayout(owner, list, name, depth + 1);
        stack.x = x;
        stack.y = y + BODY_TOP_PAD;
        stack.width = width;
        stack.height = Math.max(0, bodyHeight - BODY_TOP_PAD * 2);
        stack.empty = true;
        stack.dropArea = new Rectangle(blockX + BODY_INDENT - 6, y, owner.width - 2 * (BODY_INDENT - 6), bodyHeight);
        stack.insertionY.add(stack.y + stack.height / 2);
        return stack;
    }

    private StackLayout placeStack(BlockLayout owner, List<Block> list, String name, int x, int y, int width,
                                   int bodyY, int bodyHeight, IdentityHashMap<Block, Size> cache, boolean compact,
                                   int depth, int blockX) {
        StackLayout stack = new StackLayout(owner, list, name, depth + 1);
        stack.x = x;
        stack.y = y;
        stack.width = width;
        stack.empty = false;
        stack.dropArea = new Rectangle(blockX + BODY_INDENT - 6, bodyY, owner.width - 2 * (BODY_INDENT - 6), bodyHeight);
        int currentY = y;
        for (Block child : list) {
            BlockLayout childLayout = position(child, x, currentY, cache, compact, depth + 1);
            stack.children.add(childLayout);
            currentY = childLayout.y + childLayout.height - TAB_H;
        }
        int count = stack.children.size();
        stack.height = stack.children.get(count - 1).y + stack.children.get(count - 1).height - y;
        for (int i = 0; i <= count; i++) {
            if (i == 0) {
                stack.insertionY.add(stack.children.get(0).y);
            } else if (i == count) {
                BlockLayout last = stack.children.get(count - 1);
                stack.insertionY.add(last.y + last.height - TAB_H);
            } else {
                stack.insertionY.add(stack.children.get(i).y);
            }
        }
        return stack;
    }

    private void placeSegments(Block block, BlockLayout layout, int barX, int barY, int barHeight,
                               IdentityHashMap<Block, Size> cache, boolean compact, boolean expression) {
        int cursor = barX + (expression ? EXPR_PAD_X : STATEMENT_PAD_X);
        int fieldY = barY + (barHeight - FIELD_H) / 2;
        int slotY = barY + (barHeight - EXPR_H) / 2;
        for (Segment segment : segments(block.type)) {
            switch (segment.kind) {
                case TEXT -> cursor += labelMetrics.stringWidth(segment.text);
                case FIELD -> {
                    int width = fieldWidth(block, segment.field);
                    layout.fields.add(new FieldLayout(layout, segment.field,
                            new Rectangle(cursor + 2, fieldY, width, FIELD_H)));
                    cursor += width + 4;
                }
                case SLOT -> {
                    Block child = block.input(segment.input.key());
                    int width = child == null ? SLOT_EMPTY_W : measure(child, cache, compact).width + SLOT_PAD * 2;
                    SlotLayout slot = new SlotLayout(layout, segment.input,
                            new Rectangle(cursor + 2, slotY, width, EXPR_H));
                    if (child != null) {
                        slot.child = position(child, slot.rect.x + SLOT_PAD, slotY, cache, compact, layout.depth + 1);
                    }
                    layout.slots.add(slot);
                    cursor += width + 4;
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 绘制
    // ------------------------------------------------------------------

    public void paint(Graphics2D g, BlockLayout layout, Block selected, boolean showHints) {
        paintBlock(g, layout, selected, showHints);
    }

    private void paintBlock(Graphics2D g, BlockLayout layout, Block selected, boolean showHints) {
        Block block = layout.block;
        Color base = categoryColor(block.type.category());
        boolean expression = block.type.isExpression();
        boolean root = block.type == BlockType.START;
        boolean hasBody = block.type.hasBody() || root;

        // 阴影
        g.setColor(SHADOW);
        Shape shadowShape = expression ? new RoundRectangle2D.Double(layout.x, layout.y + 3, layout.width,
                layout.height, 11, 11) : (root ? rootShape(layout) : statementShape(layout));
        g.fill(shadowShape);

        if (expression) {
            g.setColor(base);
            g.fill(new RoundRectangle2D.Double(layout.x, layout.y, layout.width, layout.height, 11, 11));
        } else {
            g.setColor(base);
            g.fill(root ? rootShape(layout) : statementShape(layout));
        }

        if (hasBody) {
            Color bodyColor = darken(base, 0.13f);
            if (root) {
                drawBodyBackground(g, layout.x + SPINE, layout.bodyY, layout.width - SPINE * 2,
                        layout.bodyHeight, bodyColor, true);
            } else {
                drawBodyBackground(g, layout.x + SPINE, layout.bodyY, layout.width - SPINE * 2,
                        layout.bodyHeight, bodyColor, false);
                if (layout.elseY >= 0) {
                    drawBodyBackground(g, layout.x + SPINE, layout.elseY + ELSE_BAR_H, layout.width - SPINE * 2,
                            layout.elseHeight, bodyColor, true);
                }
            }
        }

        // 顶部栏文字与字段
        paintBarText(g, layout, layout.x, layout.y, layout.barHeight, expression);
        for (FieldLayout field : layout.fields) {
            paintField(g, layout.block, field);
        }
        for (SlotLayout slot : layout.slots) {
            if (slot.child == null) {
                paintEmptySlot(g, slot.rect);
            }
        }

        if (layout.elseY >= 0) {
            g.setColor(Color.WHITE);
            g.setFont(labelFont);
            int baseline = layout.elseY + (ELSE_BAR_H - labelMetrics.getHeight()) / 2 + labelMetrics.getAscent();
            g.drawString(I18n.t("blocks.else"), layout.x + STATEMENT_PAD_X, baseline);
        }

        // 提示文字
        if (showHints) {
            if (root && layout.bodyStack.empty) {
                drawHint(g, layout.x + SPINE + 8, layout.bodyY, layout.width - (SPINE + 8) * 2,
                        layout.bodyHeight, I18n.t("blocks.canvas.empty"));
            } else if (!root && layout.bodyStack != null && layout.bodyStack.empty) {
                drawHint(g, layout.x + SPINE + 8, layout.bodyY, layout.width - (SPINE + 8) * 2,
                        layout.bodyHeight, I18n.t("blocks.canvas.bodyHint"));
            }
            if (layout.elseStack != null && layout.elseStack.empty) {
                drawHint(g, layout.x + SPINE + 8, layout.elseY + ELSE_BAR_H,
                        layout.width - (SPINE + 8) * 2, layout.elseHeight, I18n.t("blocks.canvas.bodyHint"));
            }
        }

        // 嵌套表达式
        for (SlotLayout slot : layout.slots) {
            if (slot.child != null) {
                paintBlock(g, slot.child, selected, showHints);
            }
        }
        // 嵌套语句
        for (StackLayout stack : layout.stacks) {
            for (BlockLayout child : stack.children) {
                paintBlock(g, child, selected, showHints);
            }
        }

        if (selected != null && selected == block) {
            Shape shape = expression ? new RoundRectangle2D.Double(layout.x, layout.y, layout.width, layout.height, 11, 11)
                    : (root ? rootShape(layout) : statementShape(layout));
            g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(15, 23, 42, 130));
            g.draw(shape);
            g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(Color.WHITE);
            g.draw(shape);
        }
    }

    private void drawBodyBackground(Graphics2D g, int x, int y, int width, int height, Color color, boolean bottomRound) {
        if (width <= 0 || height <= 0) {
            return;
        }
        g.setColor(color);
        if (bottomRound) {
            double r = 9;
            Path2D path = new Path2D.Double();
            path.moveTo(x, y);
            path.lineTo(x + width, y);
            path.lineTo(x + width, y + height - r);
            path.quadTo(x + width, y + height, x + width - r, y + height);
            path.lineTo(x + r, y + height);
            path.quadTo(x, y + height, x, y + height - r);
            path.closePath();
            g.fill(path);
        } else {
            g.fillRoundRect(x, y, width, height, 10, 10);
        }
    }

    private void paintBarText(Graphics2D g, BlockLayout layout, int barX, int barY, int barHeight, boolean expression) {
        int cursor = barX + (expression ? EXPR_PAD_X : STATEMENT_PAD_X);
        int baseline = barY + (barHeight - labelMetrics.getHeight()) / 2 + labelMetrics.getAscent();
        g.setFont(labelFont);
        for (Segment segment : segments(layout.block.type)) {
            switch (segment.kind) {
                case TEXT -> {
                    g.setColor(Color.WHITE);
                    g.drawString(segment.text, cursor, baseline);
                    cursor += labelMetrics.stringWidth(segment.text);
                }
                case FIELD -> {
                    FieldLayout fl = fieldLayout(layout, segment.field.key());
                    cursor += (fl == null ? 0 : fl.rect.width) + 4;
                }
                case SLOT -> {
                    SlotLayout sl = slotLayout(layout, segment.input.key());
                    cursor += (sl == null ? SLOT_EMPTY_W : sl.rect.width) + 4;
                }
            }
        }
    }

    private static FieldLayout fieldLayout(BlockLayout layout, String key) {
        for (FieldLayout field : layout.fields) {
            if (field.def.key().equals(key)) {
                return field;
            }
        }
        return null;
    }

    private static SlotLayout slotLayout(BlockLayout layout, String key) {
        for (SlotLayout slot : layout.slots) {
            if (slot.def.key().equals(key)) {
                return slot;
            }
        }
        return null;
    }

    private void paintField(Graphics2D g, Block block, FieldLayout fieldLayout) {
        Rectangle rect = fieldLayout.rect;
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setColor(FIELD_BG);
        g2.fill(new RoundRectangle2D.Double(rect.x, rect.y, rect.width, rect.height, 7, 7));
        g2.setColor(FIELD_BORDER);
        g2.setStroke(new BasicStroke(1f));
        g2.draw(new RoundRectangle2D.Double(rect.x + 0.5, rect.y + 0.5, rect.width - 1, rect.height - 1, 7, 7));
        g2.setFont(fieldFont);
        g2.setColor(FIELD_TEXT);
        FieldDef def = fieldLayout.def;
        String value = block.field(def.key());
        String display;
        if (def.kind() == FieldKind.DROPDOWN) {
            display = dropdownDisplay(def, value);
        } else {
            display = value == null ? "" : value;
        }
        int textWidth = rect.width - 14 - (def.kind() == FieldKind.DROPDOWN ? 12 : 0);
        display = ellipsize(display, fieldMetrics, Math.max(1, textWidth));
        int baseline = rect.y + (rect.height - fieldMetrics.getHeight()) / 2 + fieldMetrics.getAscent();
        g2.drawString(display, rect.x + 7, baseline);
        if (def.kind() == FieldKind.DROPDOWN) {
            int cx = rect.x + rect.width - 13;
            int cy = rect.y + rect.height / 2;
            g2.setColor(new Color(71, 85, 105));
            Path2D chevron = new Path2D.Double();
            chevron.moveTo(cx - 3.5, cy - 1.5);
            chevron.lineTo(cx, cy + 2);
            chevron.lineTo(cx + 3.5, cy - 1.5);
            chevron.closePath();
            g2.fill(chevron);
        }
        g2.dispose();
    }

    public static String dropdownDisplay(FieldDef def, String value) {
        for (FieldOption option : def.options()) {
            if (option.value().equals(value)) {
                return option.display();
            }
        }
        return value == null ? "" : value;
    }

    private void paintEmptySlot(Graphics2D g, Rectangle rect) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setColor(SLOT_EMPTY_BG);
        g2.fill(new RoundRectangle2D.Double(rect.x, rect.y, rect.width, rect.height, 8, 8));
        g2.setColor(SLOT_EMPTY_BORDER);
        g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                1f, new float[]{4f, 3f}, 0f));
        g2.draw(new RoundRectangle2D.Double(rect.x + 0.8, rect.y + 0.8, rect.width - 1.6, rect.height - 1.6, 8, 8));
        g2.setFont(hintFont);
        g2.setColor(new Color(255, 255, 255, 205));
        String hint = ellipsize(I18n.t("blocks.canvas.slotHint"), hintMetrics, Math.max(1, rect.width - 12));
        int baseline = rect.y + (rect.height - hintMetrics.getHeight()) / 2 + hintMetrics.getAscent();
        g2.drawString(hint, rect.x + (rect.width - hintMetrics.stringWidth(hint)) / 2, baseline);
        g2.dispose();
    }

    private void drawHint(Graphics2D g, int x, int y, int width, int height, String text) {
        String display = ellipsize(text, hintMetrics, Math.max(1, width - 8));
        g.setFont(hintFont);
        g.setColor(new Color(255, 255, 255, 190));
        int baseline = y + (height - hintMetrics.getHeight()) / 2 + hintMetrics.getAscent();
        g.drawString(display, x + (width - hintMetrics.stringWidth(display)) / 2, baseline);
    }

    private String ellipsize(String text, FontMetrics metrics, int maxWidth) {
        if (text == null) {
            return "";
        }
        if (metrics.stringWidth(text) <= maxWidth) {
            return text;
        }
        String value = text;
        while (value.length() > 1 && metrics.stringWidth(value + "…") > maxWidth) {
            value = value.substring(0, value.length() - 1);
        }
        return value + "…";
    }

    public int textWidth(String text, boolean label) {
        return (label ? labelMetrics : fieldMetrics).stringWidth(text == null ? "" : text);
    }

    private Shape rootShape(BlockLayout layout) {
        double x = layout.x;
        double y = layout.y;
        double w = layout.width;
        double h = layout.height;
        double top = 18;
        double bottom = 12;
        Path2D path = new Path2D.Double();
        path.moveTo(x, y + top);
        path.quadTo(x, y, x + top, y);
        path.lineTo(x + w - top, y);
        path.quadTo(x + w, y, x + w, y + top);
        path.lineTo(x + w, y + h - bottom);
        path.quadTo(x + w, y + h, x + w - bottom, y + h);
        path.lineTo(x + bottom, y + h);
        path.quadTo(x, y + h, x, y + h - bottom);
        path.closePath();
        return path;
    }

    private Shape statementShape(BlockLayout layout) {
        double x = layout.x;
        double y = layout.y;
        double w = layout.width;
        double bottom = layout.y + layout.height - TAB_H;
        double r = 10;
        double nx = x + NOTCH_X;
        double nx2 = nx + NOTCH_W;
        Path2D path = new Path2D.Double();
        path.moveTo(x, y + r);
        path.quadTo(x, y, x + r, y);
        path.lineTo(nx, y);
        path.lineTo(nx, y + NOTCH_H);
        path.lineTo(nx2, y + NOTCH_H);
        path.lineTo(nx2, y);
        path.lineTo(x + w - r, y);
        path.quadTo(x + w, y, x + w, y + r);
        path.lineTo(x + w, bottom - r);
        path.quadTo(x + w, bottom, x + w - r, bottom);
        path.lineTo(nx2, bottom);
        path.lineTo(nx2, bottom + TAB_H);
        path.lineTo(nx, bottom + TAB_H);
        path.lineTo(nx, bottom);
        path.lineTo(x + r, bottom);
        path.quadTo(x, bottom, x, bottom - r);
        path.closePath();
        return path;
    }
}
