package cn.javacn.editor.blocks;

import cn.javacn.editor.i18n.I18n;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.BreakTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ContinueTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.ForLoopTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.IfTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.tree.WhileLoopTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.Trees;
import javax.lang.model.element.Modifier;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 把已经写好的 Java 源码转换成积木程序。
 *
 * <p>转换基于 JDK 自带的 Java 语法解析器，只转换 {@code main} 方法内部的代码。
 * 能被积木表达的语句与表达式会还原为对应积木；暂时没有专用积木的合法语句/表达式
 * 会保留为“Java 语句/表达式”积木，保证转换后仍能编译运行。</p>
 */
public final class JavaToBlocks {

    private static final Set<String> ALLOWED_IMPORTS = Set.of(
            "java.util.HashMap", "java.util.Map", "java.util.Objects", "java.util.Scanner",
            "javax.swing.JOptionPane", "java.util.*", "javax.swing.*");

    private static final Set<String> HELPER_METHODS = Set.of(
            "toDouble", "toInt", "toBool", "eq", "div", "mod");

    private static final Pattern STRING_ARRAY_PARAMETER = Pattern.compile(
            "^(?:final\\s+)?(?:(?:java\\.lang\\.)?String)\\s*(?:\\[\\s*\\]|\\.\\.\\.)"
                    + "\\s+[\\p{L}_$][\\p{L}\\p{N}_$]*$"
                    + "|^(?:final\\s+)?(?:(?:java\\.lang\\.)?String)\\s+"
                    + "[\\p{L}_$][\\p{L}\\p{N}_$]*\\s*\\[\\s*\\]$");

    private final String source;
    private final CompilationUnitTree unit;
    private final SourcePositions positions;
    private final ClassTree mainClass;
    private final MethodTree mainMethod;

    private JavaToBlocks(String source, CompilationUnitTree unit, SourcePositions positions,
                         ClassTree mainClass, MethodTree mainMethod) {
        this.source = source;
        this.unit = unit;
        this.positions = positions;
        this.mainClass = mainClass;
        this.mainMethod = mainMethod;
    }

    public static final class ConversionException extends Exception {
        public ConversionException(String message) {
            super(message);
        }
    }

