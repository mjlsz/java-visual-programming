package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockCodeGenerator;
import cn.javacn.editor.blocks.BlockFactory;
import cn.javacn.editor.blocks.BlockProjectIO;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.core.JavaCompilerService;
import cn.javacn.editor.core.Runner;
import cn.javacn.editor.i18n.I18n;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 验证新增的 Java 语言积木：for 循环、break、continue、自定义 Java 语句/表达式。
 */
public final class BlockJavaCommandsSmoke {

    public static void main(String[] args) {
        try {
            run();
            System.out.println("Java commands smoke test passed.");
            System.exit(0);
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }

    private static void run() throws Exception {
        I18n.setLanguage(I18n.Language.ZH);
        Locale.setDefault(I18n.Language.ZH.locale());
        Block root = program();
        String code = BlockCodeGenerator.generate(root);
        if (!code.contains("for (int i = 0; i < 6; i++)")) {
            throw new AssertionError("generated code should contain the configured for loop:\n" + code);
        }
        if (!code.contains("continue;") || !code.contains("break;")) {
            throw new AssertionError("generated code should contain break/continue:\n" + code);
        }
        System.out.println(code);

        Path base = Path.of("build", "java-commands-smoke").toAbsolutePath();
        if (Files.exists(base)) {
            JavaCompilerService.deleteRecursively(base);
        }
        Path sourceDir = base.resolve("src");
        Path classes = base.resolve("classes");
        Files.createDirectories(sourceDir);
        Path source = sourceDir.resolve("Main.java");
        Files.writeString(source, code, StandardCharsets.UTF_8);
        JavaCompilerService.CompileResult result = JavaCompilerService.compile(source, null,
                StandardCharsets.UTF_8, classes);
        if (!result.success()) {
            for (JavaCompilerService.DiagnosticInfo info : result.diagnostics()) {
                System.out.println(JavaCompilerService.formatDiagnostic(info));
            }
            throw new AssertionError("program with Java command blocks did not compile");
        }

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> output = new AtomicReference<>("");
        AtomicInteger exitCode = new AtomicInteger(-999);
        Runner runner = new Runner();
        runner.start("Main", base, List.of(classes), new Runner.Listener() {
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
            throw new AssertionError("program with Java command blocks timed out");
        }
        String text = output.get();
        if (exitCode.get() != 0 || !text.contains("cmd-1") || !text.contains("cmd-3")
                || text.contains("cmd-5")) {
            throw new AssertionError("unexpected output: code=" + exitCode.get() + " output=" + text);
        }
        System.out.println("command block program output=" + text.strip());

        Path projectFile = base.resolve("commands.jblocks");
        BlockProjectIO.save(root, projectFile);
        Block loaded = BlockProjectIO.load(projectFile);
        if (!BlockCodeGenerator.generate(loaded).equals(code)) {
            throw new AssertionError("Java command blocks did not survive project round-trip");
        }
    }

    private static Block program() {
        Block root = BlockFactory.newRoot();
        Block loop = BlockFactory.newBlock(BlockType.FOR_LOOP);
        loop.fields.put("init", "int i = 0");
        loop.fields.put("condition", "i < 6");
        loop.fields.put("update", "i++");

        Block ifEven = BlockFactory.newBlock(BlockType.IF_ELSE);
        ifEven.inputs.put("condition", customExpression("i % 2 == 0"));
        ifEven.body.add(BlockFactory.newBlock(BlockType.CONTINUE));
        loop.body.add(ifEven);

        Block ifFive = BlockFactory.newBlock(BlockType.IF_ELSE);
        ifFive.inputs.put("condition", customExpression("i == 5"));
        ifFive.body.add(BlockFactory.newBlock(BlockType.BREAK));
        loop.body.add(ifFive);

        Block print = BlockFactory.newBlock(BlockType.CUSTOM_STATEMENT);
        print.fields.put("code", "System.out.println(\"cmd-\" + i);");
        loop.body.add(print);
        root.body.add(loop);
        return root;
    }

    private static Block customExpression(String code) {
        Block expression = BlockFactory.newBlock(BlockType.CUSTOM_EXPRESSION);
        expression.fields.put("code", code);
        return expression;
    }
}
