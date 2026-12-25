package cn.javacn.editor.blocks;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 积木树模型。语句积木包含 body / elseBody 子列表，表达式积木通过 inputs 嵌套。
 */
public final class Block {

    public final BlockType type;
    public final Map<String, String> fields = new LinkedHashMap<>();
    public final Map<String, Block> inputs = new LinkedHashMap<>();
    public final List<Block> body = new ArrayList<>();
    public final List<Block> elseBody = new ArrayList<>();

    public Block(BlockType type) {
        this.type = type;
    }

    public String field(String key) {
        FieldDef def = type.field(key);
        String value = fields.get(key);
        if (value != null) {
            return value;
        }
        return def != null ? def.defaultValue() : "";
    }

    public Block input(String key) {
        return inputs.get(key);
    }

    public Block deepCopy() {
        Block copy = new Block(type);
        copy.fields.putAll(fields);
        for (Map.Entry<String, Block> entry : inputs.entrySet()) {
            copy.inputs.put(entry.getKey(), entry.getValue() == null ? null : entry.getValue().deepCopy());
        }
        for (Block child : body) {
            copy.body.add(child.deepCopy());
        }
        for (Block child : elseBody) {
            copy.elseBody.add(child.deepCopy());
        }
        return copy;
    }

    @Override
    public String toString() {
        return type.code() + fields;
    }
}