    /**
     * 转换 Java 源码。转换失败时抛出带本地化说明的 ConversionException。
     */
    public static Block convert(String javaSource) throws ConversionException {
        String text = javaSource == null ? "" : javaSource;
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new ConversionException(I18n.t("blocks.convert.error.compiler"));
        }
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(
                diagnostics, I18n.locale(), StandardCharsets.UTF_8)) {
            JavaFileObject file = new SimpleJavaFileObject(
                    URI.create("string:///ConvertSource.java"), JavaFileObject.Kind.SOURCE) {
                @Override
                public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                    return text;
                }
            };
            JavacTask task = (JavacTask) compiler.getTask(null, fileManager, diagnostics,
                    List.of(), null, List.of(file));
            Iterable<? extends CompilationUnitTree> parsed = task.parse();
            List<String> errors = new ArrayList<>();
            for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
                if (diagnostic.getKind() == Diagnostic.Kind.ERROR) {
                    errors.add(I18n.f("blocks.convert.error.position",
                            diagnostic.getLineNumber(), diagnostic.getColumnNumber(),
                            Objects.toString(diagnostic.getMessage(I18n.locale()), "")));
                    if (errors.size() >= 3) {
                        break;
                    }
                }
            }
            if (!errors.isEmpty()) {
                throw new ConversionException(I18n.f("blocks.convert.error.syntax",
                        String.join("\n", errors)));
            }
            CompilationUnitTree unit = null;
            for (CompilationUnitTree candidate : parsed) {
                unit = candidate;
                break;
            }
            if (unit == null) {
                throw new ConversionException(I18n.t("blocks.convert.error.empty"));
            }
            SourcePositions positions = Trees.instance(task).getSourcePositions();
            return validate(text, unit, positions).build();
        } catch (IOException exception) {
            throw new ConversionException(I18n.f("blocks.convert.error.read",
                    Objects.toString(exception.getMessage(), exception.getClass().getSimpleName())));
        }
    }

    private static JavaToBlocks validate(String source, CompilationUnitTree unit, SourcePositions positions)
            throws ConversionException {
        if (unit.getPackageName() != null && !unit.getPackageName().toString().isBlank()) {
            throw new ConversionException(I18n.t("blocks.convert.error.package"));
        }
        for (ImportTree importTree : unit.getImports()) {
            if (importTree.isStatic()) {
                throw new ConversionException(I18n.f("blocks.convert.error.import",
                        importTree.toString().trim()));
            }
            String importName = importTree.getQualifiedIdentifier().toString();
            if (!ALLOWED_IMPORTS.contains(importName)) {
                throw new ConversionException(I18n.f("blocks.convert.error.import", importName));
            }
        }

        ClassTree mainClass = null;
        int typeCount = 0;
        for (Tree declaration : unit.getTypeDecls()) {
            if (declaration == null || declaration.getKind() == Tree.Kind.EMPTY_STATEMENT) {
                continue;
            }
            if (!(declaration instanceof ClassTree classTree)
                    || classTree.getKind() != Tree.Kind.CLASS) {
                throw new ConversionException(I18n.t("blocks.convert.error.notClass"));
            }
            typeCount++;
            if (mainClass == null) {
                mainClass = classTree;
            }
        }
        if (typeCount == 0) {
            throw new ConversionException(I18n.t("blocks.convert.error.mainMissing"));
        }
        if (typeCount > 1) {
            throw new ConversionException(I18n.f("blocks.convert.error.types", typeCount));
        }
        if (!mainClass.getTypeParameters().isEmpty()
                || mainClass.getExtendsClause() != null
                || !mainClass.getImplementsClause().isEmpty()
                || !mainClass.getModifiers().getAnnotations().isEmpty()) {
            throw new ConversionException(I18n.t("blocks.convert.error.classHeader"));
        }

        MethodTree mainMethod = null;
        for (Tree member : mainClass.getMembers()) {
            if (member == null || member.getKind() == Tree.Kind.EMPTY_STATEMENT) {
                continue;
            }
            if (member instanceof VariableTree field) {
                if (!"vars".equals(field.getName().toString())) {
                    throw unsupportedMember(I18n.f("blocks.convert.member.field",
                            field.getName().toString()));
                }
                continue;
            }
            if (member instanceof MethodTree method) {
                String name = method.getName().toString();
                if ("<init>".equals(name)) {
                    throw unsupportedMember(I18n.t("blocks.convert.member.constructor"));
                }
                if ("main".equals(name)) {
                    if (mainMethod != null) {
                        throw new ConversionException(I18n.t("blocks.convert.error.mainSignature"));
                    }
                    mainMethod = method;
                    continue;
                }
                if (!HELPER_METHODS.contains(name)) {
                    throw unsupportedMember(I18n.f("blocks.convert.member.method", name));
                }
                continue;
            }
            if (member instanceof BlockTree) {
                throw unsupportedMember(I18n.t("blocks.convert.member.initializer"));
            }
            if (member instanceof ClassTree nested) {
                throw unsupportedMember(I18n.f("blocks.convert.member.nested",
                        nested.getSimpleName().toString()));
            }
            throw unsupportedMember(I18n.f("blocks.convert.member.other",
                    shortText(member.toString(), 40)));
        }
        if (mainMethod == null) {
            throw new ConversionException(I18n.t("blocks.convert.error.mainMissing"));
        }
        validateMain(mainMethod);
        return new JavaToBlocks(source, unit, positions, mainClass, mainMethod);
    }

    private static ConversionException unsupportedMember(String detail) {
        return new ConversionException(I18n.f("blocks.convert.error.member", detail));
    }

    private static void validateMain(MethodTree main) throws ConversionException {
        Set<Modifier> flags = main.getModifiers().getFlags();
        if (flags.size() != 2 || !flags.contains(Modifier.PUBLIC) || !flags.contains(Modifier.STATIC)
                || !main.getModifiers().getAnnotations().isEmpty()
                || !main.getTypeParameters().isEmpty()
                || !main.getThrows().isEmpty()
                || main.getReturnType() == null
                || !"void".equals(main.getReturnType().toString())
                || main.getBody() == null
                || main.getParameters().size() != 1) {
            throw new ConversionException(I18n.t("blocks.convert.error.mainSignature"));
        }
        VariableTree parameter = main.getParameters().get(0);
        if (!parameter.getModifiers().getAnnotations().isEmpty()) {
            throw new ConversionException(I18n.t("blocks.convert.error.mainSignature"));
        }
        String parameterText = parameter.toString().replaceAll("\\s+", " ").trim();
        if (!STRING_ARRAY_PARAMETER.matcher(parameterText).matches()) {
            throw new ConversionException(I18n.t("blocks.convert.error.mainSignature"));
        }
    }

    private Block build() {
        Block root = BlockFactory.newRoot();
        if (mainMethod.getBody() == null) {
            return root;
        }
        List<? extends StatementTree> statements = mainMethod.getBody().getStatements();
        boolean leading = true;
        for (StatementTree statement : statements) {
            if (leading) {
                if (statement.getKind() == Tree.Kind.EMPTY_STATEMENT) {
                    continue;
                }
                if (isGeneratedVarsClear(statement) || isGeneratedScannerDeclaration(statement)) {
                    continue;
                }
                leading = false;
            }
            convertStatement(statement, root.body);
        }
        return root;
    }

    private void convertStatement(StatementTree statement, List<Block> target) {
        if (statement == null) {
            return;
        }
        if (statement.getKind() == Tree.Kind.IF) {
            convertIf((IfTree) statement, target);
        } else if (statement.getKind() == Tree.Kind.WHILE_LOOP) {
            convertWhile((WhileLoopTree) statement, target);
        } else if (statement.getKind() == Tree.Kind.FOR_LOOP) {
            convertFor((ForLoopTree) statement, target);
        } else if (statement.getKind() == Tree.Kind.BREAK) {
            BreakTree breakTree = (BreakTree) statement;
            if (breakTree.getLabel() == null) {
                target.add(BlockFactory.newBlock(BlockType.BREAK));
            } else {
                addRawStatement(statement, target);
            }
        } else if (statement.getKind() == Tree.Kind.CONTINUE) {
            ContinueTree continueTree = (ContinueTree) statement;
            if (continueTree.getLabel() == null) {
                target.add(BlockFactory.newBlock(BlockType.CONTINUE));
            } else {
                addRawStatement(statement, target);
            }
        } else if (statement.getKind() == Tree.Kind.EMPTY_STATEMENT) {
            // 空语句没有任何效果
        } else if (statement instanceof ExpressionStatementTree expressionStatement) {
            if (!convertExpressionStatement(expressionStatement, target)) {
                addRawStatement(statement, target);
            }
        } else {
            addRawStatement(statement, target);
        }
    }

    private void convertIf(IfTree ifTree, List<Block> target) {
        Block block = BlockFactory.newBlock(BlockType.IF_ELSE);
        block.inputs.put("condition", convertCondition(ifTree.getCondition()));
        block.body.addAll(convertBody(ifTree.getThenStatement()));
        if (ifTree.getElseStatement() != null) {
            block.elseBody.addAll(convertBody(ifTree.getElseStatement()));
        }
        target.add(block);
    }

    private void convertWhile(WhileLoopTree whileTree, List<Block> target) {
        Block block = BlockFactory.newBlock(BlockType.WHILE);
        block.inputs.put("condition", convertCondition(whileTree.getCondition()));
        block.body.addAll(convertBody(whileTree.getStatement()));
        target.add(block);
    }

    private void convertFor(ForLoopTree loop, List<Block> target) {
        List<Block> body = convertBody(loop.getStatement());
        RepeatMatch repeat = matchRepeat(loop);
        if (repeat != null && !blockBodyReferencesVariables(body, repeat.variableNames())) {
            Block block = BlockFactory.newBlock(BlockType.REPEAT);
            block.inputs.put("count", convertExpression(repeat.countExpression()));
            block.body.addAll(body);
            target.add(block);
            return;
        }
        Block block = BlockFactory.newBlock(BlockType.FOR_LOOP);
        block.fields.put("init", normalizeCode(span(loop.getInitializer())));
        block.fields.put("condition", loop.getCondition() == null
                ? "" : normalizeCode(text(loop.getCondition())));
        block.fields.put("update", normalizeCode(span(loop.getUpdate())));
        block.body.addAll(body);
        target.add(block);
    }

    private List<Block> convertBody(StatementTree body) {
        List<Block> result = new ArrayList<>();
        if (body == null) {
            return result;
        }
        if (body instanceof BlockTree block) {
            for (StatementTree statement : block.getStatements()) {
                convertStatement(statement, result);
            }
        } else {
            convertStatement(body, result);
        }
        return result;
    }

    private void addRawStatement(StatementTree statement, List<Block> target) {
        String raw = text(statement);
        if (raw.isEmpty()) {
            return;
        }
        Block custom = BlockFactory.newBlock(BlockType.CUSTOM_STATEMENT);
        custom.fields.put("code", normalizeCode(raw));
        target.add(custom);
    }

    private boolean convertExpressionStatement(ExpressionStatementTree statement, List<Block> target) {
        ExpressionTree expression = unwrap(statement.getExpression());
        if (!(expression instanceof MethodInvocationTree invocation)) {
            return false;
        }
        if (invocation.getMethodSelect() instanceof MemberSelectTree select) {
            String owner = qualifiedName(select.getExpression());
            String method = select.getIdentifier().toString();
            if (("System.out".equals(owner) || "java.lang.System.out".equals(owner))
                    && "println".equals(method) && invocation.getArguments().size() == 1) {
                Block print = BlockFactory.newBlock(BlockType.PRINT);
                print.inputs.put("value", convertExpression(invocation.getArguments().get(0)));
                target.add(print);
                return true;
            }
        }
        if (isClassCall(invocation, "JOptionPane", "javax.swing.JOptionPane",
                "showMessageDialog") && invocation.getArguments().size() == 2
                && isNullLiteral(invocation.getArguments().get(0))) {
            Block dialog = BlockFactory.newBlock(BlockType.SHOW_DIALOG);
            dialog.inputs.put("value", convertExpression(invocation.getArguments().get(1)));
            target.add(dialog);
            return true;
        }
        if (!isInstanceCall(invocation, "vars", null, "put")
                || invocation.getArguments().size() != 2) {
            return false;
        }
        String name = stringLiteralValue(invocation.getArguments().get(0));
        if (name == null) {
            return false;
        }
        ExpressionTree value = unwrap(invocation.getArguments().get(1));
        if (isScannerNextLine(value)) {
            Block input = BlockFactory.newBlock(BlockType.INPUT_CONSOLE);
            input.fields.put("var", name);
            target.add(input);
            return true;
        }
        AskDialogValue ask = extractAskDialog(value);
        if (ask != null) {
            Block askBlock = BlockFactory.newBlock(BlockType.ASK_DIALOG);
            askBlock.fields.put("var", name);
            askBlock.fields.put("prompt", ask.prompt());
            target.add(askBlock);
            return true;
        }
        Block set = BlockFactory.newBlock(BlockType.VAR_SET);
        set.fields.put("var", name);
        set.inputs.put("value", convertExpression(value));
        target.add(set);
        return true;
    }

    private boolean isGeneratedVarsClear(StatementTree statement) {
        if (!(statement instanceof ExpressionStatementTree expressionStatement)) {
            return false;
        }
        return isInstanceCall(unwrap(expressionStatement.getExpression()), "vars", null, "clear")
                && invocationArgumentCount(unwrap(expressionStatement.getExpression())) == 0;
    }

    private boolean isGeneratedScannerDeclaration(StatementTree statement) {
        if (!(statement instanceof VariableTree variable)) {
            return false;
        }
        if (!"scanner".equals(variable.getName().toString())) {
            return false;
        }
        ExpressionTree initializer = unwrap(variable.getInitializer());
        if (!(initializer instanceof NewClassTree creation)) {
            return false;
        }
        String typeName = creation.getIdentifier().toString();
        if (!"Scanner".equals(typeName) && !"java.util.Scanner".equals(typeName)) {
            return false;
        }
        if (creation.getArguments().size() != 1) {
            return false;
        }
        String argument = qualifiedName(creation.getArguments().get(0));
        return "System.in".equals(argument) || "java.lang.System.in".equals(argument);
    }

    private Block convertCondition(ExpressionTree condition) {
        ExpressionTree expression = unwrap(condition);
        MethodInvocationTree toBool = unqualifiedCall(expression, "toBool");
        if (toBool != null && toBool.getArguments().size() == 1) {
            expression = unwrap(toBool.getArguments().get(0));
        }
        return convertExpression(expression);
    }

    private Block convertExpression(ExpressionTree expression) {
        ExpressionTree expr = unwrap(expression);
        if (expr == null) {
            return customExpression("0");
        }
        if (expr instanceof LiteralTree literal) {
            Block literalBlock = convertLiteral(literal);
            if (literalBlock != null) {
                return literalBlock;
            }
        }
        if (expr instanceof MethodInvocationTree invocation) {
            Block methodBlock = convertMethodInvocation(invocation);
            if (methodBlock != null) {
                return methodBlock;
            }
        }
        if (expr instanceof BinaryTree binary) {
            if (binary.getKind() == Tree.Kind.PLUS) {
                Block join = convertTextJoin(binary);
                if (join != null) {
                    return join;
                }
            }
        }
        if (expr instanceof MemberSelectTree) {
            String name = qualifiedName(expr);
            if ("Boolean.TRUE".equals(name) || "java.lang.Boolean.TRUE".equals(name)) {
                return booleanLiteral(true);
            }
            if ("Boolean.FALSE".equals(name) || "java.lang.Boolean.FALSE".equals(name)) {
                return booleanLiteral(false);
            }
        }
        return customExpression(text(expr));
    }

    private Block convertLiteral(LiteralTree literal) {
        if (literal.getKind() == Tree.Kind.STRING_LITERAL) {
            Object value = literal.getValue();
            return textLiteral(value == null ? "" : value.toString());
        }
        if (literal.getKind() == Tree.Kind.INT_LITERAL && literal.getValue() instanceof Integer value) {
            return numberLiteral(Integer.toString(value));
        }
        if (literal.getKind() == Tree.Kind.BOOLEAN_LITERAL && literal.getValue() instanceof Boolean value) {
            return booleanLiteral(value);
        }
        return null;
    }

    private Block convertMethodInvocation(MethodInvocationTree invocation) {
        String name = methodName(invocation);
        String receiver = invocation.getMethodSelect() instanceof MemberSelectTree member
                ? qualifiedName(member.getExpression()) : "";
        if ("vars".equals(receiver) && "get".equals(name) && invocation.getArguments().size() == 1) {
            String variable = stringLiteralValue(invocation.getArguments().get(0));
            if (variable != null) {
                Block get = BlockFactory.newBlock(BlockType.VAR_GET);
                get.fields.put("var", variable);
                return get;
            }
        }
        if (isClassCall(invocation, "Boolean", "java.lang.Boolean", "valueOf")
                && invocation.getArguments().size() == 1) {
            Block result = convertBooleanValueOf(invocation);
            if (result != null) {
                return result;
            }
        }
        if (isClassCall(invocation, "Integer", "java.lang.Integer", "valueOf")
                && invocation.getArguments().size() == 1) {
            Block result = convertIntegerValueOf(invocation);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    private Block convertBooleanValueOf(MethodInvocationTree invocation) {
        ExpressionTree arg = unwrap(invocation.getArguments().get(0));
        if (arg instanceof UnaryTree unary && unary.getKind() == Tree.Kind.LOGICAL_COMPLEMENT) {
            ExpressionTree inner = unwrap(unary.getExpression());
            MethodInvocationTree toBool = unqualifiedCall(inner, "toBool");
            if (toBool != null && toBool.getArguments().size() == 1) {
                Block block = BlockFactory.newBlock(BlockType.NOT);
                block.inputs.put("value", convertExpression(toBool.getArguments().get(0)));
                return block;
            }
            MethodInvocationTree eq = unqualifiedCall(inner, "eq");
            if (eq != null && eq.getArguments().size() == 2) {
                return compare("!=", eq.getArguments().get(0), eq.getArguments().get(1));
            }
            return null;
        }
        MethodInvocationTree eq = unqualifiedCall(arg, "eq");
        if (eq != null && eq.getArguments().size() == 2) {
            return compare("==", eq.getArguments().get(0), eq.getArguments().get(1));
        }
        if (arg instanceof BinaryTree binary) {
            if (binary.getKind() == Tree.Kind.CONDITIONAL_AND
                    || binary.getKind() == Tree.Kind.CONDITIONAL_OR) {
                MethodInvocationTree left = unqualifiedCall(binary.getLeftOperand(), "toBool");
                MethodInvocationTree right = unqualifiedCall(binary.getRightOperand(), "toBool");
                if (left != null && left.getArguments().size() == 1
                        && right != null && right.getArguments().size() == 1) {
                    Block block = BlockFactory.newBlock(BlockType.LOGIC);
                    block.fields.put("op", binary.getKind() == Tree.Kind.CONDITIONAL_OR ? "||" : "&&");
                    block.inputs.put("left", convertExpression(left.getArguments().get(0)));
                    block.inputs.put("right", convertExpression(right.getArguments().get(0)));
                    return block;
                }
            }
            String operator = comparisonOperator(binary.getKind());
            if (operator != null) {
                MethodInvocationTree left = unqualifiedCall(binary.getLeftOperand(), "toDouble");
                MethodInvocationTree right = unqualifiedCall(binary.getRightOperand(), "toDouble");
                if (left != null && left.getArguments().size() == 1
                        && right != null && right.getArguments().size() == 1) {
                    Block block = BlockFactory.newBlock(BlockType.COMPARE);
                    block.fields.put("op", operator);
                    block.inputs.put("left", convertExpression(left.getArguments().get(0)));
                    block.inputs.put("right", convertExpression(right.getArguments().get(0)));
                    return block;
                }
            }
        }
        return null;
    }

    private Block compare(String operator, ExpressionTree left, ExpressionTree right) {
        Block block = BlockFactory.newBlock(BlockType.COMPARE);
        block.fields.put("op", operator);
        block.inputs.put("left", convertExpression(left));
        block.inputs.put("right", convertExpression(right));
        return block;
    }

    private static String comparisonOperator(Tree.Kind kind) {
        return switch (kind) {
            case GREATER_THAN -> ">";
            case LESS_THAN -> "<";
            case GREATER_THAN_EQUAL -> ">=";
            case LESS_THAN_EQUAL -> "<=";
            default -> null;
        };
    }

    private Block convertIntegerValueOf(MethodInvocationTree invocation) {
        ExpressionTree argument = unwrap(invocation.getArguments().get(0));
        Block random = convertRandom(argument);
        if (random != null) {
            return random;
        }
        if (argument instanceof BinaryTree binary) {
            String operator = switch (binary.getKind()) {
                case PLUS -> "+";
                case MINUS -> "-";
                case MULTIPLY -> "*";
                default -> null;
            };
            if (operator != null) {
                MethodInvocationTree left = unqualifiedCall(binary.getLeftOperand(), "toInt");
                MethodInvocationTree right = unqualifiedCall(binary.getRightOperand(), "toInt");
                if (left != null && left.getArguments().size() == 1
                        && right != null && right.getArguments().size() == 1) {
                    return math(operator, left.getArguments().get(0), right.getArguments().get(0));
                }
            }
        }
        MethodInvocationTree div = unqualifiedCall(argument, "div");
        if (div != null && div.getArguments().size() == 2) {
            MethodInvocationTree left = unqualifiedCall(div.getArguments().get(0), "toInt");
            MethodInvocationTree right = unqualifiedCall(div.getArguments().get(1), "toInt");
            if (left != null && left.getArguments().size() == 1
                    && right != null && right.getArguments().size() == 1) {
                return math("/", left.getArguments().get(0), right.getArguments().get(0));
            }
        }
        MethodInvocationTree mod = unqualifiedCall(argument, "mod");
        if (mod != null && mod.getArguments().size() == 2) {
            MethodInvocationTree left = unqualifiedCall(mod.getArguments().get(0), "toInt");
            MethodInvocationTree right = unqualifiedCall(mod.getArguments().get(1), "toInt");
            if (left != null && left.getArguments().size() == 1
                    && right != null && right.getArguments().size() == 1) {
                return math("%", left.getArguments().get(0), right.getArguments().get(0));
            }
        }
        return null;
    }

    private Block convertRandom(ExpressionTree argument) {
        if (!(argument instanceof BinaryTree sum) || sum.getKind() != Tree.Kind.PLUS
                || !isIntLiteral(sum.getLeftOperand(), 1)) {
            return null;
        }
        ExpressionTree castExpression = unwrap(sum.getRightOperand());
        if (!(castExpression instanceof TypeCastTree cast)
                || !"int".equals(cast.getType().toString())) {
            return null;
        }
        ExpressionTree productExpression = unwrap(cast.getExpression());
        if (!(productExpression instanceof BinaryTree product)
                || product.getKind() != Tree.Kind.MULTIPLY) {
            return null;
        }
        if (!isClassCall(product.getLeftOperand(), "Math", "java.lang.Math", "random")
                || invocationArgumentCount(product.getLeftOperand()) != 0) {
            return null;
        }
        if (!isClassCall(product.getRightOperand(), "Math", "java.lang.Math", "max")
                || invocationArgumentCount(product.getRightOperand()) != 2) {
            return null;
        }
        MethodInvocationTree max = (MethodInvocationTree) unwrap(product.getRightOperand());
        if (!isIntLiteral(max.getArguments().get(0), 1)) {
            return null;
        }
        MethodInvocationTree toInt = unqualifiedCall(max.getArguments().get(1), "toInt");
        if (toInt == null || toInt.getArguments().size() != 1) {
            return null;
        }
        Block block = BlockFactory.newBlock(BlockType.RANDOM_NUM);
        block.inputs.put("max", convertExpression(toInt.getArguments().get(0)));
        return block;
    }

    private Block math(String operator, ExpressionTree left, ExpressionTree right) {
        Block block = BlockFactory.newBlock(BlockType.MATH_OP);
        block.fields.put("op", operator);
        block.inputs.put("left", convertExpression(left));
        block.inputs.put("right", convertExpression(right));
        return block;
    }

    private Block convertTextJoin(BinaryTree binary) {
        MethodInvocationTree left = isClassCall(binary.getLeftOperand(), "String", "java.lang.String",
                "valueOf") ? (MethodInvocationTree) unwrap(binary.getLeftOperand()) : null;
        MethodInvocationTree right = isClassCall(binary.getRightOperand(), "String", "java.lang.String",
                "valueOf") ? (MethodInvocationTree) unwrap(binary.getRightOperand()) : null;
        if (left == null || right == null || left.getArguments().size() != 1
                || right.getArguments().size() != 1) {
            return null;
        }
        Block block = BlockFactory.newBlock(BlockType.TEXT_JOIN);
        block.inputs.put("left", convertExpression(left.getArguments().get(0)));
        block.inputs.put("right", convertExpression(right.getArguments().get(0)));
        return block;
    }

    private RepeatMatch matchRepeat(ForLoopTree loop) {
        if (loop.getInitializer().size() != 2 || loop.getUpdate().size() != 1) {
            return null;
        }
        if (!(loop.getInitializer().get(0) instanceof VariableTree first)
                || !(loop.getInitializer().get(1) instanceof VariableTree second)) {
            return null;
        }
        if (!"int".equals(first.getType().toString()) || !"int".equals(second.getType().toString())
                || !isIntLiteral(first.getInitializer(), 0)) {
            return null;
        }
        MethodInvocationTree toInt = unqualifiedCall(second.getInitializer(), "toInt");
        if (toInt == null || toInt.getArguments().size() != 1) {
            return null;
        }
        ExpressionTree condition = unwrap(loop.getCondition());
        if (!(condition instanceof BinaryTree binary) || binary.getKind() != Tree.Kind.LESS_THAN) {
            return null;
        }
        String firstVariable = first.getName().toString();
        String secondVariable = second.getName().toString();
        if (!(unwrap(binary.getLeftOperand()) instanceof IdentifierTree leftName)
                || !firstVariable.equals(leftName.getName().toString())
                || !(unwrap(binary.getRightOperand()) instanceof IdentifierTree rightName)
                || !secondVariable.equals(rightName.getName().toString())) {
            return null;
        }
        ExpressionTree update = unwrap(loop.getUpdate().get(0).getExpression());
        if (!(update instanceof UnaryTree unary) || unary.getKind() != Tree.Kind.POSTFIX_INCREMENT) {
            return null;
        }
        ExpressionTree updated = unwrap(unary.getExpression());
        if (!(updated instanceof IdentifierTree updatedName)
                || !firstVariable.equals(updatedName.getName().toString())) {
            return null;
        }
        return new RepeatMatch(new LinkedHashSet<>(List.of(firstVariable, secondVariable)),
                toInt.getArguments().get(0));
    }

    private boolean blockBodyReferencesVariables(List<Block> blocks, Set<String> names) {
        Set<String> variables = new LinkedHashSet<>(names);
        for (Block block : blocks) {
            if (blockReferencesVariables(block, variables)) {
                return true;
            }
        }
        return false;
    }

    private boolean blockReferencesVariables(Block block, Set<String> names) {
        if (block == null) {
            return false;
        }
        if (block.type == BlockType.CUSTOM_STATEMENT || block.type == BlockType.CUSTOM_EXPRESSION) {
            if (containsVariable(block.field("code"), names)) {
                return true;
            }
        }
        if (block.type == BlockType.FOR_LOOP) {
            if (containsVariable(block.field("init"), names)
                    || containsVariable(block.field("condition"), names)
                    || containsVariable(block.field("update"), names)) {
                return true;
            }
        }
        for (Block child : block.body) {
            if (blockReferencesVariables(child, names)) {
                return true;
            }
        }
        for (Block child : block.elseBody) {
            if (blockReferencesVariables(child, names)) {
                return true;
            }
        }
        for (Block input : block.inputs.values()) {
            if (blockReferencesVariables(input, names)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsVariable(String text, Set<String> names) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (String name : names) {
            Pattern pattern = Pattern.compile(
                    "(?<![\\p{L}\\p{N}_$])" + Pattern.quote(name) + "(?![\\p{L}\\p{N}_$])");
            if (pattern.matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    private boolean isScannerNextLine(ExpressionTree expression) {
        MethodInvocationTree invocation = instanceCall(expression, "scanner", null, "nextLine");
        return invocation != null && invocation.getArguments().isEmpty();
    }

    private AskDialogValue extractAskDialog(ExpressionTree expression) {
        MethodInvocationTree toString = classCall(expression, "Objects", "java.util.Objects", "toString");
        if (toString == null || toString.getArguments().size() != 2
                || !"".equals(stringLiteralValue(toString.getArguments().get(1)))) {
            return null;
        }
        MethodInvocationTree dialog = classCall(toString.getArguments().get(0),
                "JOptionPane", "javax.swing.JOptionPane", "showInputDialog");
        if (dialog == null || dialog.getArguments().size() != 2
                || !isNullLiteral(dialog.getArguments().get(0))) {
            return null;
        }
        String prompt = stringLiteralValue(dialog.getArguments().get(1));
        return prompt == null ? null : new AskDialogValue(prompt);
    }

    private static boolean isNullLiteral(ExpressionTree expression) {
        return unwrap(expression) instanceof LiteralTree literal
                && literal.getKind() == Tree.Kind.NULL_LITERAL;
    }

    private static boolean isIntLiteral(ExpressionTree expression, int expected) {
        ExpressionTree value = unwrap(expression);
        return value instanceof LiteralTree literal
                && literal.getKind() == Tree.Kind.INT_LITERAL
                && literal.getValue() instanceof Integer number
                && number == expected;
    }

    private static String stringLiteralValue(ExpressionTree expression) {
        ExpressionTree value = unwrap(expression);
        if (!(value instanceof LiteralTree literal)
                || literal.getKind() != Tree.Kind.STRING_LITERAL) {
            return null;
        }
        return literal.getValue() == null ? "" : literal.getValue().toString();
    }

    private MethodInvocationTree unqualifiedCall(ExpressionTree expression, String name) {
        ExpressionTree value = unwrap(expression);
        if (!(value instanceof MethodInvocationTree invocation)
                || !(invocation.getMethodSelect() instanceof IdentifierTree identifier)) {
            return null;
        }
        return name.equals(identifier.getName().toString()) ? invocation : null;
    }

    private MethodInvocationTree instanceCall(ExpressionTree expression, String receiver,
                                               String qualifiedReceiver, String method) {
        ExpressionTree value = unwrap(expression);
        if (!(value instanceof MethodInvocationTree invocation)) {
            return null;
        }
        if (!methodName(invocation).equals(method)
                || !(invocation.getMethodSelect() instanceof MemberSelectTree select)) {
            return null;
        }
        String owner = qualifiedName(select.getExpression());
        if (receiver.equals(owner) || (qualifiedReceiver != null && qualifiedReceiver.equals(owner))) {
            return invocation;
        }
        return null;
    }

    private boolean isInstanceCall(ExpressionTree expression, String receiver,
                                   String qualifiedReceiver, String method) {
        return instanceCall(expression, receiver, qualifiedReceiver, method) != null;
    }

    private boolean isClassCall(ExpressionTree expression, String simpleOwner,
                                String qualifiedOwner, String method) {
        return classCall(expression, simpleOwner, qualifiedOwner, method) != null;
    }

    private MethodInvocationTree classCall(ExpressionTree expression, String simpleOwner,
                                           String qualifiedOwner, String method) {
        ExpressionTree value = unwrap(expression);
        if (!(value instanceof MethodInvocationTree invocation)
                || !methodName(invocation).equals(method)
                || !(invocation.getMethodSelect() instanceof MemberSelectTree select)) {
            return null;
        }
        String owner = qualifiedName(select.getExpression());
        return simpleOwner.equals(owner) || qualifiedOwner.equals(owner) ? invocation : null;
    }

    private static String methodName(MethodInvocationTree invocation) {
        ExpressionTree select = invocation.getMethodSelect();
        if (select instanceof IdentifierTree identifier) {
            return identifier.getName().toString();
        }
        if (select instanceof MemberSelectTree member) {
            return member.getIdentifier().toString();
        }
        return "";
    }

    private static int invocationArgumentCount(ExpressionTree expression) {
        ExpressionTree value = unwrap(expression);
        return value instanceof MethodInvocationTree invocation
                ? invocation.getArguments().size() : -1;
    }

    private static String qualifiedName(ExpressionTree expression) {
        if (expression == null) {
            return "";
        }
        ExpressionTree value = unwrap(expression);
        if (value instanceof IdentifierTree identifier) {
            return identifier.getName().toString();
        }
        if (value instanceof MemberSelectTree member) {
            String owner = qualifiedName(member.getExpression());
            return owner.isEmpty() ? member.getIdentifier().toString()
                    : owner + "." + member.getIdentifier();
        }
        return "";
    }

    private static ExpressionTree unwrap(ExpressionTree expression) {
        ExpressionTree value = expression;
        while (value instanceof ParenthesizedTree parenthesized) {
            value = parenthesized.getExpression();
        }
        return value;
    }

    private String text(Tree tree) {
        if (tree == null) {
            return "";
        }
        long start = positions.getStartPosition(unit, tree);
        long end = positions.getEndPosition(unit, tree);
        if (start >= 0 && end >= start && end <= source.length()) {
            return source.substring((int) start, (int) end).trim();
        }
        return tree.toString().trim();
    }

    private String span(List<? extends Tree> trees) {
        if (trees == null || trees.isEmpty()) {
            return "";
        }
        Tree first = trees.get(0);
        Tree last = trees.get(trees.size() - 1);
        long start = positions.getStartPosition(unit, first);
        long end = positions.getEndPosition(unit, last);
        if (start >= 0 && end >= start && end <= source.length()) {
            return source.substring((int) start, (int) end).trim();
        }
        StringBuilder builder = new StringBuilder();
        for (Tree tree : trees) {
            if (builder.length() > 0) {
                builder.append(", ");
            }
            builder.append(text(tree));
        }
        return builder.toString();
    }

    private Block customExpression(String code) {
        Block block = BlockFactory.newBlock(BlockType.CUSTOM_EXPRESSION);
        block.fields.put("code", normalizeCode(code));
        return block;
    }

    private Block textLiteral(String value) {
        Block block = BlockFactory.newBlock(BlockType.TEXT_LITERAL);
        block.fields.put("value", value == null ? "" : value);
        return block;
    }

    private Block numberLiteral(String value) {
        Block block = BlockFactory.newBlock(BlockType.NUM_LITERAL);
        block.fields.put("value", value);
        return block;
    }

    private Block booleanLiteral(boolean value) {
        Block block = BlockFactory.newBlock(BlockType.BOOLEAN_LITERAL);
        block.fields.put("value", value ? "true" : "false");
        return block;
    }

    private static String shortText(String value, int max) {
        String text = value == null ? "" : value.replaceAll("\\s+", " ").trim();
        if (text.length() <= max) {
            return text;
        }
        return text.substring(0, Math.max(0, max - 1)) + "…";
    }

    /**
     * 多行 Java 片段在积木中用一个单行字段显示。文本块需要保留换行，因此遇到
     * 三引号时原样返回；其余代码做 Java 词法感知的空白压缩并去掉注释。
     */
    private static String normalizeCode(String value) {
        String text = value == null ? "" : value.trim();
        if (text.indexOf('\n') < 0 && text.indexOf('\r') < 0) {
            return text;
        }
        if (text.contains("\"\"\"")) {
            return text;
        }
        StringBuilder result = new StringBuilder(text.length());
        boolean pendingSpace = false;
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '/') {
                i += 2;
                while (i < text.length() && text.charAt(i) != '\n' && text.charAt(i) != '\r') {
                    i++;
                }
                pendingSpace = true;
                continue;
            }
            if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < text.length()
                        && !(text.charAt(i) == '*' && text.charAt(i + 1) == '/')) {
                    i++;
                }
                i = Math.min(text.length(), i + 2);
                pendingSpace = true;
                continue;
            }
            if (c == '"' || c == '\'') {
                if (pendingSpace && result.length() > 0) {
                    result.append(' ');
                }
                pendingSpace = false;
                char quote = c;
                result.append(c);
                i++;
                while (i < text.length()) {
                    char literal = text.charAt(i++);
                    result.append(literal);
                    if (literal == '\\' && i < text.length()) {
                        result.append(text.charAt(i++));
                        continue;
                    }
                    if (literal == quote) {
                        break;
                    }
                }
                continue;
            }
            if (Character.isWhitespace(c)) {
                pendingSpace = true;
                i++;
                continue;
            }
            if (pendingSpace && result.length() > 0) {
                result.append(' ');
            }
            pendingSpace = false;
            result.append(c);
            i++;
        }
        return result.toString();
    }

    private record RepeatMatch(Set<String> variableNames, ExpressionTree countExpression) {
    }

    private record AskDialogValue(String prompt) {
    }
}
