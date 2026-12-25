package cn.javacn.editor.blocks;

import cn.javacn.editor.i18n.I18n;

/**
 * 创建带默认字段与默认子表达式的积木，以及内置示例程序。
 */
public final class BlockFactory {

    private BlockFactory() {
    }

    public static Block newBlock(BlockType type) {
        Block block = new Block(type);
        for (FieldDef field : type.fields()) {
            block.fields.put(field.key(), field.defaultValue());
        }
        for (InputDef input : type.inputs()) {
            block.inputs.put(input.key(), newBlock(input.defaultType()));
        }
        // 有些插槽的默认值需要比表达式积木的通用默认值更实用
        if (type == BlockType.REPEAT) {
            block.inputs.put("count", numberLiteral("3"));
        } else if (type == BlockType.RANDOM_NUM) {
            block.inputs.put("max", numberLiteral("10"));
        } else if (type == BlockType.TEXT_JOIN) {
            block.inputs.put("left", textLiteral(I18n.t("blocks.default.text")));
            block.inputs.put("right", textLiteral(I18n.t("blocks.default.world")));
        }
        return block;
    }

    public static Block newRoot() {
        return newBlock(BlockType.START);
    }

    /**
     * 积木面板中的小预览：缩短默认提示文字，避免预览过宽。
     */
    public static Block newPalettePreview(BlockType type) {
        Block block = newBlock(type);
        switch (type) {
            case ASK_DIALOG -> {
                block.fields.put("prompt", "…");
                block.fields.put("var", "x");
            }
            case INPUT_CONSOLE -> block.fields.put("var", "x");
            case VAR_SET -> {
                block.fields.put("var", "x");
                block.inputs.put("value", textLiteral(I18n.t("blocks.preview.text")));
            }
            case PRINT, SHOW_DIALOG -> block.inputs.put("value", textLiteral(I18n.t("blocks.preview.text")));
            case TEXT_JOIN -> {
                block.inputs.put("left", textLiteral(I18n.t("blocks.preview.text")));
                block.inputs.put("right", textLiteral(I18n.t("blocks.preview.text")));
            }
            case FOR_LOOP -> {
                block.fields.put("init", "i=0");
                block.fields.put("condition", "i<10");
                block.fields.put("update", "i++");
            }
            case CUSTOM_STATEMENT, CUSTOM_EXPRESSION -> block.fields.put("code", "…");
            default -> {
            }
        }
        return block;
    }

    public static Block newStarterProgram() {
        Block root = newRoot();
        Block print = newBlock(BlockType.PRINT);
        print.inputs.put("value", textLiteral(I18n.t("blocks.default.helloWorld")));
        root.body.add(print);
        return root;
    }

    public static Block newSampleProgram() {
        Block root = newRoot();
        String nameVar = I18n.t("blocks.sample.varName");
        String greetingVar = I18n.t("blocks.sample.varGreeting");

        Block ask = newBlock(BlockType.ASK_DIALOG);
        ask.fields.put("prompt", I18n.t("blocks.sample.prompt"));
        ask.fields.put("var", nameVar);
        root.body.add(ask);

        Block setGreeting = newBlock(BlockType.VAR_SET);
        setGreeting.fields.put("var", greetingVar);
        Block join = newBlock(BlockType.TEXT_JOIN);
        join.inputs.put("left", textLiteral(I18n.t("blocks.sample.helloPrefix")));
        join.inputs.put("right", varGet(nameVar));
        setGreeting.inputs.put("value", join);
        root.body.add(setGreeting);

        Block show = newBlock(BlockType.SHOW_DIALOG);
        show.inputs.put("value", varGet(greetingVar));
        root.body.add(show);

        Block repeat = newBlock(BlockType.REPEAT);
        repeat.inputs.put("count", numberLiteral("3"));
        Block repeatPrint = newBlock(BlockType.PRINT);
        repeatPrint.inputs.put("value", varGet(greetingVar));
        repeat.body.add(repeatPrint);
        root.body.add(repeat);

        Block ifElse = newBlock(BlockType.IF_ELSE);
        Block compare = newBlock(BlockType.COMPARE);
        compare.fields.put("op", "!=");
        compare.inputs.put("left", varGet(greetingVar));
        compare.inputs.put("right", textLiteral(""));
        ifElse.inputs.put("condition", compare);
        Block nice = newBlock(BlockType.PRINT);
        nice.inputs.put("value", textLiteral(I18n.t("blocks.sample.nice")));
        ifElse.body.add(nice);
        Block anon = newBlock(BlockType.PRINT);
        anon.inputs.put("value", textLiteral(I18n.t("blocks.sample.anon")));
        ifElse.elseBody.add(anon);
        root.body.add(ifElse);
        return root;
    }

    public static Block textLiteral(String value) {
        Block block = newBlock(BlockType.TEXT_LITERAL);
        block.fields.put("value", value == null ? "" : value);
        return block;
    }

    public static Block numberLiteral(String value) {
        Block block = newBlock(BlockType.NUM_LITERAL);
        block.fields.put("value", value == null ? "0" : value);
        return block;
    }

    public static Block varGet(String name) {
        Block block = newBlock(BlockType.VAR_GET);
        block.fields.put("var", name == null ? "" : name);
        return block;
    }
}
