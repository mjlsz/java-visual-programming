package cn.javacn.editor.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * 应用设置，保存在当前用户的 AppData 目录中。
 */
public final class AppSettings {

    public static final int MAX_RECENT = 12;
    private static final long MAX_SETTINGS_BYTES = 1024L * 1024L;

    private final Path file;
    private final Properties props = new Properties();

    private int editorFontSize = 15;
    private boolean darkTheme = false;
    private String language = "zh";
    private boolean showProject = true;
    private boolean showOutline = true;
    private boolean showConsole = true;
    private boolean showAllFiles = false;
    private String lastFolder = "";
    private String lastDirectory = "";
    private final List<String> recentFiles = new ArrayList<>();
    private int windowX = -1;
    private int windowY = -1;
    private int windowWidth = 1360;
    private int windowHeight = 860;
    private boolean windowMaximized = false;
    private int projectWidth = 248;
    private int outlineWidth = 216;
    private int consoleHeight = 208;
    private int leftDivider = -1;
    private int rightDivider = -1;
    private int bottomDivider = -1;
    private boolean windowBoundsValid = false;
    private boolean showPalette = true;
    private boolean showCode = true;
    private boolean showOutput = true;
    private int paletteWidth = 280;
    private int codeWidth = 360;
    private int outputHeight = 208;

    public AppSettings() {
        this.file = settingsFile();
        load();
    }

    public static Path settingsDirectory() {
        String override = System.getProperty("javacn.settingsDir", "").trim();
        if (!override.isEmpty()) {
            return Path.of(override).toAbsolutePath().normalize();
        }
        String appData = System.getenv("APPDATA");
        Path base;
        if (appData != null && !appData.isBlank()) {
            base = Paths.get(appData);
        } else {
            base = Paths.get(System.getProperty("user.home"), ".config");
        }
        return base.resolve("JavaVisualProgramming");
    }

    private static Path settingsFile() {
        return settingsDirectory().resolve("settings.properties");
    }

