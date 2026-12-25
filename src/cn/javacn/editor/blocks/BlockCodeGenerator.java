package cn.javacn.editor.blocks;

import cn.javacn.editor.i18n.I18n;

/**
 * 把积木树转换为可直接编译运行的 Java 源代码。
 *
 * 生成的程序把变量保存在 Map 中，并附带若干容错转换函数，
 * 这样即使积木里的值插槽为空或类型混用，也能生成合法、可运行的 Java。
 */
public final class BlockCodeGenerator {

    private BlockCodeGenerator() {
    }

    public static String generate(Block root) {
        StringBuilder out = new StringBuilder();
        out.append("// ").append(I18n.t("blocks.generatedHeader")).append('\n');
        out.append("import java.util.HashMap;\n");
        out.append("import java.util.Map;\n");
        out.append("import java.util.Objects;\n");
        out.append("import java.util.Scanner;\n");
        out.append("import javax.swing.JOptionPane;\n\n");
        out.append("public class Main {\n");
        out.append("    private static final Map<String, Object> vars = new HashMap<>();\n\n");
        out.append("    public static void main(String[] args) {\n");
        out.append("        vars.clear();\n");
        out.append("        Scanner scanner = new Scanner(System.in);\n");
        if (root != null) {
            for (Block block : root.body) {
                emitStatement(out, block, 2);
            }
        }
        out.append("    }\n\n");
        appendHelpers(out);
        out.append("}\n");
        return out.toString();
    }

    private static void emitStatement(StringBuilder out, Block block, int depth) {
        if (block == null) {
            return;
        }
        String ind = "    ".repeat(depth);
        switch (block.type) {
            case PRINT -> {
                out.append(ind).append("System.out.println(")
                        .append(expr(block.input("value"), "\"\""))
                        .append(");\n");
            }
            case SHOW_DIALOG -> {
                out.append(ind).append("JOptionPane.showMessageDialog(null, ")
                        .append(expr(block.input("value"), "\"\""))
                        .append(");\n");
            }
            case INPUT_CONSOLE -> {
                out.append(ind).append("vars.put(").append(quote(block.field("var")))
                        .append(", scanner.nextLine());\n");
            }
            case ASK_DIALOG -> {
                out.append(ind).append("vars.put(").append(quote(block.field("var")))
                        .append(", Objects.toString(JOptionPane.showInputDialog(null, ")
                        .append(quote(block.field("prompt")))
                        .append("), \"\"));\n");
            }
            case VAR_SET -> {
                out.append(ind).append("vars.put(").append(quote(block.field("var")))
                        .append(", ").append(expr(block.input("value"), "\"\"")).append(");\n");
            }
            case IF_ELSE -> {
                out.append(ind).append("if (toBool(")
                        .append(expr(block.input("condition"), "Boolean.FALSE"))
                        .append(")) {\n");
                emitBody(out, block.body, depth + 1);
                if (!block.elseBody.isEmpty()) {
                    out.append(ind).append("} else {\n");
                    emitBody(out, block.elseBody, depth + 1);
                }
                out.append(ind).append("}\n");
            }
            case REPEAT -> {
                out.append(ind).append("for (int i = 0, n = toInt(")
                        .append(expr(block.input("count"), "0"))
                        .append("); i < n; i++) {\n");
                emitBody(out, block.body, depth + 1);
                out.append(ind).append("}\n");
            }
            case WHILE -> {
                out.append(ind).append("while (toBool(")
                        .append(expr(block.input("condition"), "Boolean.FALSE"))
                        .append(")) {\n");
                emitBody(out, block.body, depth + 1);
                out.append(ind).append("}\n");
            }
            case FOR_LOOP -> {
                out.append(ind).append("for (")
                        .append(stripTrailingSemicolon(block.field("init"))).append("; ")
                        .append(stripTrailingSemicolon(block.field("condition"))).append("; ")
                        .append(stripTrailingSemicolon(block.field("update"))).append(") {\n");
                emitBody(out, block.body, depth + 1);
                out.append(ind).append("}\n");
            }
            case BREAK -> out.append(ind).append("break;\n");
            case CONTINUE -> out.append(ind).append("continue;\n");
            case CUSTOM_STATEMENT -> appendRawStatement(out, block.field("code"), ind);
            default -> {
                // 非语句积木放在这里会被忽略
            }
        }
    }

    private static void emitBody(StringBuilder out, java.util.List<Block> body, int depth) {
        for (Block child : body) {
            emitStatement(out, child, depth);
        }
    }

    private static String expr(Block block, String fallback) {
        if (block == null) {
            return fallback;
        }
        return switch (block.type) {
            case TEXT_LITERAL -> quote(block.field("value"));
            case NUM_LITERAL -> Integer.toString(intValue(block.field("value")));
            case VAR_GET -> "vars.get(" + quote(block.field("var")) + ")";
            case BOOLEAN_LITERAL -> "true".equals(block.field("value")) ? "Boolean.TRUE" : "Boolean.FALSE";
            case MATH_OP -> mathExpr(block);
            case COMPARE -> compareExpr(block);
            case LOGIC -> "Boolean.valueOf(toBool(" + expr(block.input("left"), "Boolean.FALSE")
                    + ") " + ("||".equals(block.field("op")) ? "||" : "&&")
                    + " toBool(" + expr(block.input("right"), "Boolean.FALSE") + "))";
            case NOT -> "Boolean.valueOf(!toBool(" + expr(block.input("value"), "Boolean.FALSE") + "))";
            case RANDOM_NUM -> "Integer.valueOf(1 + (int) (Math.random() * Math.max(1, toInt("
                    + expr(block.input("max"), "0") + "))))";
            case TEXT_JOIN -> "(String.valueOf(" + expr(block.input("left"), "\"\"")
                    + ") + String.valueOf(" + expr(block.input("right"), "\"\"") + "))";
            case CUSTOM_EXPRESSION -> {
                String raw = block.field("code");
                yield "(" + (raw == null || raw.isBlank() ? "0" : raw.trim()) + ")";
            }
            default -> fallback;
        };
    }

