package cn.javacn.editor.core;

import cn.javacn.editor.i18n.I18n;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Java 语言支持：词法扫描、大纲提取、主类识别、代码模板与自动补全候选。
 */
public final class JavaLanguage {

    public enum TokenKind {
        KEYWORD, TYPE, METHOD, STRING, NUMBER, COMMENT, JAVADOC, ANNOTATION, CONSTANT
    }

    public record Token(int start, int end, TokenKind kind) {
    }

    public record ScanResult(List<Token> tokens, String maskedCode) {
    }

    public record CompletionItem(String label, String detail, String insertText, int caretOffset) {
    }

    /**
     * 手写 Java 源码的运行信息：应该写入的源文件名，以及 java 命令要启动的主类。
     */
    public record RunnableSource(String fileName, String mainClass) {
    }

    public static final Set<String> KEYWORDS;
    public static final Set<String> COMMON_TYPES;
    private record SnippetDef(String label, String detailKey, String insertText, int caretOffset) {
    }

    private static final List<SnippetDef> SNIPPETS;
    private static final Set<String> EXCLUDED_METHOD_TYPES = new HashSet<>(Arrays.asList(
            "new", "return", "throw", "else", "case", "do", "try", "assert", "package", "import",
            "class", "interface", "enum", "record", "if", "for", "while", "switch", "catch", "synchronized",
            "super", "this"));

    private static final String ID_START = "[\\p{L}_$]";
    private static final String ID_CHAR = "[\\p{L}\\p{N}_$]";
    private static final String ID_PART = ID_CHAR + "*";

    private static final Pattern TYPE_PATTERN = Pattern.compile(
            "(?:@\\s*)?\\b(class|interface|enum|record)\\s+(" + ID_START + ID_PART + ")");
    private static final Pattern PUBLIC_TYPE_PATTERN = Pattern.compile(
            "\\bpublic\\s+(?:(?:abstract|final|sealed|non-sealed|strictfp|static)\\s+)*"
                    + "(?:class|interface|enum|record)\\s+(" + ID_START + ID_PART + ")");
    private static final Pattern METHOD_PATTERN = Pattern.compile(
            "^\\s*(?:(?:public|protected|private|static|final|abstract|synchronized|native|default|strictfp)\\s+)*"
                    + "(?:<[^>]+>\\s+)?([\\p{L}\\p{N}_$<>\\[\\],.?\\s]*?)\\s+(" + ID_START + ID_PART + ")\\s*\\(([^)]*)\\)"
                    + "\\s*(?:throws\\s+[^{;]+)?\\s*(?:\\{)?\\s*$");
    private static final Pattern CONSTRUCTOR_PATTERN = Pattern.compile(
            "^\\s*(?:public|protected|private)\\s+(" + ID_START + ID_PART + ")\\s*\\(([^)]*)\\)"
                    + "\\s*(?:throws\\s+[^{;]+)?\\s*(?:\\{)?\\s*$");
    private static final Pattern PACKAGE_PATTERN = Pattern.compile(
            "^\\s*package\\s+(" + ID_START + ID_PART + "(?:\\s*\\.\\s*" + ID_START + ID_PART + ")*)\\s*;",
            Pattern.MULTILINE);
    private static final Pattern MAIN_PATTERN = Pattern.compile(
            "\\bstatic\\s+(?:final\\s+)?void\\s+main\\s*\\(\\s*(?:final\\s+)?String\\s*"
                    + "(?:(?:\\[\\s*\\]|\\.\\.\\.)\\s*" + ID_START + ID_PART + "|"
                    + ID_START + ID_PART + "\\s*\\[\\s*\\])\\s*\\)");
    private static final Pattern IDENTIFIER_PATTERN = Pattern.compile(ID_START + ID_PART);

