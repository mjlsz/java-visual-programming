package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockCodeGenerator;
import cn.javacn.editor.blocks.BlockFactory;
import cn.javacn.editor.blocks.BlockProjectIO;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.core.JavaCompilerService;
import cn.javacn.editor.i18n.I18n;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * 生成 examples 目录中的中英文积木示例项目，并验证生成的 Java 可以编译。
 */
public final class BlockExampleGenerator {

    public static void main(String[] args) {
        try {
            Path examples = Path.of("examples");
            Files.createDirectories(examples);
            generated(I18n.Language.ZH);
            generated(I18n.Language.EN);
            System.out.println("examples generated");
            System.exit(0);
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }

    private static void generated(I18n.Language language) throws Exception {
        I18n.setLanguage(language);
        Locale.setDefault(language.locale());
        boolean zh = language == I18n.Language.ZH;
        String suffix = zh ? "zh" : "en";

        Block greeting = BlockFactory.newSampleProgram();
        BlockProjectIO.save(greeting, Path.of("examples", "greeting-" + suffix + ".jblocks"));
        verifyCompiles(greeting, suffix + "-greeting");

        Block guess = buildGuessNumber(zh);
        BlockProjectIO.save(guess, Path.of("examples", "guess-number-" + suffix + ".jblocks"));
        verifyCompiles(guess, suffix + "-guess");
        System.out.println("saved " + language + " examples");
    }

    private static Block buildGuessNumber(boolean zh) {
        String targetVar = zh ? "目标" : "target";
        String guessVar = zh ? "猜测" : "guess";
        String intro = zh ? "我想了一个 1 到 10 的数字，猜猜看！" : "I picked a number from 1 to 10. Can you guess it?";
        String wrong = zh ? "不对，再试一次。" : "Not quite - try again.";
        String right = zh ? "猜对了！" : "You got it!";

        Block root = BlockFactory.newRoot();
        root.body.add(print(intro));

        Block setTarget = BlockFactory.newBlock(BlockType.VAR_SET);
        setTarget.fields.put("var", targetVar);
        Block random = BlockFactory.newBlock(BlockType.RANDOM_NUM);
        random.inputs.put("max", BlockFactory.numberLiteral("10"));
        setTarget.inputs.put("value", random);
        root.body.add(setTarget);

        Block setGuess = BlockFactory.newBlock(BlockType.VAR_SET);
        setGuess.fields.put("var", guessVar);
        setGuess.inputs.put("value", BlockFactory.numberLiteral("0"));
        root.body.add(setGuess);

        Block loop = BlockFactory.newBlock(BlockType.WHILE);
        loop.inputs.put("condition", compare(guessVar, targetVar));
        Block input = BlockFactory.newBlock(BlockType.INPUT_CONSOLE);
        input.fields.put("var", guessVar);
        loop.body.add(input);

        Block check = BlockFactory.newBlock(BlockType.IF_ELSE);
        check.inputs.put("condition", compare(guessVar, targetVar));
        check.body.add(print(wrong));
        check.elseBody.add(print(right));
        loop.body.add(check);
        root.body.add(loop);
        return root;
    }

    private static Block compare(String guessVar, String targetVar) {
        Block compare = BlockFactory.newBlock(BlockType.COMPARE);
        compare.fields.put("op", "!=");
        compare.inputs.put("left", BlockFactory.varGet(guessVar));
        compare.inputs.put("right", BlockFactory.varGet(targetVar));
        return compare;
    }

    private static Block print(String text) {
        Block print = BlockFactory.newBlock(BlockType.PRINT);
        print.inputs.put("value", BlockFactory.textLiteral(text));
        return print;
    }

    private static void verifyCompiles(Block root, String name) throws Exception {
        Path base = Path.of("build", "example-compile", name).toAbsolutePath();
        if (Files.exists(base)) {
            JavaCompilerService.deleteRecursively(base);
        }
        Path sourceDir = base.resolve("src");
        Files.createDirectories(sourceDir);
        Path source = sourceDir.resolve("Main.java");
        Files.writeString(source, BlockCodeGenerator.generate(root), StandardCharsets.UTF_8);
        JavaCompilerService.CompileResult result = JavaCompilerService.compile(source, null,
                StandardCharsets.UTF_8, base.resolve("classes"));
        if (!result.success()) {
            for (JavaCompilerService.DiagnosticInfo info : result.diagnostics()) {
                System.out.println(JavaCompilerService.formatDiagnostic(info));
            }
            throw new IllegalStateException("example does not compile: " + name);
        }
    }
}
