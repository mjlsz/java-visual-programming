package cn.javacn.editor.blocks;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 所有积木的类型与结构定义。表达式积木必须声明在使用它们的语句积木之前，
 * 这样枚举构造参数才能安全引用默认值插槽的类型。
 */
public enum BlockType {

    // ---------------- 表达式积木 ----------------
    NUM_LITERAL("num_literal", BlockCategory.OPERATOR, Kind.EXPRESSION, "blocks.tpl.numLiteral",
            List.of(FieldDef.number("value", "0", 34, 72)), List.of(), false, false),
    TEXT_LITERAL("text_literal", BlockCategory.OPERATOR, Kind.EXPRESSION, "blocks.tpl.textLiteral",
            List.of(FieldDef.textI18n("value", "blocks.default.text", 44, 170)), List.of(), false, false),
    VAR_GET("var_get", BlockCategory.VARIABLE, Kind.EXPRESSION, "blocks.tpl.varGet",
            List.of(FieldDef.textLiteral("var", "x", 40, 110)), List.of(), false, false),
    BOOLEAN_LITERAL("boolean_literal", BlockCategory.OPERATOR, Kind.EXPRESSION, "blocks.tpl.boolean",
            List.of(FieldDef.dropdown("value", "true",
                    FieldOption.i18n("true", "blocks.bool.true"),
                    FieldOption.i18n("false", "blocks.bool.false"))),
            List.of(), false, false),
    MATH_OP("math_op", BlockCategory.OPERATOR, Kind.EXPRESSION, "blocks.tpl.math",
            List.of(FieldDef.dropdown("op", "+",
                    FieldOption.literal("+"), FieldOption.literal("-"), FieldOption.literal("*"),
                    FieldOption.literal("/"), FieldOption.literal("%"))),
            List.of(new InputDef("left", NUM_LITERAL), new InputDef("right", NUM_LITERAL)), false, false),
    COMPARE("compare", BlockCategory.OPERATOR, Kind.EXPRESSION, "blocks.tpl.compare",
            List.of(FieldDef.dropdown("op", "==",
                    FieldOption.literal("=="), FieldOption.literal("!="), FieldOption.literal(">"),
                    FieldOption.literal("<"), FieldOption.literal(">="), FieldOption.literal("<="))),
            List.of(new InputDef("left", NUM_LITERAL), new InputDef("right", NUM_LITERAL)), false, false),
    LOGIC("logic", BlockCategory.OPERATOR, Kind.EXPRESSION, "blocks.tpl.logic",
            List.of(FieldDef.dropdown("op", "&&",
                    FieldOption.i18n("&&", "blocks.op.and"), FieldOption.i18n("||", "blocks.op.or"))),
            List.of(new InputDef("left", BOOLEAN_LITERAL), new InputDef("right", BOOLEAN_LITERAL)), false, false),
    NOT("not", BlockCategory.OPERATOR, Kind.EXPRESSION, "blocks.tpl.not",
            List.of(), List.of(new InputDef("value", BOOLEAN_LITERAL)), false, false),
    RANDOM_NUM("random_num", BlockCategory.OPERATOR, Kind.EXPRESSION, "blocks.tpl.random",
            List.of(), List.of(new InputDef("max", NUM_LITERAL)), false, false),
    TEXT_JOIN("text_join", BlockCategory.OPERATOR, Kind.EXPRESSION, "blocks.tpl.join",
            List.of(), List.of(new InputDef("left", TEXT_LITERAL), new InputDef("right", TEXT_LITERAL)), false, false),
    CUSTOM_EXPRESSION("custom_expression", BlockCategory.JAVA, Kind.EXPRESSION, "blocks.tpl.javaExpression",
            List.of(FieldDef.textLiteral("code", "0", 60, 240)), List.of(), false, false),

    // ---------------- 开始积木 ----------------
    START("start", BlockCategory.START, Kind.HAT, "blocks.tpl.start",
            List.of(), List.of(), true, false),