    static {
        Set<String> keywords = new LinkedHashSet<>(Arrays.asList(
                "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const",
                "continue", "default", "do", "double", "else", "enum", "extends", "final", "finally", "float",
                "for", "goto", "if", "implements", "import", "instanceof", "int", "interface", "long", "native",
                "new", "package", "private", "protected", "public", "return", "short", "static", "strictfp",
                "super", "switch", "synchronized", "this", "throw", "throws", "transient", "try", "void",
                "volatile", "while", "true", "false", "null", "var", "record", "sealed", "permits", "yield", "_"));
        KEYWORDS = Collections.unmodifiableSet(keywords);

        Set<String> types = new LinkedHashSet<>(Arrays.asList(
                "String", "Object", "System", "Integer", "Long", "Short", "Byte", "Double", "Float",
                "Boolean", "Character", "Math", "Number", "StringBuilder", "StringBuffer", "CharSequence",
                "Arrays", "Collections", "List", "ArrayList", "LinkedList", "Set", "HashSet", "TreeSet",
                "LinkedHashSet", "Map", "HashMap", "TreeMap", "LinkedHashMap", "Queue", "Deque", "ArrayDeque",
                "Iterator", "Iterable", "Comparator", "Optional", "Stream", "Collectors", "Scanner", "IOException",
                "Exception", "RuntimeException", "Throwable", "Thread", "Runnable", "Files", "Path", "Paths",
                "LocalDate", "LocalTime", "LocalDateTime", "DateTimeFormatter", "BigDecimal", "BigInteger", "UUID",
                "Pattern", "Matcher", "Objects", "Random", "Timer", "TimerTask", "Vector", "Stack", "PriorityQueue",
                "StringJoiner", "Formatter", "File", "InputStream", "OutputStream", "Reader", "Writer",
                "BufferedReader", "BufferedWriter", "PrintWriter", "StandardCharsets", "Charset"));
        COMMON_TYPES = Collections.unmodifiableSet(types);

        List<SnippetDef> snippets = new ArrayList<>();
        snippets.add(snippet("main", "completion.snippet.main", "public static void main(String[] args) {\n    $0\n}"));
        snippets.add(snippet("psvm", "completion.snippet.mainShort", "public static void main(String[] args) {\n    $0\n}"));
        snippets.add(snippet("sout", "completion.snippet.println", "System.out.println($0);"));
        snippets.add(snippet("soutp", "completion.snippet.print", "System.out.print($0);"));
        snippets.add(snippet("sysout", "completion.snippet.println", "System.out.println($0);"));
        snippets.add(snippet("fori", "completion.snippet.fori", "for (int i = 0; i < 10; i++) {\n    $0\n}"));
        snippets.add(snippet("foreach", "completion.snippet.foreach", "for (String item : items) {\n    $0\n}"));
        snippets.add(snippet("tryc", "completion.snippet.tryc", "try {\n    $0\n} catch (Exception e) {\n    e.printStackTrace();\n}"));
        snippets.add(snippet("if", "completion.snippet.if", "if ($0) {\n    \n}"));
        snippets.add(snippet("ifelse", "completion.snippet.ifElse",
                "if ($0) {\n    \n} else {\n    \n}"));
        snippets.add(snippet("while", "completion.snippet.while", "while ($0) {\n    \n}"));
        snippets.add(snippet("dowhile", "completion.snippet.doWhile", "do {\n    \n} while ($0);"));
        snippets.add(snippet("switch", "completion.snippet.switch",
                "switch ($0) {\n    case 1:\n        break;\n    default:\n        break;\n}"));
        snippets.add(snippet("tryf", "completion.snippet.tryFinally", "try {\n    $0\n} finally {\n    \n}"));
        snippets.add(snippet("class", "completion.snippet.class", "public class $0 {\n    \n}"));
        snippets.add(snippet("method", "completion.snippet.method", "public void $0() {\n    \n}"));
        snippets.add(snippet("newarr", "completion.snippet.array", "new int[$0]"));
        snippets.add(snippet("scanner", "completion.snippet.scanner",
                "java.util.Scanner scanner = new java.util.Scanner(System.in);$0"));
        SNIPPETS = Collections.unmodifiableList(snippets);
    }

    private JavaLanguage() {
    }

    private static SnippetDef snippet(String label, String detailKey, String marked) {
        int caret = marked.indexOf("$0");
        String insert = marked.replace("$0", "");
        return new SnippetDef(label, detailKey, insert, caret < 0 ? insert.length() : caret);
    }

