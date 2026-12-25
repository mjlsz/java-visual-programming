package cn.javacn.editor.core;

import cn.javacn.editor.i18n.I18n;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * 内置示例项目：第一次打开时释放到“文档”目录，之后保留用户的修改。
 */
public final class SampleProject {

    private static final List<String> FILES_ZH = List.of(
            "你好世界.java", "猜数字游戏.java", "成绩统计.java", "使用说明.txt");
    private static final List<String> FILES_EN = List.of(
            "HelloWorld.java", "GuessNumber.java", "ScoreStatistics.java", "README.txt");

    private SampleProject() {
    }

    public static Path ensureExtracted() throws IOException {
        boolean english = I18n.getLanguage() == I18n.Language.EN;
        Path documents = Path.of(System.getProperty("user.home"), "Documents");
        Path base = (Files.isDirectory(documents) ? documents : Path.of(System.getProperty("user.home")))
                .resolve(english ? "JavaBilingualEditorSamples" : "Java双语编辑器示例");
        Files.createDirectories(base);
        List<String> files = english ? FILES_EN : FILES_ZH;
        String resourceDir = english ? "/samples/en/" : "/samples/zh/";
        for (String name : files) {
            Path target = base.resolve(name);
            if (Files.exists(target)) {
                continue;
            }
            try (InputStream in = SampleProject.class.getResourceAsStream(resourceDir + name)) {
                if (in == null) {
                    continue;
                }
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        return base;
    }

    public static String firstSampleFileName() {
        return I18n.getLanguage() == I18n.Language.EN ? "HelloWorld.java" : "你好世界.java";
    }
}