    // ---------------- 语句积木 ----------------
    PRINT("print", BlockCategory.OUTPUT, Kind.STATEMENT, "blocks.tpl.print",
            List.of(), List.of(new InputDef("value", TEXT_LITERAL)), false, false),
    SHOW_DIALOG("show_dialog", BlockCategory.OUTPUT, Kind.STATEMENT, "blocks.tpl.showDialog",
            List.of(), List.of(new InputDef("value", TEXT_LITERAL)), false, false),
    INPUT_CONSOLE("input_console", BlockCategory.INPUT, Kind.STATEMENT, "blocks.tpl.inputConsole",
            List.of(FieldDef.textLiteral("var", "name", 40, 110)), List.of(), false, false),
    ASK_DIALOG("ask_dialog", BlockCategory.INPUT, Kind.STATEMENT, "blocks.tpl.askDialog",
            List.of(FieldDef.textI18n("prompt", "blocks.default.prompt", 70, 190),
                    FieldDef.textLiteral("var", "name", 40, 110)),
            List.of(), false, false),
    VAR_SET("var_set", BlockCategory.VARIABLE, Kind.STATEMENT, "blocks.tpl.varSet",
            List.of(FieldDef.textLiteral("var", "x", 40, 110)),
            List.of(new InputDef("value", TEXT_LITERAL)), false, false),
    IF_ELSE("if_else", BlockCategory.CONTROL, Kind.STATEMENT, "blocks.tpl.if",
            List.of(), List.of(new InputDef("condition", BOOLEAN_LITERAL)), true, true),
    REPEAT("repeat", BlockCategory.CONTROL, Kind.STATEMENT, "blocks.tpl.repeat",
            List.of(), List.of(new InputDef("count", NUM_LITERAL)), true, false),
    WHILE("while", BlockCategory.CONTROL, Kind.STATEMENT, "blocks.tpl.while",
            List.of(), List.of(new InputDef("condition", BOOLEAN_LITERAL)), true, false),
    FOR_LOOP("for_loop", BlockCategory.CONTROL, Kind.STATEMENT, "blocks.tpl.for",
            List.of(FieldDef.textLiteral("init", "int i = 0", 38, 150),
                    FieldDef.textLiteral("condition", "i < 10", 34, 140),
                    FieldDef.textLiteral("update", "i++", 28, 100)),
            List.of(), true, false),
    BREAK("break", BlockCategory.CONTROL, Kind.STATEMENT, "blocks.tpl.break",
            List.of(), List.of(), false, false),
    CONTINUE("continue", BlockCategory.CONTROL, Kind.STATEMENT, "blocks.tpl.continue",
            List.of(), List.of(), false, false),
    CUSTOM_STATEMENT("custom_statement", BlockCategory.JAVA, Kind.STATEMENT, "blocks.tpl.javaStatement",
            List.of(FieldDef.textI18n("code", "blocks.default.javaStatement", 90, 240)),
            List.of(), false, false);

    public enum Kind {
        HAT, STATEMENT, EXPRESSION
    }

    private static final Map<String, BlockType> BY_CODE = new LinkedHashMap<>();

    static {
        for (BlockType type : values()) {
            BY_CODE.put(type.code, type);
        }
    }

    private final String code;
    private final BlockCategory category;
    private final Kind kind;
    private final String templateKey;
    private final List<FieldDef> fields;
    private final List<InputDef> inputs;
    private final boolean hasBody;
    private final boolean hasElse;

    BlockType(String code, BlockCategory category, Kind kind, String templateKey,
              List<FieldDef> fields, List<InputDef> inputs, boolean hasBody, boolean hasElse) {
        this.code = code;
        this.category = category;
        this.kind = kind;
        this.templateKey = templateKey;
        this.fields = List.copyOf(fields);
        this.inputs = List.copyOf(inputs);
        this.hasBody = hasBody;
        this.hasElse = hasElse;
    }

    public String code() {
        return code;
    }

    public BlockCategory category() {
        return category;
    }

    public Kind kind() {
        return kind;
    }

    public String templateKey() {
        return templateKey;
    }

    public List<FieldDef> fields() {
        return fields;
    }

    public List<InputDef> inputs() {
        return inputs;
    }

    public boolean hasBody() {
        return hasBody;
    }

    public boolean hasElse() {
        return hasElse;
    }

    public boolean isExpression() {
        return kind == Kind.EXPRESSION;
    }

    public boolean isStatement() {
        return kind == Kind.STATEMENT || kind == Kind.HAT;
    }

    public boolean isHat() {
        return kind == Kind.HAT;
    }

    public FieldDef field(String key) {
        for (FieldDef field : fields) {
            if (field.key().equals(key)) {
                return field;
            }
        }
        return null;
    }

    public InputDef input(String key) {
        for (InputDef input : inputs) {
            if (input.key().equals(key)) {
                return input;
            }
        }
        return null;
    }

    public static BlockType fromCode(String code) {
        BlockType type = BY_CODE.get(code == null ? "" : code.toLowerCase(Locale.ROOT));
        if (type == null) {
            throw new IllegalArgumentException("Unknown block type: " + code);
        }
        return type;
    }

    /**
     * 积木面板中的显示顺序。
     */
    public static List<BlockType> paletteOrder() {
        List<BlockType> order = new ArrayList<>();
        addCategory(order, BlockCategory.OUTPUT);
        addCategory(order, BlockCategory.INPUT);
        addCategory(order, BlockCategory.VARIABLE);
        addCategory(order, BlockCategory.CONTROL);
        addCategory(order, BlockCategory.OPERATOR);
        addCategory(order, BlockCategory.JAVA);
        return order;
    }

    private static void addCategory(List<BlockType> order, BlockCategory category) {
        for (BlockType type : values()) {
            if (type.category == category) {
                order.add(type);
            }
        }
    }
}
