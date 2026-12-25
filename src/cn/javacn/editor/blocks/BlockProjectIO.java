package cn.javacn.editor.blocks;

import cn.javacn.editor.core.FileSupport;
import cn.javacn.editor.i18n.I18n;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 积木项目文件（.jblocks）的读取与保存，格式为可读的 JSON。
 */
public final class BlockProjectIO {

    /** 单个项目文件的大小上限，避免损坏或恶意文件耗尽内存。 */
    public static final long MAX_PROJECT_SIZE = 16L * 1024L * 1024L;
    private static final int FORMAT_VERSION = 1;

    private BlockProjectIO() {
    }

    public static void save(Block root, Path file) throws IOException {
        save(root, null, false, file);
    }

    /**
     * 保存积木树以及可选的 Java 手改代码。
     *
     * @param javaSource 手动编辑的 Java 源码；没有则为 null
     * @param codeMode   打开项目时是否进入 Java 代码模式
     */
    public static void save(Block root, String javaSource, boolean codeMode, Path file) throws IOException {
        if (root == null || root.type != BlockType.START) {
            throw new IOException(I18n.t("blocks.error.invalidFile"));
        }
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("format", "java-visual-programming");
        document.put("version", 1);
        document.put("program", blockToMap(root));
        if (javaSource != null) {
            document.put("java", javaSource);
        }
        if (codeMode) {
            document.put("mode", "code");
        }
        byte[] content = MiniJson.stringify(document).getBytes(StandardCharsets.UTF_8);
        if (content.length > MAX_PROJECT_SIZE) {
            throw new IOException(I18n.t("blocks.error.tooLarge"));
        }
        FileSupport.writeAtomic(file, content);
    }

    public record Project(Block root, String javaSource, boolean codeMode) {
    }

    public static Block load(Path file) throws IOException {
        return loadProject(file).root();
    }

    public static Project loadProject(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IOException(I18n.t("blocks.error.invalidFile"));
        }
        if (Files.size(file) > MAX_PROJECT_SIZE) {
            throw new IOException(I18n.t("blocks.error.tooLarge"));
        }
        String text;
        try {
            text = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IOException(e.getMessage(), e);
        }
        Object parsed;
        try {
            parsed = MiniJson.parse(text);
        } catch (RuntimeException e) {
            throw new IOException(I18n.t("blocks.error.invalidFile"), e);
        }
        if (!(parsed instanceof Map<?, ?> document)) {
            throw new IOException(I18n.t("blocks.error.invalidFile"));
        }
        Object format = document.get("format");
        if (format != null && !"java-visual-programming".equals(format)) {
            throw new IOException(I18n.t("blocks.error.invalidFile"));
        }
        Object version = document.get("version");
        if (version != null) {
            if (!(version instanceof Number number)) {
                throw new IOException(I18n.t("blocks.error.invalidFile"));
            }
            if (number.doubleValue() > FORMAT_VERSION) {
                throw new IOException(I18n.f("blocks.error.unsupportedVersion", version));
            }
        }
        Object program = document.get("program");
        if (!(program instanceof Map<?, ?> programMap)) {
            throw new IOException(I18n.t("blocks.error.invalidFile"));
        }
        Block root;
        try {
            root = blockFromMap(programMap);
        } catch (IllegalArgumentException e) {
            throw new IOException(e.getMessage() == null ? I18n.t("blocks.error.invalidFile") : e.getMessage(), e);
        }
        if (root.type != BlockType.START) {
            throw new IOException(I18n.t("blocks.error.invalidFile"));
        }
        root.fields.clear();
        root.inputs.clear();
        String javaSource = document.get("java") instanceof String value ? value : null;
        boolean codeMode = javaSource != null && "code".equals(document.get("mode"));
        return new Project(root, javaSource, codeMode);
    }

    private static Map<String, Object> blockToMap(Block block) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", block.type.code());
        if (!block.fields.isEmpty()) {
            Map<String, Object> fields = new LinkedHashMap<>();
            fields.putAll(block.fields);
            map.put("fields", fields);
        }
        if (!block.inputs.isEmpty()) {
            Map<String, Object> inputs = new LinkedHashMap<>();
            for (Map.Entry<String, Block> entry : block.inputs.entrySet()) {
                inputs.put(entry.getKey(), entry.getValue() == null ? null : blockToMap(entry.getValue()));
            }
            map.put("inputs", inputs);
        }
        if (!block.body.isEmpty()) {
            map.put("body", listToMaps(block.body));
        }
        if (!block.elseBody.isEmpty()) {
            map.put("else", listToMaps(block.elseBody));
        }
        return map;
    }

    private static List<Object> listToMaps(List<Block> blocks) {
        List<Object> list = new ArrayList<>();
        for (Block block : blocks) {
            list.add(blockToMap(block));
        }
        return list;
    }

    private static Block blockFromMap(Map<?, ?> map) {
        Object typeValue = map.get("type");
        if (!(typeValue instanceof String typeCode)) {
            throw new IllegalArgumentException(I18n.t("blocks.error.invalidFile"));
        }
        BlockType type;
        try {
            type = BlockType.fromCode(typeCode);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(I18n.f("blocks.error.unknownBlock", typeCode));
        }
        Block block = BlockFactory.newBlock(type);
        Object fieldsValue = map.get("fields");
        if (fieldsValue instanceof Map<?, ?> fieldsMap) {
            for (Map.Entry<?, ?> entry : fieldsMap.entrySet()) {
                String key = String.valueOf(entry.getKey());
                if (type.field(key) != null && entry.getValue() != null) {
                    block.fields.put(key, String.valueOf(entry.getValue()));
                }
            }
        }
        Object inputsValue = map.get("inputs");
        if (inputsValue instanceof Map<?, ?> inputsMap) {
            for (InputDef input : type.inputs()) {
                if (!inputsMap.containsKey(input.key())) {
                    continue;
                }
                Object value = inputsMap.get(input.key());
                if (value == null) {
                    block.inputs.put(input.key(), null);
                } else if (value instanceof Map<?, ?> childMap) {
                    Block child = blockFromMap(childMap);
                    if (!child.type.isExpression()) {
                        throw new IllegalArgumentException(I18n.t("blocks.error.invalidFile"));
                    }
                    block.inputs.put(input.key(), child);
                } else {
                    throw new IllegalArgumentException(I18n.t("blocks.error.invalidFile"));
                }
            }
        }
        if (type.hasBody()) {
            readList(map.get("body"), block.body);
        }
        if (type.hasElse()) {
            readList(map.get("else"), block.elseBody);
        }
        return block;
    }

    private static void readList(Object value, List<Block> target) {
        if (!(value instanceof List<?> list)) {
            return;
        }
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> childMap)) {
                throw new IllegalArgumentException(I18n.t("blocks.error.invalidFile"));
            }
            Block child = blockFromMap(childMap);
            if (!child.type.isStatement() || child.type.isHat()) {
                throw new IllegalArgumentException(I18n.t("blocks.error.invalidFile"));
            }
            target.add(child);
        }
    }
}