    /**
     * 扫描源码。注释、字符串、字符和注解会从 maskedCode 中抹成空格（保留换行），
     * 便于大纲和主类识别时不被其中的括号或关键字干扰。
     */
    public static ScanResult scan(String text) {
        int n = text.length();
        char[] masked = text.toCharArray();
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        while (i < n) {
            char c = text.charAt(i);
            char next = i + 1 < n ? text.charAt(i + 1) : '\0';

            if (c == '/' && next == '/') {
                int start = i;
                i += 2;
                while (i < n && text.charAt(i) != '\n' && text.charAt(i) != '\r') {
                    i++;
                }
                tokens.add(new Token(start, i, TokenKind.COMMENT));
                mask(masked, start, i);
            } else if (c == '/' && next == '*') {
                int start = i;
                i += 2;
                boolean javadoc = i + 1 < n && text.charAt(i) == '*' && text.charAt(i + 1) != '/';
                while (i + 1 < n && !(text.charAt(i) == '*' && text.charAt(i + 1) == '/')) {
                    i++;
                }
                if (i + 1 < n) {
                    i += 2;
                } else {
                    i = n;
                }
                tokens.add(new Token(start, i, javadoc ? TokenKind.JAVADOC : TokenKind.COMMENT));
                mask(masked, start, i);
            } else if (c == '"') {
                int start = i;
                if (i + 2 < n && text.charAt(i + 1) == '"' && text.charAt(i + 2) == '"') {
                    i += 3;
                    while (i + 2 < n) {
                        if (text.charAt(i) == '\\') {
                            i += 2;
                            continue;
                        }
                        if (text.charAt(i) == '"' && text.charAt(i + 1) == '"' && text.charAt(i + 2) == '"') {
                            i += 3;
                            break;
                        }
                        i++;
                    }
                    if (i > n) {
                        i = n;
                    }
                } else {
                    i++;
                    while (i < n && text.charAt(i) != '"' && text.charAt(i) != '\n' && text.charAt(i) != '\r') {
                        if (text.charAt(i) == '\\' && i + 1 < n) {
                            i++;
                        }
                        i++;
                    }
                    if (i < n && text.charAt(i) == '"') {
                        i++;
                    }
                }
                tokens.add(new Token(start, i, TokenKind.STRING));
                mask(masked, start, i);
            } else if (c == '\'') {
                int start = i;
                i++;
                while (i < n && text.charAt(i) != '\'' && text.charAt(i) != '\n' && text.charAt(i) != '\r') {
                    if (text.charAt(i) == '\\' && i + 1 < n) {
                        i++;
                    }
                    i++;
                }
                if (i < n && text.charAt(i) == '\'') {
                    i++;
                }
                tokens.add(new Token(start, i, TokenKind.STRING));
                mask(masked, start, i);
            } else if (Character.isDigit(c) || (c == '.' && Character.isDigit(next))) {
                int start = i;
                if (c == '0' && (next == 'x' || next == 'X')) {
                    i += 2;
                    while (i < n && (isHex(text.charAt(i)) || text.charAt(i) == '_')) {
                        i++;
                    }
                    if (i < n && isIntegerSuffix(text.charAt(i))) {
                        i++;
                    }
                } else if (c == '0' && (next == 'b' || next == 'B')) {
                    i += 2;
                    while (i < n && (text.charAt(i) == '0' || text.charAt(i) == '1' || text.charAt(i) == '_')) {
                        i++;
                    }
                    if (i < n && isIntegerSuffix(text.charAt(i))) {
                        i++;
                    }
                } else {
                    while (i < n && (Character.isDigit(text.charAt(i)) || text.charAt(i) == '_')) {
                        i++;
                    }
                    if (i + 1 < n && text.charAt(i) == '.' && Character.isDigit(text.charAt(i + 1))) {
                        i++;
                        while (i < n && (Character.isDigit(text.charAt(i)) || text.charAt(i) == '_')) {
                            i++;
                        }
                    }
                    if (i < n && (text.charAt(i) == 'e' || text.charAt(i) == 'E')) {
                        int save = i;
                        i++;
                        if (i < n && (text.charAt(i) == '+' || text.charAt(i) == '-')) {
                            i++;
                        }
                        if (i < n && Character.isDigit(text.charAt(i))) {
                            while (i < n && (Character.isDigit(text.charAt(i)) || text.charAt(i) == '_')) {
                                i++;
                            }
                        } else {
                            i = save;
                        }
                    }
                    if (i < n && "fFdDlL".indexOf(text.charAt(i)) >= 0) {
                        i++;
                    }
                }
                tokens.add(new Token(start, i, TokenKind.NUMBER));
            } else if (c == '@') {
                // @interface 是注解类型声明，不按注解使用点处理
                if (text.startsWith("@interface", i)
                        && (i + 10 >= n || !Character.isJavaIdentifierPart(text.charAt(i + 10)))) {
                    i++;
                    continue;
                }
                if (i + 1 < n && Character.isJavaIdentifierStart(text.charAt(i + 1))) {
                    int start = i;
                    i++;
                    while (i < n && Character.isJavaIdentifierPart(text.charAt(i))) {
                        i++;
                    }
                    tokens.add(new Token(start, i, TokenKind.ANNOTATION));
                    mask(masked, start, i);
                } else {
                    i++;
                }
            } else if (Character.isJavaIdentifierStart(c)) {
                int start = i;
                i++;
                while (i < n && Character.isJavaIdentifierPart(text.charAt(i))) {
                    i++;
                }
                String word = text.substring(start, i);
                TokenKind kind = null;
                if (KEYWORDS.contains(word)) {
                    kind = TokenKind.KEYWORD;
                } else {
                    int look = i;
                    while (look < n && Character.isWhitespace(text.charAt(look))) {
                        look++;
                    }
                    if (look < n && text.charAt(look) == '(') {
                        kind = TokenKind.METHOD;
                    } else if (COMMON_TYPES.contains(word)) {
                        kind = TokenKind.TYPE;
                    } else if (isConstantName(word)) {
                        kind = TokenKind.CONSTANT;
                    } else if (Character.isUpperCase(word.codePointAt(0))) {
                        kind = TokenKind.TYPE;
                    }
                }
                if (kind != null) {
                    tokens.add(new Token(start, i, kind));
                }
            } else {
                i++;
            }
        }
        return new ScanResult(tokens, new String(masked));
    }

