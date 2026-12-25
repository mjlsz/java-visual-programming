package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockCodeGenerator;
import cn.javacn.editor.blocks.BlockFactory;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.blocks.JavaToBlocks;
import cn.javacn.editor.core.JavaCompilerService;
import cn.javacn.editor.core.JavaCompilerService.CompileResult;
import cn.javacn.editor.core.Runner;
import cn.javacn.editor.i18n.I18n;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Java 源码转积木的回归测试：生成代码往返转换、手写代码转换、字符串和错误处理。
 */
public final class BlockCodeToBlocksSmoke {

    public static void main(String[] args) {
        try {
            I18n.setLanguage(I18n.Language.ZH);
            Locale.setDefault(I18n.Language.ZH.locale());
            starterRoundTrip();
            sampleRoundTrip();
            expressionRoundTrip();
            forStatementRoundTrip();
            userCodeConversion();
            advancedHandwrittenConversion();
            rawCodeNormalizationConversion();
            varargsMainConversion();
            wildcardImportConversion();
            rejections();
            System.out.println("code-to-blocks smoke test passed");
            System.exit(0);
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }

    private static void starterRoundTrip() throws Exception {
        Block starter = BlockFactory.newStarterProgram();
        String original = BlockCodeGenerator.generate(starter);
        Block converted = JavaToBlocks.convert(original);
        checkTypes(converted, Set.of(BlockType.PRINT, BlockType.TEXT_LITERAL), Set.of());
        assertSameCode("starter", original, BlockCodeGenerator.generate(converted));
        compile(converted, "starter");
        System.out.println("starter round-trip ok");
    }

    private static void sampleRoundTrip() throws Exception {
        Block sample = BlockFactory.newSampleProgram();
        String original = BlockCodeGenerator.generate(sample);
        Block converted = JavaToBlocks.convert(original);
        checkTypes(converted, Set.of(BlockType.ASK_DIALOG, BlockType.VAR_SET, BlockType.SHOW_DIALOG,
                BlockType.REPEAT, BlockType.IF_ELSE, BlockType.PRINT, BlockType.VAR_GET,
                BlockType.TEXT_JOIN, BlockType.COMPARE), Set.of(BlockType.CUSTOM_STATEMENT,
                BlockType.CUSTOM_EXPRESSION));
        assertTrue(converted.body.size() == 5, "sample should convert to 5 top-level blocks");
        assertTrue(converted.body.get(0).type == BlockType.ASK_DIALOG, "sample block 0");
        assertTrue(converted.body.get(1).type == BlockType.VAR_SET, "sample block 1");
        assertTrue(converted.body.get(2).type == BlockType.SHOW_DIALOG, "sample block 2");
        assertTrue(converted.body.get(3).type == BlockType.REPEAT, "sample block 3");
        assertTrue(converted.body.get(4).type == BlockType.IF_ELSE, "sample block 4");
        assertSameCode("sample", original, BlockCodeGenerator.generate(converted));
        compile(converted, "sample");
        System.out.println("sample round-trip ok");
    }

    private static void expressionRoundTrip() throws Exception {
        Block root = BlockFactory.newRoot();
        root.body.add(showDialog("round-trip"));
        root.body.add(print(math("+", number("2"), number("3"))));
        root.body.add(print(compare(">", number("3"), number("2"))));
        Block logic = BlockFactory.newBlock(BlockType.LOGIC);
        logic.fields.put("op", "&&");
        logic.inputs.put("left", booleanLiteral("true"));
        Block not = BlockFactory.newBlock(BlockType.NOT);
        not.inputs.put("value", booleanLiteral("false"));
        logic.inputs.put("right", not);
        root.body.add(print(logic));
        Block random = BlockFactory.newBlock(BlockType.RANDOM_NUM);
        random.inputs.put("max", number("10"));
        root.body.add(print(random));
        root.body.add(print(textJoin("Hello", "World")));
        Block set = BlockFactory.newBlock(BlockType.VAR_SET);
        set.fields.put("var", "x");
        set.inputs.put("value", text("hi"));
        root.body.add(set);
        root.body.add(print(varGet("x")));
        Block ifElse = BlockFactory.newBlock(BlockType.IF_ELSE);
        ifElse.inputs.put("condition", compare("==", varGet("x"), text("hi")));
        ifElse.body.add(print(text("same")));
        ifElse.elseBody.add(print(text("diff")));
        root.body.add(ifElse);
        Block whileBlock = BlockFactory.newBlock(BlockType.WHILE);
        whileBlock.inputs.put("condition", booleanLiteral("false"));
        whileBlock.body.add(print(text("never")));
        root.body.add(whileBlock);
        Block repeat = BlockFactory.newBlock(BlockType.REPEAT);
        repeat.inputs.put("count", number("2"));
        repeat.body.add(print(text("loop")));
        root.body.add(repeat);
        Block ask = BlockFactory.newBlock(BlockType.ASK_DIALOG);
        ask.fields.put("prompt", "name?");
        ask.fields.put("var", "name");
        root.body.add(ask);
        Block input = BlockFactory.newBlock(BlockType.INPUT_CONSOLE);
        input.fields.put("var", "line");
        root.body.add(input);
        root.body.add(showDialog("done"));

        Block converted = JavaToBlocks.convert(BlockCodeGenerator.generate(root));
        Set<BlockType> types = collectTypes(converted);
        for (BlockType expected : new BlockType[]{BlockType.SHOW_DIALOG, BlockType.PRINT,
                BlockType.MATH_OP, BlockType.COMPARE, BlockType.LOGIC, BlockType.NOT,
                BlockType.RANDOM_NUM, BlockType.TEXT_JOIN, BlockType.NUM_LITERAL,
                BlockType.TEXT_LITERAL, BlockType.BOOLEAN_LITERAL, BlockType.VAR_SET,
                BlockType.VAR_GET, BlockType.IF_ELSE, BlockType.WHILE, BlockType.REPEAT,
                BlockType.ASK_DIALOG, BlockType.INPUT_CONSOLE}) {
            assertTrue(types.contains(expected), "expression round-trip missing " + expected);
        }
        assertTrue(!types.contains(BlockType.CUSTOM_STATEMENT)
                && !types.contains(BlockType.CUSTOM_EXPRESSION),
                "generated blocks should round-trip without custom fallback: " + types);
        compile(converted, "expressions");
        System.out.println("expression round-trip ok");
    }

    private static void forStatementRoundTrip() throws Exception {
        Block root = BlockFactory.newRoot();
        Block forBlock = BlockFactory.newBlock(BlockType.FOR_LOOP);
        forBlock.fields.put("init", "int i = 0");
        forBlock.fields.put("condition", "i < 5");
        forBlock.fields.put("update", "i++");
        Block exit = BlockFactory.newBlock(BlockType.IF_ELSE);
        exit.inputs.put("condition", customExpression("i == 3"));
        exit.body.add(BlockFactory.newBlock(BlockType.BREAK));
        forBlock.body.add(exit);
        Block print = BlockFactory.newBlock(BlockType.CUSTOM_STATEMENT);
        print.fields.put("code", "System.out.println(\"i=\" + i);");
        forBlock.body.add(print);
        root.body.add(forBlock);
        Block forContinue = BlockFactory.newBlock(BlockType.FOR_LOOP);
        forContinue.fields.put("init", "int j = 0");
        forContinue.fields.put("condition", "j < 3");
        forContinue.fields.put("update", "j++");
        Block skip = BlockFactory.newBlock(BlockType.IF_ELSE);
        skip.inputs.put("condition", customExpression("j == 1"));
        skip.body.add(BlockFactory.newBlock(BlockType.CONTINUE));
        forContinue.body.add(skip);
        forContinue.body.add(customStatement("System.out.println(\"j=\" + j);"));
        root.body.add(forContinue);

        Block converted = JavaToBlocks.convert(BlockCodeGenerator.generate(root));
        Set<BlockType> types = collectTypes(converted);
        assertTrue(types.contains(BlockType.FOR_LOOP), "converted program should contain for blocks");
        assertTrue(types.contains(BlockType.BREAK) && types.contains(BlockType.CONTINUE),
                "converted program should contain break/continue");
        assertTrue(types.contains(BlockType.CUSTOM_STATEMENT)
                        || types.contains(BlockType.CUSTOM_EXPRESSION),
                "unmatched Java expressions/statements should be preserved in custom blocks");
        CompileResult compiled = compileSource(BlockCodeGenerator.generate(converted), "for-statements");
        if (!compiled.success()) {
            throw new AssertionError("converted for/break/continue program did not compile");
        }
        String output = run("for-statements", compiled);
        assertTrue(output.contains("i=0") && output.contains("i=1") && output.contains("i=2")
                && !output.contains("i=3"), "for/break output wrong: " + output);
        assertTrue(output.contains("j=0") && output.contains("j=2")
                && !output.contains("j=1"), "for/continue output wrong: " + output);
        System.out.println("for statement round-trip ok");
    }

    private static void userCodeConversion() throws Exception {
        String source = """
                public class MyProgram {
                    public static void main(String[] args) {
                        int total = 0;
                        for (int i = 1; i <= 5; i++) {
                            total += i;
                        }
                        if (total == 15) {
                            System.out.println("sum=" + total);
                        } else {
                            System.out.println("wrong=" + total);
                        }
                        int n = 0;
                        while (n < 3) {
                            n++;
                        }
                        System.out.println("n=" + n);
                    }
                }
                """;
        Block converted = JavaToBlocks.convert(source);
        Set<BlockType> types = collectTypes(converted);
        assertTrue(types.contains(BlockType.FOR_LOOP), "handwritten for loop should become a for block");
        assertTrue(types.contains(BlockType.WHILE), "handwritten while loop should become a while block");
        assertTrue(types.contains(BlockType.IF_ELSE), "handwritten if should become an if block");
        String generated = BlockCodeGenerator.generate(converted);
        CompileResult compiled = compileSource(generated, "user-code");
        if (!compiled.success()) {
            throw new AssertionError("converted handwritten code did not compile:\n" + generated);
        }
        String output = run("user-code", compiled);
        assertTrue(output.contains("sum=15"), "converted code output should contain sum=15: " + output);
        assertTrue(output.contains("n=3"), "converted code output should contain n=3: " + output);
        System.out.println("handwritten code conversion ok");
    }

    private static void varargsMainConversion() throws Exception {
        String source = """
                public class VarargsMain {
                    public static void main(String... args) {
                        System.out.println("varargs-main-ok");
                    }
                }
                """;
        Block converted = JavaToBlocks.convert(source);
        compile(converted, "varargs-main");
        System.out.println("varargs main conversion ok");
    }

    private static void rawCodeNormalizationConversion() throws Exception {
        String source = """
                public class RawSpacing {
                    public static void main(String[] args) {
                        int x = 1;
                        switch (x) {
                            // this comment is not needed after conversion
                            case 1:
                                System.out.println("a  b"); /* keep two spaces */
                                break;
                            default:
                                System.out.println("other");
                        }
                    }
                }
                """;
        Block converted = JavaToBlocks.convert(source);
        String generated = BlockCodeGenerator.generate(converted);
        CompileResult compiled = compileSource(generated, "raw-spacing");
        if (!compiled.success()) {
            throw new AssertionError("normalized custom code did not compile:\n" + generated);
        }
        String output = run("raw-spacing", compiled).strip();
        assertTrue("a  b".equals(output), "string literal whitespace should survive: [" + output + "]");
        boolean normalized = false;
        for (Block block : converted.body) {
            if (block.type == BlockType.CUSTOM_STATEMENT && block.field("code") != null) {
                assertTrue(!block.field("code").contains("\n"),
                        "converted custom Java statement should be single-line for editing");
                normalized = true;
            }
        }
        assertTrue(normalized, "switch statement should be kept as a custom Java statement");
        System.out.println("raw code normalization ok");
    }

    private static void advancedHandwrittenConversion() throws Exception {
        String source = """
                public class Advanced {
                    public static void main(String[] args) {
                        for (int i = 0, j = 2; i < 3; i++, j--) {
                            System.out.println("pair=" + i + ":" + j);
                        }
                        int k = 0;
                        for (;;) {
                            if (k == 2) {
                                break;
                            }
                            k++;
                        }
                        System.out.println("k=" + k);
                        int x = 2;
                        switch (x) {
                            case 1:
                                System.out.println("one");
                                break;
                            default:
                                System.out.println("other");
                        }
                        try {
                            System.out.println("y=" + (10 / x));
                        } catch (ArithmeticException e) {
                            System.out.println("err");
                        }
                        int m = 0;
                        do {
                            m++;
                        } while (m < 2);
                        System.out.println("m=" + m);
                    }
                }
                """;
        Block converted = JavaToBlocks.convert(source);
        String generated = BlockCodeGenerator.generate(converted);
        CompileResult compiled = compileSource(generated, "advanced-handwritten");
        if (!compiled.success()) {
            throw new AssertionError("advanced handwritten code did not compile:\n" + generated);
        }
        String output = run("advanced-handwritten", compiled);
        for (String expected : List.of("pair=0:2", "pair=1:1", "pair=2:0", "k=2", "other", "y=5", "m=2")) {
            assertTrue(output.contains(expected), "advanced conversion missing " + expected + ": " + output);
        }
        Set<BlockType> types = collectTypes(converted);
        assertTrue(types.contains(BlockType.FOR_LOOP), "advanced conversion should keep for blocks");
        assertTrue(types.contains(BlockType.BREAK), "advanced conversion should keep break blocks");
        System.out.println("advanced handwritten conversion ok");
    }

    private static void wildcardImportConversion() throws Exception {
        String source = """
                import java.util.*;

                public class Wildcard {
                    public static void main(String[] args) {
                        System.out.println("wildcard-ok");
                    }
                }
                """;
        Block converted = JavaToBlocks.convert(source);
        compile(converted, "wildcard-import");
        System.out.println("wildcard import conversion ok");
    }

    private static void rejections() {
        expectFailure("syntax error", "public class Main { public static void main(String[] a) { int x = ; } }");
        expectFailure("package", "package demo; public class Main { public static void main(String[] a) { } }");
        expectFailure("extra import", "import java.sql.Date; public class Main { public static void main(String[] a) { } }");
        expectFailure("extra field", "public class Main { static int x; public static void main(String[] a) { } }");
        expectFailure("extra method", "public class Main { public static void main(String[] a) { } static void helper() { } }");
        expectFailure("nested type", "public class Main { static class Inner { } public static void main(String[] a) { } }");
        expectFailure("multiple top types", "public class Main { public static void main(String[] a) { } } class Other { }");
        expectFailure("no main", "public class Main { }");
        expectFailure("throws main", "public class Main { public static void main(String[] a) throws Exception { } }");
        expectFailure("class annotation", "@Deprecated public class Main { public static void main(String[] a) { } }");
        expectFailure("extends", "public class Main extends Object { public static void main(String[] a) { } }");
        System.out.println("conversion rejections ok");
    }

    private static void expectFailure(String name, String source) {
        try {
            JavaToBlocks.convert(source);
            throw new AssertionError("conversion should have failed: " + name);
        } catch (JavaToBlocks.ConversionException expected) {
            if (expected.getMessage() == null || expected.getMessage().isBlank()) {
                throw new AssertionError("conversion error should have a message: " + name);
            }
        }
    }

    private static void compile(Block root, String name) throws Exception {
        CompileResult result = compileSource(BlockCodeGenerator.generate(root), name);
        if (!result.success()) {
            throw new AssertionError("converted block code did not compile: " + name);
        }
    }

    private static CompileResult compileSource(String code, String name) throws Exception {
        Path base = Path.of("build", "code-to-blocks-smoke", name).toAbsolutePath();
        if (Files.exists(base)) {
            JavaCompilerService.deleteRecursively(base);
        }
        Path sourceDir = base.resolve("src");
        Files.createDirectories(sourceDir);
        Path source = sourceDir.resolve("Main.java");
        Files.writeString(source, code, StandardCharsets.UTF_8);
        return JavaCompilerService.compile(source, null, StandardCharsets.UTF_8, base.resolve("classes"));
    }

    private static String run(String name, CompileResult compiled) throws Exception {
        Path base = Path.of("build", "code-to-blocks-smoke", name).toAbsolutePath();
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> output = new AtomicReference<>("");
        AtomicInteger exitCode = new AtomicInteger(-999);
        Runner runner = new Runner();
        runner.start("Main", base, List.of(compiled.outputDir()), new Runner.Listener() {
            @Override
            public void onOutput(String text, boolean error) {
                output.updateAndGet(previous -> previous + text);
            }

            @Override
            public void onExit(int code, boolean stopped) {
                exitCode.set(code);
                latch.countDown();
            }

            @Override
            public void onFailure(String message) {
                output.updateAndGet(previous -> previous + message);
                latch.countDown();
            }
        });
        if (!latch.await(20, TimeUnit.SECONDS)) {
            runner.stop();
            throw new AssertionError("converted program timed out: " + name);
        }
        if (exitCode.get() != 0) {
            throw new AssertionError("converted program exited with " + exitCode.get()
                    + ": " + output.get());
        }
        return output.get();
    }

    private static void assertSameCode(String name, String expected, String actual) {
        if (!expected.equals(actual)) {
            System.out.println("Code differs after " + name + " round-trip.");
            System.out.println("----- expected -----");
            System.out.println(expected);
            System.out.println("----- actual -----");
            System.out.println(actual);
            throw new AssertionError(name + " round-trip changed generated Java");
        }
    }

    private static void checkTypes(Block root, Set<BlockType> required, Set<BlockType> forbidden) {
        Set<BlockType> types = collectTypes(root);
        for (BlockType type : required) {
            if (!types.contains(type)) {
                throw new AssertionError("missing block type " + type + " in " + types);
            }
        }
        for (BlockType type : forbidden) {
            if (types.contains(type)) {
                throw new AssertionError("unexpected block type " + type + " in " + types);
            }
        }
    }

    private static Set<BlockType> collectTypes(Block root) {
        Set<BlockType> types = EnumSet.noneOf(BlockType.class);
        collect(root, types);
        return types;
    }

    private static void collect(Block block, Set<BlockType> types) {
        if (block == null) {
            return;
        }
        types.add(block.type);
        for (Block child : block.body) {
            collect(child, types);
        }
        for (Block child : block.elseBody) {
            collect(child, types);
        }
        for (Block child : block.inputs.values()) {
            collect(child, types);
        }
    }

    private static Block print(Block value) {
        Block block = BlockFactory.newBlock(BlockType.PRINT);
        block.inputs.put("value", value);
        return block;
    }

    private static Block showDialog(String value) {
        Block block = BlockFactory.newBlock(BlockType.SHOW_DIALOG);
        block.inputs.put("value", text(value));
        return block;
    }

    private static Block math(String op, Block left, Block right) {
        Block block = BlockFactory.newBlock(BlockType.MATH_OP);
        block.fields.put("op", op);
        block.inputs.put("left", left);
        block.inputs.put("right", right);
        return block;
    }

    private static Block compare(String op, Block left, Block right) {
        Block block = BlockFactory.newBlock(BlockType.COMPARE);
        block.fields.put("op", op);
        block.inputs.put("left", left);
        block.inputs.put("right", right);
        return block;
    }

    private static Block textJoin(String left, String right) {
        Block block = BlockFactory.newBlock(BlockType.TEXT_JOIN);
        block.inputs.put("left", text(left));
        block.inputs.put("right", text(right));
        return block;
    }

    private static Block text(String value) {
        return BlockFactory.textLiteral(value);
    }

    private static Block number(String value) {
        return BlockFactory.numberLiteral(value);
    }

    private static Block varGet(String name) {
        return BlockFactory.varGet(name);
    }

    private static Block booleanLiteral(String value) {
        Block block = BlockFactory.newBlock(BlockType.BOOLEAN_LITERAL);
        block.fields.put("value", value);
        return block;
    }

    private static Block customExpression(String code) {
        Block block = BlockFactory.newBlock(BlockType.CUSTOM_EXPRESSION);
        block.fields.put("code", code);
        return block;
    }

    private static Block customStatement(String code) {
        Block block = BlockFactory.newBlock(BlockType.CUSTOM_STATEMENT);
        block.fields.put("code", code);
        return block;
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
