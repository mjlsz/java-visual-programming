package cn.javacn.editor.dev;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockCodeGenerator;
import cn.javacn.editor.blocks.BlockFactory;
import cn.javacn.editor.blocks.BlockProjectIO;
import cn.javacn.editor.core.JavaCompilerService;
import cn.javacn.editor.core.Runner;
import cn.javacn.editor.i18n.I18n;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 开发用积木代码生成测试：中英文各生成一次，编译并运行基础程序，验证项目读写。
 */
public final class BlockCodeSmoke {

    public static void main(String[] args) {
        try {
            for (I18n.Language language : new I18n.Language[]{I18n.Language.ZH, I18n.Language.EN}) {
                I18n.setLanguage(language);
                Locale.setDefault(language.locale());
                runLanguage(language);
            }
            System.out.println("Block code smoke test passed.");
            System.exit(0);
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }

    private static void runLanguage(I18n.Language language) throws Exception {
        System.out.println("=== " + language + " ===");
        Path base = Path.of("build", "block-code-smoke", language.code()).toAbsolutePath();
        if (Files.exists(base)) {
            JavaCompilerService.deleteRecursively(base);
        }
        Path sourceDir = base.resolve("src");
        Path classesDir = base.resolve("classes");
        Files.createDirectories(sourceDir);

        Block starter = BlockFactory.newStarterProgram();
        String starterCode = BlockCodeGenerator.generate(starter);
        Path starterSource = sourceDir.resolve("Main.java");
        Files.writeString(starterSource, starterCode, StandardCharsets.UTF_8);
        JavaCompilerService.CompileResult result = JavaCompilerService.compile(starterSource, null,
                StandardCharsets.UTF_8, classesDir);
        if (!result.success()) {
            System.out.println(starterCode);
            for (JavaCompilerService.DiagnosticInfo info : result.diagnostics()) {
                System.out.println(JavaCompilerService.formatDiagnostic(info));
            }
            throw new AssertionError("starter program failed to compile in " + language);
        }
        System.out.println("starter compiled, diagnostics=" + result.diagnostics().size());

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> output = new AtomicReference<>("");
        AtomicInteger exitCode = new AtomicInteger(-999);
        Runner runner = new Runner();
        runner.start("Main", base, java.util.List.of(classesDir), new Runner.Listener() {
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
                output.updateAndGet(previous -> previous + "\n[runner failure] " + message);
            }
        });
        if (!latch.await(20, TimeUnit.SECONDS)) {
            runner.stop();
            throw new AssertionError("starter program timed out in " + language);
        }
        String expected = I18n.t("blocks.default.helloWorld");
        if (exitCode.get() != 0 || !output.get().contains(expected)) {
            throw new AssertionError("unexpected program output in " + language + ": code=" + exitCode.get()
                    + " output=" + output.get());
        }
        System.out.println("starter ran, output=" + output.get().strip());

        Block sample = BlockFactory.newSampleProgram();
        Path projectFile = base.resolve("sample.jblocks");
        BlockProjectIO.save(sample, projectFile);
        Block loaded = BlockProjectIO.load(projectFile);
        String sampleCode = BlockCodeGenerator.generate(loaded);
        String originalCode = BlockCodeGenerator.generate(sample);
        if (!sampleCode.equals(originalCode)) {
            throw new AssertionError("project round-trip changed generated code in " + language);
        }
        Path sampleSource = sourceDir.resolve("Main.java");
        Files.writeString(sampleSource, sampleCode, StandardCharsets.UTF_8);
        JavaCompilerService.CompileResult sampleResult = JavaCompilerService.compile(sampleSource, null,
                StandardCharsets.UTF_8, classesDir);
        if (!sampleResult.success()) {
            System.out.println(sampleCode);
            for (JavaCompilerService.DiagnosticInfo info : sampleResult.diagnostics()) {
                System.out.println(JavaCompilerService.formatDiagnostic(info));
            }
            throw new AssertionError("sample program failed to compile in " + language);
        }
        System.out.println("sample compiled and project round-trip ok, file=" + projectFile);
        if (language == I18n.Language.EN) {
            System.out.println("----- English sample generated code -----");
            System.out.println(sampleCode);
        }
    }
}