    private static void mask(char[] chars, int start, int end) {
        int safeEnd = Math.min(end, chars.length);
        for (int k = Math.max(0, start); k < safeEnd; k++) {
            char c = chars[k];
            if (c != '\n' && c != '\r') {
                chars[k] = ' ';
            }
        }
    }

    private static boolean isHex(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    private static boolean isIntegerSuffix(char c) {
        return c == 'l' || c == 'L';
    }

    private static boolean isConstantName(String word) {
        if (word.length() < 2 || !Character.isLetter(word.charAt(0))) {
            return false;
        }
        boolean hasLetter = false;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (Character.isLetter(c)) {
                hasLetter = true;
                if (Character.isLowerCase(c)) {
                    return false;
                }
            } else if (!Character.isDigit(c) && c != '_' && c != '$') {
                return false;
            }
        }
        return hasLetter;
    }

    public static List<OutlineItem> outline(String text) {
        if (text == null || text.isEmpty()) {
            return Collections.emptyList();
        }
        ScanResult scan = scan(text);
        String[] lines = scan.maskedCode().split("\n", -1);
        List<OutlineItem> items = new ArrayList<>();
        int depth = 0;
        for (int lineIndex = 0; lineIndex < lines.length; lineIndex++) {
            String line = lines[lineIndex];
            int depthBefore = depth;
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                Matcher typeMatcher = TYPE_PATTERN.matcher(line);
                if (typeMatcher.find()) {
                    String keyword = typeMatcher.group(1);
                    String name = typeMatcher.group(2);
                    OutlineItem.Kind kind = switch (keyword) {
                        case "interface" -> OutlineItem.Kind.INTERFACE;
                        case "enum" -> OutlineItem.Kind.ENUM;
                        case "record" -> OutlineItem.Kind.RECORD;
                        default -> OutlineItem.Kind.CLASS;
                    };
                    items.add(new OutlineItem(kind, name, "", lineIndex + 1, depthBefore));
                } else if (depthBefore > 0) {
                    Matcher constructorMatcher = CONSTRUCTOR_PATTERN.matcher(line);
                    Matcher methodMatcher = METHOD_PATTERN.matcher(line);
                    if (constructorMatcher.matches()) {
                        items.add(new OutlineItem(OutlineItem.Kind.CONSTRUCTOR, constructorMatcher.group(1),
                                compact(constructorMatcher.group(2)), lineIndex + 1, depthBefore));
                    } else if (methodMatcher.matches()) {
                        String returnType = methodMatcher.group(1).trim();
                        String name = methodMatcher.group(2);
                        if (!returnType.isEmpty() && !EXCLUDED_METHOD_TYPES.contains(returnType.split("\\s+")[0])) {
                            items.add(new OutlineItem(OutlineItem.Kind.METHOD, name,
                                    compact(methodMatcher.group(3)), lineIndex + 1, depthBefore));
                        }
                    }
                }
            }
            for (int i = 0; i < line.length(); i++) {
                char ch = line.charAt(i);
                if (ch == '{') {
                    depth++;
                } else if (ch == '}') {
                    depth = Math.max(0, depth - 1);
                }
            }
            if (items.size() >= 500) {
                break;
            }
        }
        return items;
    }

    private static String compact(String parameters) {
        if (parameters == null) {
            return "";
        }
        String value = parameters.replaceAll("\\s+", " ").trim();
        return value.length() > 48 ? value.substring(0, 45) + "…" : value;
    }

    public static boolean hasMainMethod(String text) {
        if (text == null) {
            return false;
        }
        return MAIN_PATTERN.matcher(scan(text).maskedCode()).find();
    }

    public static String packageOf(String text) {
        if (text == null) {
            return "";
        }
        Matcher matcher = PACKAGE_PATTERN.matcher(scan(text).maskedCode());
        if (matcher.find()) {
            return matcher.group(1).replaceAll("\\s+", "");
        }
        return "";
    }

    /**
     * 返回可运行的完整类名（含包名）；当前文件没有 main 方法时返回 null。
     */
    public static String detectMainClass(Path file, String text) {
        if (text == null || !hasMainMethod(text)) {
            return null;
        }
        String className = file == null ? "" : FileSupport.baseName(file);
        if (className.isEmpty() || !FileSupport.isValidJavaIdentifier(className)) {
            ScanResult scan = scan(text);
            Matcher matcher = TYPE_PATTERN.matcher(scan.maskedCode());
            className = matcher.find() ? matcher.group(2) : "";
        }
        if (className.isEmpty()) {
            return null;
        }
        String packageName = packageOf(text);
        return packageName.isEmpty() ? className : packageName + "." + className;
    }

    /**
     * 为手写的 Java 源码计算源文件名和带包名的主类名，支持多顶层类、包声明和嵌套类。
     * 找不到包含 main 的类型时返回 null。
     */
    public static RunnableSource runnableSource(String text) {
        if (text == null || !hasMainMethod(text)) {
            return null;
        }
        String masked = scan(text).maskedCode();
        int[] depth = braceDepths(masked);
        List<TypeSpan> types = new ArrayList<>();
        Matcher typeMatcher = TYPE_PATTERN.matcher(masked);
        while (typeMatcher.find()) {
            int open = masked.indexOf('{', typeMatcher.end());
            if (open < 0) {
                continue;
            }
            int close = matchingBrace(masked, open);
            if (close < 0) {
                continue;
            }
            types.add(new TypeSpan(typeMatcher.group(2), typeMatcher.start(), open, close));
        }
        if (types.isEmpty()) {
            return null;
        }
        for (TypeSpan type : types) {
            TypeSpan parent = null;
            for (TypeSpan candidate : types) {
                if (candidate == type) {
                    continue;
                }
                if (candidate.bodyStart < type.start && type.start < candidate.bodyEnd
                        && (parent == null
                        || candidate.bodyEnd - candidate.bodyStart < parent.bodyEnd - parent.bodyStart)) {
                    parent = candidate;
                }
            }
            type.parent = parent;
        }

        List<Integer> mainStarts = new ArrayList<>();
        Matcher mainMatcher = MAIN_PATTERN.matcher(masked);
        while (mainMatcher.find()) {
            mainStarts.add(mainMatcher.start());
        }
        TypeSpan mainType = null;
        for (TypeSpan type : types) {
            boolean containsMain = false;
            for (int mainStart : mainStarts) {
                if (type.bodyStart < mainStart && mainStart < type.bodyEnd) {
                    containsMain = true;
                    break;
                }
            }
            if (containsMain && (mainType == null
                    || type.bodyEnd - type.bodyStart < mainType.bodyEnd - mainType.bodyStart)) {
                mainType = type;
            }
        }
        if (mainType == null) {
            return null;
        }
        String fileName = null;
        Matcher publicMatcher = PUBLIC_TYPE_PATTERN.matcher(masked);
        while (publicMatcher.find()) {
            if (depth[publicMatcher.start()] == 0) {
                fileName = publicMatcher.group(1) + ".java";
                break;
            }
        }
        if (fileName == null) {
            TypeSpan top = mainType;
            while (top.parent != null) {
                top = top.parent;
            }
            fileName = top.name + ".java";
        }
        String packageName = packageOf(text);
        String binaryName = binaryName(mainType);
        String mainClass = packageName.isEmpty() ? binaryName : packageName + "." + binaryName;
        return new RunnableSource(fileName, mainClass);
    }

    private static int[] braceDepths(String masked) {
        int[] depths = new int[masked.length() + 1];
        int depth = 0;
        for (int i = 0; i < masked.length(); i++) {
            depths[i] = depth;
            char c = masked.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
            }
        }
        depths[masked.length()] = depth;
        return depths;
    }

    private static int matchingBrace(String masked, int open) {
        int depth = 0;
        for (int i = open; i < masked.length(); i++) {
            char c = masked.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static String binaryName(TypeSpan type) {
        return type.parent == null ? type.name : binaryName(type.parent) + "$" + type.name;
    }

    private static final class TypeSpan {
        private final String name;
        private final int start;
        private final int bodyStart;
        private final int bodyEnd;
        private TypeSpan parent;

        private TypeSpan(String name, int start, int bodyStart, int bodyEnd) {
            this.name = name;
            this.start = start;
            this.bodyStart = bodyStart;
            this.bodyEnd = bodyEnd;
        }
    }

    public static String wordBeforeCaret(String text, int caret) {
        int start = caret;
        while (start > 0) {
            char c = text.charAt(start - 1);
            if (Character.isJavaIdentifierPart(c)) {
                start--;
            } else {
                break;
            }
        }
        return text.substring(start, caret);
    }

    public static List<CompletionItem> suggestions(String prefix, String source) {
        String safePrefix = prefix == null ? "" : prefix;
        String lowerPrefix = safePrefix.toLowerCase(Locale.ROOT);
        Map<String, CompletionItem> items = new LinkedHashMap<>();

        for (SnippetDef snippet : SNIPPETS) {
            if (matches(snippet.label(), lowerPrefix)) {
                items.putIfAbsent(snippet.label(), new CompletionItem(snippet.label(),
                        I18n.t(snippet.detailKey()), snippet.insertText(), snippet.caretOffset()));
            }
        }
        for (String type : COMMON_TYPES) {
            if (matches(type, lowerPrefix)) {
                items.putIfAbsent(type, new CompletionItem(type, I18n.t("completion.detail.type"), type, type.length()));
            }
        }
        for (String keyword : KEYWORDS) {
            if (matches(keyword, lowerPrefix)) {
                items.putIfAbsent(keyword, new CompletionItem(keyword, I18n.t("completion.detail.keyword"),
                        keyword, keyword.length()));
            }
        }
        if (!safePrefix.isEmpty() && source != null) {
            Matcher matcher = IDENTIFIER_PATTERN.matcher(source);
            int count = 0;
            Set<String> seen = new HashSet<>();
            while (matcher.find() && count < 24) {
                String word = matcher.group();
                if (word.length() <= safePrefix.length() || !matches(word, lowerPrefix)) {
                    continue;
                }
                if (items.containsKey(word) || !seen.add(word)) {
                    continue;
                }
                items.put(word, new CompletionItem(word, I18n.t("completion.detail.identifier"), word, word.length()));
                count++;
            }
        }
        List<CompletionItem> result = new ArrayList<>(items.values());
        if (result.size() > 90) {
            return new ArrayList<>(result.subList(0, 90));
        }
        return result;
    }

    private static boolean matches(String label, String lowerPrefix) {
        return label.toLowerCase(Locale.ROOT).startsWith(lowerPrefix);
    }

    public static String untitledJavaSource(String className) {
        String safeName = FileSupport.isValidJavaIdentifier(className) ? className : I18n.t("editor.tab.untitledBase");
        return "public class " + safeName + " {\n"
                + "\n"
                + "    public static void main(String[] args) {\n"
                + "        System.out.println(\"" + I18n.t("template.greeting") + "\");\n"
                + "    }\n"
                + "}\n";
    }

    public static String classSource(String packageName, String className) {
        String safeName = FileSupport.isValidJavaIdentifier(className) ? className : I18n.t("template.newClass");
        StringBuilder sb = new StringBuilder();
        if (packageName != null && !packageName.isBlank()) {
            sb.append("package ").append(packageName.trim()).append(";\n\n");
        }
        sb.append("/**\n");
        sb.append(" * ").append(safeName).append("\n");
        sb.append(" */\n");
        sb.append("public class ").append(safeName).append(" {\n\n");
        sb.append("    public static void main(String[] args) {\n");
        sb.append("        System.out.println(\"").append(I18n.t("template.greeting")).append("\");\n");
        sb.append("    }\n");
        sb.append("}\n");
        return sb.toString();
    }

    public static boolean isValidPackageName(String packageName) {
        if (packageName == null || packageName.isBlank()) {
            return true;
        }
        String[] parts = packageName.trim().split("\\.", -1);
        for (String part : parts) {
            if (!FileSupport.isValidJavaIdentifier(part)) {
                return false;
            }
        }
        return true;
    }
}