    private void load() {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            if (Files.size(file) > MAX_SETTINGS_BYTES) {
                AppLog.warn("Settings file is too large and will be ignored: " + file);
                return;
            }
            try (InputStream in = Files.newInputStream(file)) {
                props.load(in);
            }
        } catch (IOException | RuntimeException e) {
            AppLog.warn("Could not read settings file: " + file, e);
            return;
        }
        editorFontSize = intValue("fontSize", editorFontSize, 11, 36);
        darkTheme = boolValue("darkTheme", darkTheme);
        language = props.getProperty("language", "zh");
        if (!"en".equalsIgnoreCase(language)) {
            language = "zh";
        }
        showProject = boolValue("showProject", showProject);
        showOutline = boolValue("showOutline", showOutline);
        showConsole = boolValue("showConsole", showConsole);
        showAllFiles = boolValue("showAllFiles", showAllFiles);
        lastFolder = props.getProperty("lastFolder", "");
        lastDirectory = props.getProperty("lastDirectory", "");
        windowX = intValue("windowX", -1, -20000, 20000);
        windowY = intValue("windowY", -1, -20000, 20000);
        windowWidth = intValue("windowWidth", windowWidth, 900, 10000);
        windowHeight = intValue("windowHeight", windowHeight, 600, 10000);
        windowMaximized = boolValue("windowMaximized", false);
        projectWidth = intValue("projectWidth", projectWidth, 160, 600);
        outlineWidth = intValue("outlineWidth", outlineWidth, 140, 600);
        consoleHeight = intValue("consoleHeight", consoleHeight, 100, 700);
        leftDivider = intValue("leftDivider", -1, 0, 10000);
        rightDivider = intValue("rightDivider", -1, 0, 10000);
        bottomDivider = intValue("bottomDivider", -1, 0, 10000);
        windowBoundsValid = boolValue("windowBoundsValid", false);
        showPalette = boolValue("blocks.showPalette", showPalette);
        showCode = boolValue("blocks.showCode", showCode);
        showOutput = boolValue("blocks.showOutput", showOutput);
        paletteWidth = intValue("blocks.paletteWidth", paletteWidth, 210, 520);
        codeWidth = intValue("blocks.codeWidth", codeWidth, 220, 800);
        outputHeight = intValue("blocks.outputHeight", outputHeight, 100, 700);
        int count = intValue("recent.count", 0, 0, MAX_RECENT);
        for (int i = 0; i < count; i++) {
            String value = props.getProperty("recent." + i);
            if (value != null && !value.isBlank() && !recentFiles.contains(value)) {
                recentFiles.add(value);
            }
        }
    }

    public synchronized void save() {
        props.setProperty("fontSize", Integer.toString(editorFontSize));
        props.setProperty("darkTheme", Boolean.toString(darkTheme));
        props.setProperty("language", language == null ? "zh" : language);
        props.setProperty("showProject", Boolean.toString(showProject));
        props.setProperty("showOutline", Boolean.toString(showOutline));
        props.setProperty("showConsole", Boolean.toString(showConsole));
        props.setProperty("showAllFiles", Boolean.toString(showAllFiles));
        props.setProperty("lastFolder", lastFolder == null ? "" : lastFolder);
        props.setProperty("lastDirectory", lastDirectory == null ? "" : lastDirectory);
        props.setProperty("windowX", Integer.toString(windowX));
        props.setProperty("windowY", Integer.toString(windowY));
        props.setProperty("windowWidth", Integer.toString(windowWidth));
        props.setProperty("windowHeight", Integer.toString(windowHeight));
        props.setProperty("windowMaximized", Boolean.toString(windowMaximized));
        props.setProperty("windowBoundsValid", Boolean.toString(windowBoundsValid));
        props.setProperty("projectWidth", Integer.toString(projectWidth));
        props.setProperty("outlineWidth", Integer.toString(outlineWidth));
        props.setProperty("consoleHeight", Integer.toString(consoleHeight));
        props.setProperty("leftDivider", Integer.toString(leftDivider));
        props.setProperty("rightDivider", Integer.toString(rightDivider));
        props.setProperty("bottomDivider", Integer.toString(bottomDivider));
        props.setProperty("blocks.showPalette", Boolean.toString(showPalette));
        props.setProperty("blocks.showCode", Boolean.toString(showCode));
        props.setProperty("blocks.showOutput", Boolean.toString(showOutput));
        props.setProperty("blocks.paletteWidth", Integer.toString(paletteWidth));
        props.setProperty("blocks.codeWidth", Integer.toString(codeWidth));
        props.setProperty("blocks.outputHeight", Integer.toString(outputHeight));
        props.setProperty("recent.count", Integer.toString(recentFiles.size()));
        for (int i = 0; i < recentFiles.size(); i++) {
            props.setProperty("recent." + i, recentFiles.get(i));
        }
        try {
            Files.createDirectories(file.getParent());
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            props.store(buffer, "Java Visual Programming settings");
            FileSupport.writeAtomic(file, buffer.toByteArray());
        } catch (IOException e) {
            AppLog.error("Could not save settings file: " + file, e);
        }
    }

    private int intValue(String key, int defaultValue, int min, int max) {
        try {
            int value = Integer.parseInt(props.getProperty(key, Integer.toString(defaultValue)).trim());
            return Math.max(min, Math.min(max, value));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private boolean boolValue(String key, boolean defaultValue) {
        return Boolean.parseBoolean(props.getProperty(key, Boolean.toString(defaultValue)));
    }

    public void addRecent(Path path) {
        if (path == null) {
            return;
        }
        String value = path.toAbsolutePath().normalize().toString();
        recentFiles.remove(value);
        recentFiles.add(0, value);
        while (recentFiles.size() > MAX_RECENT) {
            recentFiles.remove(recentFiles.size() - 1);
        }
    }

    public List<String> getRecentFiles() {
        return new ArrayList<>(recentFiles);
    }

    public void clearRecent() {
        recentFiles.clear();
    }

    public void removeRecent(Path path) {
        if (path == null) {
            return;
        }
        String value = path.toAbsolutePath().normalize().toString();
        recentFiles.remove(value);
    }

    public void removeRecentUnder(Path prefix) {
        if (prefix == null) {
            return;
        }
        Path normalized = prefix.toAbsolutePath().normalize();
        recentFiles.removeIf(value -> {
            try {
                Path path = Paths.get(value).toAbsolutePath().normalize();
                return path.equals(normalized) || path.startsWith(normalized);
            } catch (Exception e) {
                return false;
            }
        });
    }

    public void remapRecent(Path oldPrefix, Path newPrefix) {
        if (oldPrefix == null || newPrefix == null) {
            return;
        }
        Path oldNormalized = oldPrefix.toAbsolutePath().normalize();
        Path newNormalized = newPrefix.toAbsolutePath().normalize();
        List<String> remapped = new ArrayList<>();
        for (String value : recentFiles) {
            try {
                Path path = Paths.get(value).toAbsolutePath().normalize();
                Path target = path;
                if (path.equals(oldNormalized)) {
                    target = newNormalized;
                } else if (path.startsWith(oldNormalized)) {
                    target = newNormalized.resolve(oldNormalized.relativize(path));
                }
                String result = target.toString();
                if (!remapped.contains(result)) {
                    remapped.add(result);
                }
            } catch (Exception e) {
                if (!remapped.contains(value)) {
                    remapped.add(value);
                }
            }
        }
        recentFiles.clear();
        recentFiles.addAll(remapped);
        while (recentFiles.size() > MAX_RECENT) {
            recentFiles.remove(recentFiles.size() - 1);
        }
    }

    public Path getFile() {
        return file;
    }

    public int getEditorFontSize() {
        return editorFontSize;
    }

    public void setEditorFontSize(int editorFontSize) {
        this.editorFontSize = Math.max(11, Math.min(36, editorFontSize));
    }

    public boolean isDarkTheme() {
        return darkTheme;
    }

    public void setDarkTheme(boolean darkTheme) {
        this.darkTheme = darkTheme;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = "en".equalsIgnoreCase(language) ? "en" : "zh";
    }

    public boolean isShowProject() {
        return showProject;
    }

    public void setShowProject(boolean showProject) {
        this.showProject = showProject;
    }

    public boolean isShowOutline() {
        return showOutline;
    }

    public void setShowOutline(boolean showOutline) {
        this.showOutline = showOutline;
    }

    public boolean isShowConsole() {
        return showConsole;
    }

    public void setShowConsole(boolean showConsole) {
        this.showConsole = showConsole;
    }

    public boolean isShowAllFiles() {
        return showAllFiles;
    }

    public void setShowAllFiles(boolean showAllFiles) {
        this.showAllFiles = showAllFiles;
    }

    public String getLastFolder() {
        return lastFolder == null ? "" : lastFolder;
    }

    public void setLastFolder(String lastFolder) {
        this.lastFolder = lastFolder == null ? "" : lastFolder;
    }

    public String getLastDirectory() {
        return lastDirectory == null ? "" : lastDirectory;
    }

    public void setLastDirectory(String lastDirectory) {
        this.lastDirectory = lastDirectory == null ? "" : lastDirectory;
    }

    public int getWindowX() {
        return windowX;
    }

    public void setWindowX(int windowX) {
        this.windowX = windowX;
    }

    public int getWindowY() {
        return windowY;
    }

    public void setWindowY(int windowY) {
        this.windowY = windowY;
    }

    public int getWindowWidth() {
        return windowWidth;
    }

    public void setWindowWidth(int windowWidth) {
        this.windowWidth = windowWidth;
    }

    public int getWindowHeight() {
        return windowHeight;
    }

    public void setWindowHeight(int windowHeight) {
        this.windowHeight = windowHeight;
    }

    public boolean isWindowMaximized() {
        return windowMaximized;
    }

    public void setWindowMaximized(boolean windowMaximized) {
        this.windowMaximized = windowMaximized;
    }

    public boolean isWindowBoundsValid() {
        return windowBoundsValid;
    }

    public void setWindowBoundsValid(boolean windowBoundsValid) {
        this.windowBoundsValid = windowBoundsValid;
    }

    public int getProjectWidth() {
        return projectWidth;
    }

    public void setProjectWidth(int projectWidth) {
        this.projectWidth = projectWidth;
    }

    public int getOutlineWidth() {
        return outlineWidth;
    }

    public void setOutlineWidth(int outlineWidth) {
        this.outlineWidth = outlineWidth;
    }

    public int getConsoleHeight() {
        return consoleHeight;
    }

    public void setConsoleHeight(int consoleHeight) {
        this.consoleHeight = consoleHeight;
    }

    public int getLeftDivider() {
        return leftDivider;
    }

    public void setLeftDivider(int leftDivider) {
        this.leftDivider = leftDivider;
    }

    public int getRightDivider() {
        return rightDivider;
    }

    public void setRightDivider(int rightDivider) {
        this.rightDivider = rightDivider;
    }

    public int getBottomDivider() {
        return bottomDivider;
    }

    public void setBottomDivider(int bottomDivider) {
        this.bottomDivider = bottomDivider;
    }

    public boolean isShowPalette() {
        return showPalette;
    }

    public void setShowPalette(boolean showPalette) {
        this.showPalette = showPalette;
    }

    public boolean isShowCode() {
        return showCode;
    }

    public void setShowCode(boolean showCode) {
        this.showCode = showCode;
    }

    public boolean isShowOutput() {
        return showOutput;
    }

    public void setShowOutput(boolean showOutput) {
        this.showOutput = showOutput;
    }

    public int getPaletteWidth() {
        return paletteWidth;
    }

    public void setPaletteWidth(int paletteWidth) {
        this.paletteWidth = paletteWidth;
    }

    public int getCodeWidth() {
        return codeWidth;
    }

    public void setCodeWidth(int codeWidth) {
        this.codeWidth = codeWidth;
    }

    public int getOutputHeight() {
        return outputHeight;
    }

    public void setOutputHeight(int outputHeight) {
        this.outputHeight = outputHeight;
    }
}