    private static String stripTrailingSemicolon(String value) {
        String text = value == null ? "" : value.trim();
        while (text.endsWith(";")) {
            text = text.substring(0, text.length() - 1).trim();
        }
        return text;
    }

    private static void appendRawStatement(StringBuilder out, String code, String indent) {
        String text = code == null ? "" : code.replace("\r\n", "\n").replace('\r', '\n').trim();
        if (text.isEmpty()) {
            return;
        }
        out.append(indent).append(text.replace("\n", "\n" + indent)).append('\n');
    }

    private static String mathExpr(Block block) {
        String op = block.field("op");
        String left = "toInt(" + expr(block.input("left"), "0") + ")";
        String right = "toInt(" + expr(block.input("right"), "0") + ")";
        String code = switch (op) {
            case "-" -> left + " - " + right;
            case "*" -> left + " * " + right;
            case "/" -> "div(" + left + ", " + right + ")";
            case "%" -> "mod(" + left + ", " + right + ")";
            default -> left + " + " + right;
        };
        return "Integer.valueOf(" + code + ")";
    }

    private static String compareExpr(Block block) {
        String op = block.field("op");
        String left = expr(block.input("left"), "0");
        String right = expr(block.input("right"), "0");
        return switch (op) {
            case "!=" -> "Boolean.valueOf(!eq(" + left + ", " + right + "))";
            case ">" -> "Boolean.valueOf(toDouble(" + left + ") > toDouble(" + right + "))";
            case "<" -> "Boolean.valueOf(toDouble(" + left + ") < toDouble(" + right + "))";
            case ">=" -> "Boolean.valueOf(toDouble(" + left + ") >= toDouble(" + right + "))";
            case "<=" -> "Boolean.valueOf(toDouble(" + left + ") <= toDouble(" + right + "))";
            default -> "Boolean.valueOf(eq(" + left + ", " + right + "))";
        };
    }

    private static int intValue(String text) {
        try {
            return Integer.parseInt(text == null ? "0" : text.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String quote(String value) {
        String text = value == null ? "" : value;
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20 || c == '\u2028' || c == '\u2029') {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    private static void appendHelpers(StringBuilder out) {
        out.append("    private static double toDouble(Object value) {\n");
        out.append("        if (value instanceof Number) {\n");
        out.append("            return ((Number) value).doubleValue();\n");
        out.append("        }\n");
        out.append("        if (value == null) {\n");
        out.append("            return 0;\n");
        out.append("        }\n");
        out.append("        try {\n");
        out.append("            return Double.parseDouble(value.toString().trim());\n");
        out.append("        } catch (Exception ignored) {\n");
        out.append("            return 0;\n");
        out.append("        }\n");
        out.append("    }\n\n");
        out.append("    private static int toInt(Object value) {\n");
        out.append("        return (int) toDouble(value);\n");
        out.append("    }\n\n");
        out.append("    private static boolean toBool(Object value) {\n");
        out.append("        if (value instanceof Boolean) {\n");
        out.append("            return (Boolean) value;\n");
        out.append("        }\n");
        out.append("        if (value instanceof Number) {\n");
        out.append("            return ((Number) value).doubleValue() != 0;\n");
        out.append("        }\n");
        out.append("        if (value == null) {\n");
        out.append("            return false;\n");
        out.append("        }\n");
        out.append("        String text = value.toString().trim();\n");
        out.append("        if (text.equalsIgnoreCase(\"true\")) {\n");
        out.append("            return true;\n");
        out.append("        }\n");
        out.append("        if (text.equalsIgnoreCase(\"false\") || text.isEmpty()) {\n");
        out.append("            return false;\n");
        out.append("        }\n");
        out.append("        try {\n");
        out.append("            return Double.parseDouble(text) != 0;\n");
        out.append("        } catch (Exception ignored) {\n");
        out.append("            return true;\n");
        out.append("        }\n");
        out.append("    }\n\n");
        out.append("    private static boolean eq(Object left, Object right) {\n");
        out.append("        if (left instanceof Number || right instanceof Number) {\n");
        out.append("            return toDouble(left) == toDouble(right);\n");
        out.append("        }\n");
        out.append("        return Objects.equals(Objects.toString(left, \"\"), Objects.toString(right, \"\"));\n");
        out.append("    }\n\n");
        out.append("    private static int div(int left, int right) {\n");
        out.append("        return right == 0 ? 0 : left / right;\n");
        out.append("    }\n\n");
        out.append("    private static int mod(int left, int right) {\n");
        out.append("        return right == 0 ? 0 : left % right;\n");
        out.append("    }\n");
    }
}
