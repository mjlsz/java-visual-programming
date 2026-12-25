package cn.javacn.editor.dev;

import cn.javacn.editor.i18n.I18n;
import cn.javacn.editor.ui.Ui;
import cn.javacn.editor.ui.Theme;

import javax.swing.*;
import javax.swing.plaf.metal.MetalFileChooserUI;
import java.awt.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * 开发用探针：检查 JDK 自带的文件选择器和确认框按钮是否随语言切换。
 */
public final class LocaleProbe {

    private LocaleProbe() {
    }

    public static void main(String[] args) throws Exception {
        StringBuilder out = new StringBuilder();
        for (I18n.Language language : new I18n.Language[]{I18n.Language.ZH, I18n.Language.EN}) {
            SwingUtilities.invokeAndWait(() -> {
                try {
                    I18n.setLanguage(language);
                    Locale.setDefault(language.locale());
                    UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                    Ui.installGlobalFonts();
                    out.append("==== ").append(language).append(" ====\n");
                    out.append("OptionPane.okButtonText=").append(UIManager.getString("OptionPane.okButtonText")).append('\n');
                    out.append("OptionPane.cancelButtonText=").append(UIManager.getString("OptionPane.cancelButtonText")).append('\n');
                    out.append("FileChooser.lookInLabelText=").append(UIManager.getString("FileChooser.lookInLabelText")).append('\n');
                    out.append("FileChooser.fileNameLabelText=").append(UIManager.getString("FileChooser.fileNameLabelText")).append('\n');
                    out.append("FileChooser.openButtonText=").append(UIManager.getString("FileChooser.openButtonText")).append('\n');
                    JFileChooser chooser = Ui.fileChooser(Theme.light(), null, "title");
                    out.append("-- Windows/System UI --\n");
                    out.append("defaultLocale=").append(Locale.getDefault())
                            .append(" chooserLocale=").append(chooser.getLocale())
                            .append(" uiLocale=").append(chooser.getUI().getClass().getName()).append('\n');
                    traverse(chooser, out, 0);
                    JFileChooser metalChooser = new JFileChooser() {
                        {
                            setUI(new MetalFileChooserUI(this));
                        }
                    };
                    out.append("-- Metal UI --\n");
                    traverse(metalChooser, out, 0);
                } catch (Exception e) {
                    out.append("ERROR: ").append(e).append('\n');
                }
            });
        }
        Path target = Path.of("build", "locale-probe.txt");
        Files.createDirectories(target.getParent());
        Files.writeString(target, out.toString(), StandardCharsets.UTF_8);
        System.out.println("probe written: " + target.toAbsolutePath());
        System.exit(0);
    }

    private static void traverse(Component component, StringBuilder out, int depth) {
        if (depth > 7) {
            return;
        }
        if (component instanceof JLabel label) {
            String text = label.getText();
            if (text != null && !text.isBlank()) {
                out.append("  ".repeat(depth)).append("label: ").append(text).append('\n');
            }
        } else if (component instanceof AbstractButton button) {
            String text = button.getText();
            if (text != null && !text.isBlank()) {
                out.append("  ".repeat(depth)).append("button: ").append(text).append('\n');
            }
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                traverse(child, out, depth + 1);
            }
        }
    }
}
