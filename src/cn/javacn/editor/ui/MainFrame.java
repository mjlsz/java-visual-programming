package cn.javacn.editor.ui;

import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.core.AppInfo;
import cn.javacn.editor.core.AppLog;
import cn.javacn.editor.core.FileSupport;
import cn.javacn.editor.core.JavaCompilerService;
import cn.javacn.editor.core.JavaLanguage;
import cn.javacn.editor.core.OutlineItem;
import cn.javacn.editor.core.Runner;
import cn.javacn.editor.core.SampleProject;
import cn.javacn.editor.i18n.I18n;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.border.MatteBorder;
import javax.swing.filechooser.FileFilter;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.basic.BasicMenuBarUI;
import javax.swing.plaf.basic.BasicMenuItemUI;
import javax.swing.plaf.basic.BasicMenuUI;
import javax.swing.plaf.basic.BasicPopupMenuSeparatorUI;
import javax.swing.plaf.basic.BasicPopupMenuUI;
import javax.swing.Timer;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 主窗口：菜单、工具栏、项目树、标签页、代码大纲、输出控制台与状态栏。
 */
public final class MainFrame extends JFrame implements ProjectPanel.Host, WelcomePanel.Host {

    private static final String BUILD_DIR_NAME = ".javacn-build";

    private static final List<EncodingChoice> ENCODINGS = List.of(
            new EncodingChoice("encoding.utf8", StandardCharsets.UTF_8),
            new EncodingChoice("encoding.gbk", Charset.forName("GBK")),
            new EncodingChoice("encoding.gb18030", Charset.forName("GB18030")),
            new EncodingChoice("encoding.utf16le", StandardCharsets.UTF_16LE),
            new EncodingChoice("encoding.utf16be", StandardCharsets.UTF_16BE));

    private static final List<SeparatorChoice> LINE_SEPARATORS = List.of(
            new SeparatorChoice("eol.crlf", "\r\n"),
            new SeparatorChoice("eol.lf", "\n"),
            new SeparatorChoice("eol.cr", "\r"));

    private record EncodingChoice(String labelKey, Charset charset) {
    }

    private record SeparatorChoice(String labelKey, String value) {
    }

    private record DiagnosticLines(Set<Integer> errors, Set<Integer> warnings) {
    }

    private record TabSnapshot(String title, Path path, Charset charset, String lineSeparator, boolean bom,
                               boolean javaFile, String text, boolean dirty, int caretLine, int caretColumn) {
    }

    private final AppSettings settings;
    private Theme theme;

    // 主区域
    private JPanel mainRoot;
    private JPanel toolbar;
    private JLabel brandLabel;
    private final List<FlatButton> toolbarButtons = new ArrayList<>();
    private final List<ToolbarSeparator> toolbarSeparators = new ArrayList<>();
    private FlatButton toolbarNew;
    private FlatButton toolbarOpen;
    private FlatButton toolbarSave;
    private FlatButton toolbarUndo;
    private FlatButton toolbarRedo;
    private FlatButton toolbarFind;
    private FlatButton toolbarCompile;
    private FlatButton toolbarRun;
    private FlatButton toolbarStop;
    private FlatButton toolbarToggleProject;
    private FlatButton toolbarToggleOutline;
    private FlatButton toolbarToggleConsole;
    private FlatButton toolbarTheme;

    private JSplitPane projectSplit;
    private JSplitPane editorOutlineSplit;
    private JSplitPane mainVerticalSplit;
    private ProjectPanel projectPanel;
    private OutlinePanel outlinePanel;
    private BottomPanel bottomPanel;
    private WelcomePanel welcomePanel;
    private JScrollPane welcomeScroll;
    private StatusBar statusBar;
    private CardLayout centerCardsLayout;
    private JPanel centerCards;
    private JTabbedPane tabbedPane;
    private final List<EditorTab> tabs = new ArrayList<>();
    private EditorTab currentTab;

    // 菜单
    private JMenuBar menuBar;
    private JMenu fileMenu;
    private JMenu editMenu;
    private JMenu viewMenu;
    private JMenu buildMenu;
    private JMenu toolsMenu;
    private JMenu helpMenu;
    private JMenu recentMenu;
    private JMenu encodingMenu;
    private JMenu separatorMenu;
    private JMenu languageMenu;
    private JMenuItem languageZhItem;
    private JMenuItem languageEnItem;
    private JMenuItem saveMenuItem;
    private JMenuItem saveAsMenuItem;
    private JMenuItem saveAllMenuItem;
    private JMenuItem closeMenuItem;
    private JMenuItem closeAllMenuItem;
    private JMenuItem undoMenuItem;
    private JMenuItem redoMenuItem;
    private JMenuItem cutMenuItem;
    private JMenuItem copyMenuItem;
    private JMenuItem pasteMenuItem;
    private JMenuItem selectAllMenuItem;
    private JMenuItem findMenuItem;
    private JMenuItem replaceMenuItem;
    private JMenuItem gotoMenuItem;
    private JMenuItem commentMenuItem;
    private JMenuItem completeMenuItem;
    private JMenuItem duplicateLineMenuItem;
    private JMenuItem compileMenuItem;
    private JMenuItem runMenuItem;
    private JMenuItem stopMenuItem;
    private JMenuItem cleanMenuItem;
    private JMenuItem showProjectMenuItem;
    private JMenuItem showOutlineMenuItem;
    private JMenuItem showConsoleMenuItem;
    private JMenuItem showAllFilesMenuItem;
    private JMenuItem darkThemeMenuItem;
    private JMenuItem zoomInMenuItem;
    private JMenuItem zoomOutMenuItem;
    private JMenuItem zoomResetMenuItem;
    private JMenuItem nextTabMenuItem;
    private JMenuItem prevTabMenuItem;
    private JMenuItem copyFilePathMenuItem;
    private JMenuItem revealFileMenuItem;
    private final List<JMenuItem> encodingMenuItems = new ArrayList<>();
    private final List<JMenuItem> separatorMenuItems = new ArrayList<>();

    private FindReplaceDialog findDialog;
    private final Timer outlineTimer = new Timer(280, e -> updateOutlineNow());
    private final Map<Path, DiagnosticLines> diagnosticMarkers = new HashMap<>();

    private Runner currentRunner;
    private volatile boolean running;
    private volatile boolean building;
    private boolean dividersRestored;
    private Rectangle lastNormalBounds;
    private int lastProjectWidth;
    private int lastOutlineWidth;
    private int lastConsoleHeight;

    public MainFrame(AppSettings settings) {
        super("");
        I18n.setLanguage(I18n.Language.fromCode(settings.getLanguage()));
        Locale.setDefault(I18n.locale());
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // 使用当前外观
        }
        Ui.installGlobalFonts();
        UIManager.put("FileChooser.useSystemExtensionHiding", Boolean.FALSE);
        setTitle(I18n.t("app.title"));
        this.settings = settings;
        this.theme = settings.isDarkTheme() ? Theme.dark() : Theme.light();
        Ui.applyUiDefaults(theme);
        setupMenuUiKeys();
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1120, 680));
        setupWindowIcon();
        outlineTimer.setRepeats(false);
        lastProjectWidth = clamp(settings.getProjectWidth(), 160, 520);
        lastOutlineWidth = clamp(settings.getOutlineWidth(), 140, 480);
        lastConsoleHeight = clamp(settings.getConsoleHeight(), 110, 520);
        buildUi();
        buildMenuBar();
        findDialog = new FindReplaceDialog(this, theme);
        restoreWindowBounds();
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                handleExit();
            }
        });
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if ((getExtendedState() & Frame.MAXIMIZED_BOTH) == 0 && getWidth() > 0 && getHeight() > 0) {
                    lastNormalBounds = getBounds();
                }
            }
        });
        applyTheme(theme);
        updateRecentUi();
        activeTabChanged();
        setStatus(I18n.t("status.ready"), StatusBar.Tone.READY);
        SwingUtilities.invokeLater(this::restoreDividersOnce);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private void setupWindowIcon() {
        List<Image> images = new ArrayList<>();
        for (int size : new int[]{16, 24, 32, 48, 64, 128}) {
            ImageIcon icon = Ui.loadAppIcon(size);
            if (icon != null) {
                images.add(icon.getImage());
            }
        }
        if (!images.isEmpty()) {
            setIconImages(images);
        }
    }

    private void restoreWindowBounds() {
        Rectangle available = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        if (settings.isWindowBoundsValid()) {
            Rectangle saved = new Rectangle(settings.getWindowX(), settings.getWindowY(),
                    settings.getWindowWidth(), settings.getWindowHeight());
            if (saved.width < 900 || saved.height < 600) {
                saved.setSize(Math.min(1344, available.width), Math.min(840, available.height));
            }
            if (saved.width > available.width) {
                saved.width = available.width;
            }
            if (saved.height > available.height) {
                saved.height = available.height;
            }
            if (saved.x < available.x || saved.y < available.y
                    || saved.x + saved.width > available.x + available.width
                    || saved.y + saved.height > available.y + available.height
                    || !saved.intersects(available)) {
                saved.x = available.x + (available.width - saved.width) / 2;
                saved.y = available.y + (available.height - saved.height) / 2;
            }
            setBounds(saved);
            lastNormalBounds = new Rectangle(saved);
        } else {
            int width = Math.min(1344, available.width - 24);
            int height = Math.min(840, available.height - 24);
            width = Math.max(1000, width);
            height = Math.max(640, height);
            int x = available.x + (available.width - width) / 2;
            int y = available.y + (available.height - height) / 2;
            setBounds(x, y, width, height);
            lastNormalBounds = getBounds();
        }
        if (settings.isWindowMaximized()) {
            setExtendedState(MAXIMIZED_BOTH);
        }
    }

    // ==================================================================
    // 界面搭建
    // ==================================================================

    private void buildUi() {
        projectPanel = new ProjectPanel(theme, this);
        outlinePanel = new OutlinePanel(theme);
        outlinePanel.setSelectionHandler(this::outlineItemSelected);
        welcomePanel = new WelcomePanel(theme, this);
        welcomeScroll = new JScrollPane(welcomePanel);
        welcomeScroll.setBorder(BorderFactory.createEmptyBorder());
        welcomeScroll.getViewport().setBackground(theme.window);
        welcomeScroll.setBackground(theme.window);
        welcomeScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        welcomeScroll.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        welcomeScroll.getVerticalScrollBar().setUnitIncrement(24);
        Ui.styleScrollBars(welcomeScroll, theme);
        bottomPanel = new BottomPanel(theme);
        bottomPanel.setInputSender(this::sendProgramInput);
        bottomPanel.setHideAction(() -> setConsoleVisible(false));
        bottomPanel.setIssueActivator(this::jumpToDiagnostic);

        tabbedPane = new JTabbedPane();
        tabbedPane.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        tabbedPane.setBorder(BorderFactory.createEmptyBorder());
        tabbedPane.setOpaque(true);
        tabbedPane.setBackground(theme.editorBg);
        tabbedPane.setForeground(theme.text);
        tabbedPane.setFont(Ui.uiFont(Font.PLAIN, 13));
        tabbedPane.setUI(new FlatTabbedPaneUI(theme));
        tabbedPane.addChangeListener(e -> activeTabChanged());
        tabbedPane.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    SwingUtilities.invokeLater(() -> {
                        if (currentTab != null) {
                            currentTab.getEditor().focusEditor();
                        }
                    });
                }
            }
        });

        centerCardsLayout = new CardLayout();
        centerCards = new JPanel(centerCardsLayout);
        centerCards.setOpaque(true);
        centerCards.setBackground(theme.editorBg);
        centerCards.add(welcomeScroll, "welcome");
        centerCards.add(tabbedPane, "editor");

        editorOutlineSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, centerCards, outlinePanel);
        editorOutlineSplit.setResizeWeight(1.0);
        styleSplitPane(editorOutlineSplit);
        projectSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, projectPanel, editorOutlineSplit);
        projectSplit.setResizeWeight(0.0);
        styleSplitPane(projectSplit);
        mainVerticalSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, projectSplit, bottomPanel);
        mainVerticalSplit.setResizeWeight(1.0);
        styleSplitPane(mainVerticalSplit);
        projectPanel.setMinimumSize(new Dimension(160, 0));
        outlinePanel.setMinimumSize(new Dimension(140, 0));
        bottomPanel.setMinimumSize(new Dimension(0, 90));
        centerCards.setMinimumSize(new Dimension(320, 200));

        projectPanel.setVisible(settings.isShowProject());
        outlinePanel.setVisible(settings.isShowOutline());
        bottomPanel.setVisible(settings.isShowConsole());

        statusBar = new StatusBar(theme);
        toolbar = buildToolbar();
        mainRoot = new JPanel(new BorderLayout());
        mainRoot.setBackground(theme.window);
        mainRoot.add(toolbar, BorderLayout.NORTH);
        mainRoot.add(mainVerticalSplit, BorderLayout.CENTER);
        mainRoot.add(statusBar, BorderLayout.SOUTH);
        setContentPane(mainRoot);
    }

    private void styleSplitPane(JSplitPane splitPane) {
        splitPane.setDividerSize(1);
        splitPane.setContinuousLayout(true);
        splitPane.setOneTouchExpandable(false);
        splitPane.setBorder(BorderFactory.createEmptyBorder());
        splitPane.setOpaque(false);
        splitPane.setBackground(theme.border);
    }

    private JPanel buildToolbar() {
        JPanel bar = new JPanel();
        bar.setLayout(new BoxLayout(bar, BoxLayout.X_AXIS));
        bar.setOpaque(true);
        bar.setBackground(theme.toolbar);
        bar.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 1, 0, theme.border),
                new EmptyBorder(6, 10, 6, 10)));
        bar.setPreferredSize(new Dimension(400, 48));

        brandLabel = new JLabel(I18n.t("app.title"), Ui.loadAppIcon(24), SwingConstants.LEFT);
        brandLabel.setFont(Ui.uiFont(Font.BOLD, 14));
        brandLabel.setForeground(theme.text);
        brandLabel.setIconTextGap(8);
        brandLabel.setAlignmentY(Component.CENTER_ALIGNMENT);
        brandLabel.setBorder(new EmptyBorder(0, 2, 0, 4));
        bar.add(brandLabel);
        bar.add(addToolbarSeparator());

        toolbarNew = makeToolbarButton(I18n.t("toolbar.label.new"), Icons.Type.NEW, I18n.t("toolbar.new"),
                this::newUntitledJava);
        toolbarOpen = makeToolbarButton(I18n.t("toolbar.label.open"), Icons.Type.OPEN, I18n.t("toolbar.open"),
                this::openFileDialog);
        toolbarSave = makeToolbarButton(I18n.t("toolbar.label.save"), Icons.Type.SAVE, I18n.t("toolbar.save"),
                this::saveCurrent);
        bar.add(toolbarNew);
        bar.add(toolbarOpen);
        bar.add(toolbarSave);
        bar.add(addToolbarSeparator());

        toolbarUndo = makeToolbarButton(I18n.t("toolbar.label.undo"), Icons.Type.UNDO, I18n.t("toolbar.undo"), () -> {
            if (currentTab != null) {
                currentTab.getEditor().undo();
            }
        });
        toolbarRedo = makeToolbarButton(I18n.t("toolbar.label.redo"), Icons.Type.REDO, I18n.t("toolbar.redo"), () -> {
            if (currentTab != null) {
                currentTab.getEditor().redo();
            }
        });
        bar.add(toolbarUndo);
        bar.add(toolbarRedo);
        bar.add(addToolbarSeparator());

        toolbarFind = makeToolbarButton(I18n.t("toolbar.label.find"), Icons.Type.SEARCH, I18n.t("toolbar.find"),
                () -> openFindDialog(false));
        bar.add(toolbarFind);
        bar.add(addToolbarSeparator());

        toolbarCompile = makeToolbarButton(I18n.t("toolbar.label.compile"), Icons.Type.COMPILE, I18n.t("toolbar.compile"),
                () -> startCompile(false));
        toolbarRun = makeToolbarButton(I18n.t("toolbar.label.run"), Icons.Type.RUN, I18n.t("toolbar.run"),
                () -> startCompile(true));
        toolbarStop = makeToolbarButton(I18n.t("toolbar.label.stop"), Icons.Type.STOP, I18n.t("toolbar.stop"),
                this::stopProgram);
        bar.add(toolbarCompile);
        bar.add(toolbarRun);
        bar.add(toolbarStop);
        bar.add(Box.createHorizontalGlue());

        toolbarToggleProject = makeToolbarIconButton(Icons.Type.PANEL_LEFT, I18n.t("toolbar.toggleProject"),
                this::toggleProjectPanel);
        toolbarToggleOutline = makeToolbarIconButton(Icons.Type.PANEL_RIGHT, I18n.t("toolbar.toggleOutline"),
                this::toggleOutlinePanel);
        toolbarToggleConsole = makeToolbarIconButton(Icons.Type.PANEL_BOTTOM, I18n.t("toolbar.toggleConsole"),
                this::toggleConsolePanel);
        bar.add(toolbarToggleProject);
        bar.add(toolbarToggleOutline);
        bar.add(toolbarToggleConsole);
        bar.add(addToolbarSeparator());
        toolbarTheme = makeToolbarIconButton(theme.dark ? Icons.Type.SUN : Icons.Type.MOON,
                theme.dark ? I18n.t("toolbar.theme.toLight") : I18n.t("toolbar.theme.toDark"), this::toggleTheme);
        bar.add(toolbarTheme);
        return bar;
    }

    private FlatButton makeToolbarButton(String text, Icons.Type icon, String tooltip, Runnable action) {
        FlatButton button = new FlatButton(theme, text, icon, FlatButton.Style.TOOLBAR)
                .withHeight(34).withPadding(9).withIconSize(16).withIconGap(6);
        button.setAlignmentY(Component.CENTER_ALIGNMENT);
        button.setToolTipText(tooltip);
        button.addActionListener(e -> safe(action).run());
        toolbarButtons.add(button);
        return button;
    }

    private FlatButton makeToolbarIconButton(Icons.Type icon, String tooltip, Runnable action) {
        FlatButton button = new FlatButton(theme, "", icon, FlatButton.Style.TOOLBAR).iconOnly(34);
        button.setAlignmentY(Component.CENTER_ALIGNMENT);
        button.setToolTipText(tooltip);
        button.addActionListener(e -> safe(action).run());
        toolbarButtons.add(button);
        return button;
    }

    private ToolbarSeparator addToolbarSeparator() {
        ToolbarSeparator separator = new ToolbarSeparator(theme.border);
        toolbarSeparators.add(separator);
        return separator;
    }

    private static KeyStroke ctrl(int keyCode) {
        return KeyStroke.getKeyStroke(keyCode, InputEvent.CTRL_DOWN_MASK);
    }

    private static KeyStroke ctrlShift(int keyCode) {
        return KeyStroke.getKeyStroke(keyCode, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);
    }

    private static KeyStroke alt(int keyCode) {
        return KeyStroke.getKeyStroke(keyCode, InputEvent.ALT_DOWN_MASK);
    }

    private static KeyStroke key(int keyCode) {
        return KeyStroke.getKeyStroke(keyCode, 0);
    }

    private JMenuItem menuItem(String text, KeyStroke accelerator, Runnable action) {
        JMenuItem item = new JMenuItem(text);
        if (accelerator != null) {
            item.setAccelerator(accelerator);
        }
        Runnable guarded = safe(action);
        item.addActionListener(e -> guarded.run());
        return item;
    }

    private void buildMenuBar() {
        menuBar = new JMenuBar();

        // ---------------- 文件 ----------------
        fileMenu = new JMenu(I18n.t("menu.file"));
        fileMenu.add(menuItem(I18n.t("menu.file.newJava"), ctrl(KeyEvent.VK_N), this::newUntitledJava));
        fileMenu.add(menuItem(I18n.t("menu.file.openFile"), ctrl(KeyEvent.VK_O), this::openFileDialog));
        fileMenu.add(menuItem(I18n.t("menu.file.openFolder"), ctrlShift(KeyEvent.VK_O), this::openFolderDialog));
        fileMenu.add(menuItem(I18n.t("menu.file.openSample"), null, this::openSampleProject));
        recentMenu = new JMenu(I18n.t("menu.file.recent"));
        fileMenu.add(recentMenu);
        fileMenu.addSeparator();
        saveMenuItem = menuItem(I18n.t("menu.file.save"), ctrl(KeyEvent.VK_S), this::saveCurrent);
        saveAsMenuItem = menuItem(I18n.t("menu.file.saveAs"), ctrlShift(KeyEvent.VK_S), this::saveCurrentAs);
        saveAllMenuItem = menuItem(I18n.t("menu.file.saveAll"), null, this::saveAll);
        fileMenu.add(saveMenuItem);
        fileMenu.add(saveAsMenuItem);
        fileMenu.add(saveAllMenuItem);
        fileMenu.addSeparator();
        closeMenuItem = menuItem(I18n.t("menu.file.close"), ctrl(KeyEvent.VK_W), this::closeCurrentTab);
        closeAllMenuItem = menuItem(I18n.t("menu.file.closeAll"), null, this::closeAllTabs);
        fileMenu.add(closeMenuItem);
        fileMenu.add(closeAllMenuItem);
        fileMenu.addSeparator();
        fileMenu.add(menuItem(I18n.t("menu.file.exit"), null, this::handleExit));

        // ---------------- 编辑 ----------------
        editMenu = new JMenu(I18n.t("menu.edit"));
        undoMenuItem = menuItem(I18n.t("menu.edit.undo"), null, () -> withActiveEditor(CodeEditor::undo));
        redoMenuItem = menuItem(I18n.t("menu.edit.redo"), null, () -> withActiveEditor(CodeEditor::redo));
        editMenu.add(undoMenuItem);
        editMenu.add(redoMenuItem);
        editMenu.addSeparator();
        cutMenuItem = menuItem(I18n.t("menu.edit.cut"), null, this::cutActive);
        copyMenuItem = menuItem(I18n.t("menu.edit.copy"), null, this::copyActive);
        pasteMenuItem = menuItem(I18n.t("menu.edit.paste"), null, this::pasteActive);
        selectAllMenuItem = menuItem(I18n.t("menu.edit.selectAll"), null, this::selectAllActive);
        editMenu.add(cutMenuItem);
        editMenu.add(copyMenuItem);
        editMenu.add(pasteMenuItem);
        editMenu.add(selectAllMenuItem);
        editMenu.addSeparator();
        findMenuItem = menuItem(I18n.t("menu.edit.find"), ctrl(KeyEvent.VK_F), () -> openFindDialog(false));
        replaceMenuItem = menuItem(I18n.t("menu.edit.replace"), ctrl(KeyEvent.VK_H), () -> openFindDialog(true));
        gotoMenuItem = menuItem(I18n.t("menu.edit.goto"), ctrl(KeyEvent.VK_G), this::gotoLineDialog);
        editMenu.add(findMenuItem);
        editMenu.add(replaceMenuItem);
        editMenu.add(gotoMenuItem);
        editMenu.addSeparator();
        commentMenuItem = menuItem(I18n.t("menu.edit.comment"), null, () -> withActiveEditor(CodeEditor::toggleLineComment));
        completeMenuItem = menuItem(I18n.t("menu.edit.complete"), alt(KeyEvent.VK_SLASH),
                () -> withActiveEditor(CodeEditor::showCompletion));
        duplicateLineMenuItem = menuItem(I18n.t("menu.edit.duplicateLine"), null,
                () -> withActiveEditor(CodeEditor::duplicateCurrentLine));
        editMenu.add(commentMenuItem);
        editMenu.add(completeMenuItem);
        editMenu.add(duplicateLineMenuItem);

        // ---------------- 视图 ----------------
        viewMenu = new JMenu(I18n.t("menu.view"));
        nextTabMenuItem = menuItem(I18n.t("menu.view.nextTab"), ctrl(KeyEvent.VK_TAB), () -> selectRelativeTab(1));
        prevTabMenuItem = menuItem(I18n.t("menu.view.previousTab"), ctrlShift(KeyEvent.VK_TAB),
                () -> selectRelativeTab(-1));
        viewMenu.add(nextTabMenuItem);
        viewMenu.add(prevTabMenuItem);
        viewMenu.addSeparator();
        showProjectMenuItem = menuItem(I18n.t("menu.view.showProject"), alt(KeyEvent.VK_1), this::toggleProjectPanel);
        showOutlineMenuItem = menuItem(I18n.t("menu.view.showOutline"), alt(KeyEvent.VK_2), this::toggleOutlinePanel);
        showConsoleMenuItem = menuItem(I18n.t("menu.view.showConsole"), alt(KeyEvent.VK_3), this::toggleConsolePanel);
        viewMenu.add(showProjectMenuItem);
        viewMenu.add(showOutlineMenuItem);
        viewMenu.add(showConsoleMenuItem);
        viewMenu.addSeparator();
        zoomInMenuItem = menuItem(I18n.t("menu.view.zoomIn"), ctrl(KeyEvent.VK_EQUALS), () -> adjustFontSize(1));
        zoomOutMenuItem = menuItem(I18n.t("menu.view.zoomOut"), ctrl(KeyEvent.VK_MINUS), () -> adjustFontSize(-1));
        zoomResetMenuItem = menuItem(I18n.t("menu.view.zoomReset"), ctrl(KeyEvent.VK_0), this::resetFontSize);
        viewMenu.add(zoomInMenuItem);
        viewMenu.add(zoomOutMenuItem);
        viewMenu.add(zoomResetMenuItem);
        viewMenu.addSeparator();
        darkThemeMenuItem = menuItem(I18n.t("menu.view.darkTheme"), null, this::toggleTheme);
        showAllFilesMenuItem = menuItem(I18n.t("menu.view.showAllFiles"), null, this::toggleShowAllFiles);
        viewMenu.add(darkThemeMenuItem);
        viewMenu.add(showAllFilesMenuItem);
        viewMenu.addSeparator();
        languageMenu = new JMenu(I18n.t("menu.view.language"));
        languageZhItem = menuItem(I18n.t("language.zh"), null, () -> switchLanguage(I18n.Language.ZH));
        languageEnItem = menuItem(I18n.t("language.en"), null, () -> switchLanguage(I18n.Language.EN));
        languageMenu.add(languageZhItem);
        languageMenu.add(languageEnItem);
        viewMenu.add(languageMenu);

        // ---------------- 构建 ----------------
        buildMenu = new JMenu(I18n.t("menu.build"));
        compileMenuItem = menuItem(I18n.t("menu.build.compile"), key(KeyEvent.VK_F9), () -> startCompile(false));
        runMenuItem = menuItem(I18n.t("menu.build.run"), key(KeyEvent.VK_F5), () -> startCompile(true));
        stopMenuItem = menuItem(I18n.t("menu.build.stop"), KeyStroke.getKeyStroke(KeyEvent.VK_F5, InputEvent.SHIFT_DOWN_MASK),
                this::stopProgram);
        cleanMenuItem = menuItem(I18n.t("menu.build.clean"), null, this::cleanBuild);
        buildMenu.add(compileMenuItem);
        buildMenu.add(runMenuItem);
        buildMenu.add(stopMenuItem);
        buildMenu.addSeparator();
        buildMenu.add(cleanMenuItem);

        // ---------------- 工具 ----------------
        toolsMenu = new JMenu(I18n.t("menu.tools"));
        encodingMenu = new JMenu(I18n.t("menu.tools.encoding"));
        for (EncodingChoice choice : ENCODINGS) {
            JMenuItem item = menuItem(I18n.t(choice.labelKey()), null, () -> changeEncoding(choice.charset()));
            encodingMenuItems.add(item);
            encodingMenu.add(item);
        }
        separatorMenu = new JMenu(I18n.t("menu.tools.lineSeparator"));
        for (SeparatorChoice choice : LINE_SEPARATORS) {
            JMenuItem item = menuItem(I18n.t(choice.labelKey()), null, () -> changeLineSeparator(choice.value()));
            separatorMenuItems.add(item);
            separatorMenu.add(item);
        }
        toolsMenu.add(encodingMenu);
        toolsMenu.add(separatorMenu);
        toolsMenu.addSeparator();
        copyFilePathMenuItem = menuItem(I18n.t("menu.tools.copyPath"), null, this::copyCurrentFilePath);
        revealFileMenuItem = menuItem(I18n.t("menu.tools.reveal"), null, this::revealCurrentFile);
        toolsMenu.add(copyFilePathMenuItem);
        toolsMenu.add(revealFileMenuItem);

        // ---------------- 帮助 ----------------
        helpMenu = new JMenu(I18n.t("menu.help"));
        helpMenu.add(menuItem(I18n.t("menu.help.shortcuts"), key(KeyEvent.VK_F1), this::showShortcuts));
        helpMenu.add(menuItem(I18n.t("blocks.menu.help.openLogs"), null, this::openLogFolder));
        helpMenu.add(menuItem(I18n.t("blocks.menu.help.copyDiagnostics"), null, this::copyDiagnostics));
        helpMenu.addSeparator();
        helpMenu.add(menuItem(I18n.t("menu.help.about"), null, this::showAbout));

        menuBar.add(fileMenu);
        menuBar.add(editMenu);
        menuBar.add(viewMenu);
        menuBar.add(buildMenu);
        menuBar.add(toolsMenu);
        menuBar.add(helpMenu);
        setJMenuBar(menuBar);
        refreshRecentMenu();
    }

    // ==================================================================
    // 菜单主题
    // ==================================================================

    private void setupMenuUiKeys() {
        UIManager.put("MenuItem.selectionBackground", theme.accentSoft);
        UIManager.put("MenuItem.selectionForeground", theme.text);
        UIManager.put("MenuItem.acceleratorForeground", theme.muted);
        UIManager.put("MenuItem.acceleratorSelectionForeground", theme.accent);
        UIManager.put("MenuItem.disabledForeground", theme.muted);
        UIManager.put("MenuItem.acceleratorFont", new FontUIResource(Ui.uiFont(Font.PLAIN, 12)));
        UIManager.put("Menu.selectionBackground", theme.hover);
        UIManager.put("Menu.selectionForeground", theme.text);
        UIManager.put("Menu.disabledForeground", theme.muted);
        UIManager.put("MenuBar.background", theme.toolbar);
        UIManager.put("MenuBar.foreground", theme.text);
        UIManager.put("PopupMenu.background", theme.surface);
        UIManager.put("PopupMenu.foreground", theme.text);
        UIManager.put("PopupMenuSeparator.foreground", theme.border);
        UIManager.put("PopupMenuSeparator.background", theme.surface);
    }

    private void styleMenuBar() {
        if (menuBar == null) {
            return;
        }
        setupMenuUiKeys();
        menuBar.setUI(new BasicMenuBarUI());
        menuBar.setOpaque(true);
        menuBar.setBackground(theme.toolbar);
        menuBar.setForeground(theme.text);
        menuBar.setFont(Ui.uiFont(Font.PLAIN, 13));
        menuBar.setBorder(new MatteBorder(0, 0, 1, 0, theme.border));
        for (int i = 0; i < menuBar.getMenuCount(); i++) {
            styleMenu(menuBar.getMenu(i), true);
        }
        menuBar.revalidate();
        menuBar.repaint();
    }

    private void styleMenu(JMenu menu, boolean topLevel) {
        if (menu == null) {
            return;
        }
        setupMenuUiKeys();
        menu.setUI(new BasicMenuUI());
        menu.setOpaque(true);
        menu.setBackground(topLevel ? theme.toolbar : theme.surface);
        menu.setForeground(theme.text);
        menu.setFont(Ui.uiFont(Font.PLAIN, 13));
        menu.setBorder(new EmptyBorder(7, 12, 7, 12));
        JPopupMenu popup = menu.getPopupMenu();
        if (popup == null) {
            return;
        }
        popup.setUI(new BasicPopupMenuUI());
        popup.setOpaque(true);
        popup.setBackground(theme.surface);
        popup.setForeground(theme.text);
        popup.setFont(Ui.uiFont(Font.PLAIN, 13));
        popup.setBorder(new CompoundBorder(new LineBorder(theme.borderStrong, 1, true),
                new EmptyBorder(5, 0, 5, 0)));
        for (Component component : popup.getComponents()) {
            if (component instanceof JSeparator separator) {
                separator.setUI(new BasicPopupMenuSeparatorUI());
                separator.setForeground(theme.border);
                separator.setBackground(theme.surface);
            } else if (component instanceof JMenu submenu) {
                styleMenu(submenu, false);
            } else if (component instanceof JMenuItem item) {
                styleMenuItem(item);
            }
        }
    }

    private void styleMenuItem(JMenuItem item) {
        item.setUI(new BasicMenuItemUI());
        item.setOpaque(true);
        item.setBackground(theme.surface);
        item.setForeground(theme.text);
        item.setFont(Ui.uiFont(Font.PLAIN, 13));
        item.setBorder(new EmptyBorder(7, 14, 7, 16));
        item.setIconTextGap(8);
    }

    private void refreshRecentMenu() {
        if (recentMenu == null) {
            return;
        }
        setupMenuUiKeys();
        recentMenu.removeAll();
        List<String> recents = settings.getRecentFiles();
        if (recents.isEmpty()) {
            JMenuItem empty = new JMenuItem(I18n.t("menu.file.recentEmpty"));
            empty.setEnabled(false);
            recentMenu.add(empty);
            styleMenuItem(empty);
        } else {
            for (String value : recents) {
                Path path;
                try {
                    path = Path.of(value);
                } catch (Exception e) {
                    continue;
                }
                String display = shortenMiddle(path.toString(), 72);
                JMenuItem item = new JMenuItem(display);
                item.setToolTipText(path.toString());
                Runnable guarded = safe(() -> openRecentPath(path));
                item.addActionListener(e -> guarded.run());
                recentMenu.add(item);
                styleMenuItem(item);
            }
            recentMenu.addSeparator();
            JMenuItem clear = new JMenuItem(I18n.t("menu.file.recentClear"));
            clear.addActionListener(e -> safe(this::clearRecentHistory).run());
            recentMenu.add(clear);
            styleMenuItem(clear);
        }
        styleMenu(recentMenu, false);
        recentMenu.revalidate();
        recentMenu.repaint();
    }

    private static String shortenMiddle(String value, int max) {
        if (value == null) {
            return "";
        }
        if (value.length() <= max) {
            return value;
        }
        int tail = Math.max(8, max - 26);
        int head = Math.max(4, max - tail - 1);
        return value.substring(0, head) + "…" + value.substring(value.length() - tail);
    }

    private static String shortenEnd(String value, int max) {
        if (value == null) {
            return "";
        }
        if (value.length() <= max) {
            return value;
        }
        return value.substring(0, Math.max(0, max - 1)) + "…";
    }

    // ==================================================================
    // 主题
    // ==================================================================

    private void toggleTheme() {
        Theme next = theme.dark ? Theme.light() : Theme.dark();
        settings.setDarkTheme(next.dark);
        applyTheme(next);
        setStatus(I18n.f("status.themeSwitched",
                next.dark ? I18n.t("theme.darkWord") : I18n.t("theme.lightWord")), StatusBar.Tone.INFO);
    }

    private void applyTheme(Theme newTheme) {
        this.theme = newTheme;
        settings.setDarkTheme(newTheme.dark);
        Ui.applyUiDefaults(newTheme);
        if (mainRoot != null) {
            mainRoot.setBackground(newTheme.window);
        }
        toolbar.setBackground(newTheme.toolbar);
        toolbar.setBorder(new CompoundBorder(new MatteBorder(0, 0, 1, 0, newTheme.border),
                new EmptyBorder(6, 10, 6, 10)));
        brandLabel.setForeground(newTheme.text);
        for (FlatButton button : toolbarButtons) {
            button.setTheme(newTheme);
        }
        for (ToolbarSeparator separator : toolbarSeparators) {
            separator.setColor(newTheme.border);
        }
        toolbarTheme.setIconType(newTheme.dark ? Icons.Type.SUN : Icons.Type.MOON);
        toolbarTheme.setToolTipText(newTheme.dark ? I18n.t("toolbar.theme.toLight") : I18n.t("toolbar.theme.toDark"));
        styleSplitPane(projectSplit);
        styleSplitPane(editorOutlineSplit);
        styleSplitPane(mainVerticalSplit);
        projectPanel.applyTheme(newTheme);
        outlinePanel.applyTheme(newTheme);
        bottomPanel.applyTheme(newTheme);
        welcomePanel.applyTheme(newTheme);
        welcomeScroll.getViewport().setBackground(newTheme.window);
        welcomeScroll.setBackground(newTheme.window);
        Ui.styleScrollBars(welcomeScroll, newTheme);
        statusBar.applyTheme(newTheme);
        centerCards.setBackground(newTheme.editorBg);
        tabbedPane.setBackground(newTheme.editorBg);
        tabbedPane.setForeground(newTheme.text);
        tabbedPane.setUI(new FlatTabbedPaneUI(newTheme));
        int selected = tabbedPane.getSelectedIndex();
        for (int i = 0; i < tabs.size() && i < tabbedPane.getTabCount(); i++) {
            EditorTab tab = tabs.get(i);
            tab.applyTheme(newTheme);
            tab.getEditor().applyTheme(newTheme);
            tabbedPane.setTabComponentAt(i, tab.getHeader());
        }
        if (selected >= 0 && selected < tabbedPane.getTabCount()) {
            tabbedPane.setSelectedIndex(selected);
        }
        styleMenuBar();
        if (findDialog != null) {
            findDialog.applyTheme(newTheme);
        }
        updateActions();
        repaint();
    }

    private void adjustFontSize(int delta) {
        int next = clamp(settings.getEditorFontSize() + delta, 11, 36);
        if (next == settings.getEditorFontSize()) {
            return;
        }
        settings.setEditorFontSize(next);
        for (EditorTab tab : tabs) {
            tab.getEditor().setEditorFontSize(next);
        }
        setStatus(I18n.f("status.fontSize", next), StatusBar.Tone.INFO);
    }

    private void resetFontSize() {
        settings.setEditorFontSize(15);
        for (EditorTab tab : tabs) {
            tab.getEditor().setEditorFontSize(15);
        }
        setStatus(I18n.t("status.fontReset"), StatusBar.Tone.INFO);
    }

    // ==================================================================
    // 面板显示与分隔条
    // ==================================================================

    private void restoreDividersOnce() {
        if (dividersRestored) {
            return;
        }
        if (!isShowing()) {
            SwingUtilities.invokeLater(this::restoreDividersOnce);
            return;
        }
        dividersRestored = true;
        applyDividerState();
    }

    private void applyDividerState() {
        if (projectPanel.isVisible()) {
            int available = projectSplit.getWidth();
            int desired = clamp(lastProjectWidth, 160, Math.max(160, Math.min(520, available - 320)));
            projectSplit.setDividerLocation(desired);
        } else {
            projectSplit.setDividerLocation(0);
        }
        if (outlinePanel.isVisible()) {
            int available = editorOutlineSplit.getWidth();
            int desired = clamp(lastOutlineWidth, 140, Math.max(140, Math.min(480, available / 2)));
            editorOutlineSplit.setDividerLocation(Math.max(0, available - desired));
        } else {
            editorOutlineSplit.setDividerLocation(editorOutlineSplit.getWidth());
        }
        if (bottomPanel.isVisible()) {
            int available = mainVerticalSplit.getHeight();
            int desired = clamp(lastConsoleHeight, 110, Math.max(110, Math.min(520, available - 220)));
            mainVerticalSplit.setDividerLocation(Math.max(0, available - desired));
        } else {
            mainVerticalSplit.setDividerLocation(mainVerticalSplit.getHeight());
        }
    }

    private void toggleProjectPanel() {
        setProjectVisible(!projectPanel.isVisible());
    }

    private void setProjectVisible(boolean show) {
        if (show == projectPanel.isVisible()) {
            return;
        }
        if (!show) {
            int location = projectSplit.getDividerLocation();
            if (location > 0) {
                lastProjectWidth = location;
                settings.setProjectWidth(location);
            }
            projectPanel.setVisible(false);
            projectSplit.setDividerLocation(0);
        } else {
            projectPanel.setVisible(true);
            SwingUtilities.invokeLater(() -> {
                int available = projectSplit.getWidth();
                int desired = clamp(lastProjectWidth, 160, Math.max(160, Math.min(520, available - 320)));
                projectSplit.setDividerLocation(desired);
            });
        }
        settings.setShowProject(show);
        updateActions();
        revalidate();
        repaint();
    }

    private void toggleOutlinePanel() {
        setOutlineVisible(!outlinePanel.isVisible());
    }

    private void setOutlineVisible(boolean show) {
        if (show == outlinePanel.isVisible()) {
            return;
        }
        if (!show) {
            int width = editorOutlineSplit.getWidth() - editorOutlineSplit.getDividerLocation();
            if (width > 0) {
                lastOutlineWidth = width;
                settings.setOutlineWidth(width);
            }
            outlinePanel.setVisible(false);
            editorOutlineSplit.setDividerLocation(editorOutlineSplit.getWidth());
        } else {
            outlinePanel.setVisible(true);
            SwingUtilities.invokeLater(() -> {
                int available = editorOutlineSplit.getWidth();
                int desired = clamp(lastOutlineWidth, 140, Math.max(140, Math.min(480, available / 2)));
                editorOutlineSplit.setDividerLocation(Math.max(0, available - desired));
            });
        }
        settings.setShowOutline(show);
        updateActions();
        revalidate();
        repaint();
    }

    private void toggleConsolePanel() {
        setConsoleVisible(!bottomPanel.isVisible());
    }

    private void setConsoleVisible(boolean show) {
        if (show == bottomPanel.isVisible()) {
            return;
        }
        if (!show) {
            int height = mainVerticalSplit.getHeight() - mainVerticalSplit.getDividerLocation();
            if (height > 0) {
                lastConsoleHeight = height;
                settings.setConsoleHeight(height);
            }
            bottomPanel.setVisible(false);
            mainVerticalSplit.setDividerLocation(mainVerticalSplit.getHeight());
        } else {
            bottomPanel.setVisible(true);
            SwingUtilities.invokeLater(() -> {
                int available = mainVerticalSplit.getHeight();
                int desired = clamp(lastConsoleHeight, 110, Math.max(110, Math.min(520, available - 220)));
                mainVerticalSplit.setDividerLocation(Math.max(0, available - desired));
            });
        }
        settings.setShowConsole(show);
        updateActions();
        revalidate();
        repaint();
    }

    // ==================================================================
    // 状态栏与工具栏状态
    // ==================================================================

    private void setStatus(String text, StatusBar.Tone tone) {
        if (statusBar != null) {
            statusBar.setMessage(text, tone);
        }
    }

    private void setMenuText(JMenuItem item, String text) {
        if (item != null && !text.equals(item.getText())) {
            item.setText(text);
        }
    }

    private void updateWindowTitle() {
        if (currentTab == null) {
            setTitle(I18n.t("app.title"));
        } else {
            setTitle((currentTab.isDirty() ? "● " : "") + currentTab.getTitle() + " - " + I18n.t("app.title"));
        }
    }

    private void updateActions() {
        if (saveMenuItem == null) {
            return;
        }
        EditorTab tab = currentTab;
        boolean hasTab = tab != null;
        CodeEditor editor = hasTab ? tab.getEditor() : null;
        boolean hasSelection = editor != null
                && editor.getTextPane().getSelectionStart() != editor.getTextPane().getSelectionEnd();
        boolean hasJavaTab = hasTab && tab.isJavaFile();
        boolean canSave = hasTab && (tab.isDirty() || tab.isUntitled());
        boolean anyUnsaved = false;
        for (EditorTab item : tabs) {
            if (item.isDirty() || item.isUntitled()) {
                anyUnsaved = true;
                break;
            }
        }
        saveMenuItem.setEnabled(canSave);
        saveAsMenuItem.setEnabled(hasTab);
        saveAllMenuItem.setEnabled(anyUnsaved);
        closeMenuItem.setEnabled(hasTab);
        closeAllMenuItem.setEnabled(!tabs.isEmpty());
        if (toolbarSave != null) {
            toolbarSave.setEnabled(canSave);
        }
        if (toolbarUndo != null) {
            toolbarUndo.setEnabled(hasTab && editor.canUndo());
            toolbarRedo.setEnabled(hasTab && editor.canRedo());
            toolbarFind.setEnabled(hasTab);
            toolbarCompile.setEnabled(hasJavaTab && !building && !running);
            toolbarRun.setEnabled(hasJavaTab && !building && !running);
            toolbarStop.setEnabled(running);
        }
        undoMenuItem.setEnabled(hasTab && editor.canUndo());
        redoMenuItem.setEnabled(hasTab && editor.canRedo());
        cutMenuItem.setEnabled(hasTab && hasSelection);
        copyMenuItem.setEnabled(hasTab && hasSelection);
        pasteMenuItem.setEnabled(hasTab);
        selectAllMenuItem.setEnabled(hasTab);
        findMenuItem.setEnabled(hasTab);
        replaceMenuItem.setEnabled(hasTab);
        gotoMenuItem.setEnabled(hasTab);
        commentMenuItem.setEnabled(hasTab);
        completeMenuItem.setEnabled(hasJavaTab);
        duplicateLineMenuItem.setEnabled(hasTab);
        compileMenuItem.setEnabled(hasJavaTab && !building && !running);
        runMenuItem.setEnabled(hasJavaTab && !building && !running);
        stopMenuItem.setEnabled(running);
        cleanMenuItem.setEnabled(!building && !running
                && (projectPanel.getProjectRoot() != null || (hasJavaTab && tab.getPath() != null)));
        encodingMenu.setEnabled(hasTab);
        separatorMenu.setEnabled(hasTab);
        copyFilePathMenuItem.setEnabled(hasTab && tab.getPath() != null);
        revealFileMenuItem.setEnabled(hasTab && tab.getPath() != null);
        nextTabMenuItem.setEnabled(tabs.size() > 1);
        prevTabMenuItem.setEnabled(tabs.size() > 1);

        setMenuText(showProjectMenuItem, (projectPanel.isVisible() ? "✓ " : "　 ") + I18n.t("menu.view.showProject"));
        setMenuText(showOutlineMenuItem, (outlinePanel.isVisible() ? "✓ " : "　 ") + I18n.t("menu.view.showOutline"));
        setMenuText(showConsoleMenuItem, (bottomPanel.isVisible() ? "✓ " : "　 ") + I18n.t("menu.view.showConsole"));
        setMenuText(showAllFilesMenuItem, (settings.isShowAllFiles() ? "✓ " : "　 ") + I18n.t("menu.view.showAllFiles"));
        setMenuText(darkThemeMenuItem, (theme.dark ? "✓ " : "　 ") + I18n.t("menu.view.darkTheme"));
        setMenuText(languageZhItem, (I18n.getLanguage() == I18n.Language.ZH ? "● " : "○ ")
                + I18n.t("language.zh"));
        setMenuText(languageEnItem, (I18n.getLanguage() == I18n.Language.EN ? "● " : "○ ")
                + I18n.t("language.en"));
        toolbarToggleProject.setSelected(projectPanel.isVisible());
        toolbarToggleOutline.setSelected(outlinePanel.isVisible());
        toolbarToggleConsole.setSelected(bottomPanel.isVisible());

        for (int i = 0; i < ENCODINGS.size() && i < encodingMenuItems.size(); i++) {
            EncodingChoice choice = ENCODINGS.get(i);
            boolean selected = hasTab && choice.charset().equals(tab.getCharset());
            setMenuText(encodingMenuItems.get(i), (selected ? "● " : "○ ") + I18n.t(choice.labelKey()));
        }
        for (int i = 0; i < LINE_SEPARATORS.size() && i < separatorMenuItems.size(); i++) {
            SeparatorChoice choice = LINE_SEPARATORS.get(i);
            boolean selected = hasTab && Objects.equals(choice.value(), tab.getLineSeparator());
            setMenuText(separatorMenuItems.get(i), (selected ? "● " : "○ ") + I18n.t(choice.labelKey()));
        }
    }

    private void sendProgramInput(String text) {
        Runner runner = currentRunner;
        if (runner == null || !running) {
            throw new IllegalStateException(I18n.t("runner.noProgram"));
        }
        try {
            runner.sendInput(text);
            bottomPanel.appendOutput(text + "\n", BottomPanel.OutputKind.INPUT);
        } catch (IOException e) {
            throw new RuntimeException(friendlyMessage(e), e);
        }
    }

    private Runnable safe(Runnable action) {
        return () -> {
            try {
                action.run();
            } catch (RuntimeException e) {
                AppLog.error("UI action failed", e);
                showError(I18n.f("dialog.actionFailed", friendlyMessage(e)));
            }
        };
    }

    private static String friendlyMessage(Throwable throwable) {
        if (throwable == null) {
            return I18n.t("dialog.unknownError");
        }
        String message = throwable.getMessage();
        if (message == null || message.isBlank()) {
            return throwable.getClass().getSimpleName();
        }
        return message;
    }

    // ==================================================================
    // 标签页与编辑器状态
    // ==================================================================

    private EditorTab activeTab() {
        if (tabbedPane == null) {
            return null;
        }
        Component selected = tabbedPane.getSelectedComponent();
        if (selected == null) {
            return null;
        }
        for (EditorTab tab : tabs) {
            if (tab.getEditor() == selected) {
                return tab;
            }
        }
        return null;
    }

    private CodeEditor.Listener editorListener(EditorTab tab) {
        return new CodeEditor.Listener() {
            @Override
            public void onEditorChanged(CodeEditor editor) {
                handleEditorChanged(tab);
            }

            @Override
            public void onCaretChanged(CodeEditor editor, int line, int column) {
                if (tab == currentTab) {
                    statusBar.setPosition(line, column);
                }
            }
        };
    }

    private void handleEditorChanged(EditorTab tab) {
        tab.refresh();
        if (tab.getPath() != null) {
            diagnosticMarkers.remove(tab.getPath());
        }
        if (tab == currentTab) {
            outlineTimer.restart();
            updateWindowTitle();
        }
        updateActions();
    }

    private void activeTabChanged() {
        if (tabbedPane == null) {
            return;
        }
        EditorTab active = activeTab();
        currentTab = active;
        for (EditorTab tab : tabs) {
            tab.setSelected(tab == active);
        }
        if (centerCardsLayout != null) {
            centerCardsLayout.show(centerCards, tabs.isEmpty() ? "welcome" : "editor");
        }
        if (findDialog != null) {
            findDialog.setTarget(active == null ? null : active.getEditor());
        }
        if (active != null) {
            statusBar.setDocumentInfo(true, active.getCharset().name(),
                    FileSupport.lineSeparatorName(active.getLineSeparator()), active.isJavaFile());
            statusBar.setPosition(active.getEditor().getCaretLine(), active.getEditor().getCaretColumn());
            if (!building && !running) {
                setStatus(I18n.t("status.ready"), StatusBar.Tone.READY);
            }
        } else {
            statusBar.setDocumentInfo(false, "", "", false);
            if (!building && !running) {
                setStatus(I18n.t("status.ready"), StatusBar.Tone.READY);
            }
        }
        updateOutlineNow();
        updateWindowTitle();
        updateActions();
    }

    private void selectTab(EditorTab tab) {
        if (tab == null || !tabs.contains(tab)) {
            return;
        }
        tabbedPane.setSelectedComponent(tab.getEditor());
        if (currentTab != tab) {
            activeTabChanged();
        }
        SwingUtilities.invokeLater(() -> tab.getEditor().focusEditor());
    }

    private void addTab(EditorTab tab) {
        tabs.add(tab);
        tabbedPane.addTab(tab.getTitle(), tab.getEditor());
        int index = tabs.indexOf(tab);
        tabbedPane.setTabComponentAt(index, tab.getHeader());
        tabbedPane.setSelectedIndex(index);
        if (currentTab != tab) {
            activeTabChanged();
        }
        tab.refresh();
        updateActions();
        SwingUtilities.invokeLater(() -> tab.getEditor().focusEditor());
    }

    private void selectRelativeTab(int delta) {
        if (tabs.size() < 2) {
            return;
        }
        int index = tabbedPane.getSelectedIndex();
        int count = tabbedPane.getTabCount();
        if (count == 0) {
            return;
        }
        int next = (index + delta + count) % count;
        tabbedPane.setSelectedIndex(next);
        EditorTab active = activeTab();
        if (active != null) {
            SwingUtilities.invokeLater(() -> active.getEditor().focusEditor());
        }
    }

    private void closeCurrentTab() {
        if (currentTab != null) {
            closeTab(currentTab);
        }
    }

    private void closeTab(EditorTab tab) {
        if (tab == null) {
            return;
        }
        if (!confirmCloseTab(tab)) {
            return;
        }
        removeTab(tab, true);
    }

    private void closeAllTabs() {
        for (EditorTab tab : new ArrayList<>(tabs)) {
            if (!confirmCloseTab(tab)) {
                return;
            }
            boolean wasActive = tab == currentTab;
            removeTab(tab, wasActive);
        }
    }

    private boolean confirmCloseTab(EditorTab tab) {
        if (!tab.isDirty() && !tab.isUntitled()) {
            return true;
        }
        Object[] options = {I18n.t("dialog.saveOption"), I18n.t("dialog.dontSaveOption"),
                I18n.t("dialog.cancelOption")};
        String message = tab.isUntitled() && !tab.isDirty()
                ? I18n.f("dialog.unsavedNewMessage", tab.getTitle())
                : I18n.f("dialog.saveChangesMessage", tab.getTitle());
        int choice = JOptionPane.showOptionDialog(this, message, I18n.t("dialog.saveChangesTitle"),
                JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (choice == 0) {
            return saveTab(tab);
        }
        return choice == 1;
    }

    private void removeTab(EditorTab tab, boolean focusAfter) {
        int index = tabs.indexOf(tab);
        if (index < 0) {
            return;
        }
        boolean wasActive = tab == currentTab;
        tab.getEditor().closeCompletion();
        tabs.remove(index);
        tabbedPane.removeTabAt(index);
        if (tabs.isEmpty()) {
            currentTab = null;
            centerCardsLayout.show(centerCards, "welcome");
            if (findDialog != null) {
                findDialog.setTarget(null);
            }
            statusBar.setDocumentInfo(false, "", "", false);
            updateOutlineNow();
            updateWindowTitle();
            updateActions();
            if (!building && !running) {
                setStatus(I18n.t("status.ready"), StatusBar.Tone.READY);
            }
        } else {
            if (wasActive || currentTab == null) {
                activeTabChanged();
                if (focusAfter) {
                    EditorTab active = activeTab();
                    if (active != null) {
                        SwingUtilities.invokeLater(() -> active.getEditor().focusEditor());
                    }
                }
            } else {
                updateWindowTitle();
                updateActions();
            }
        }
    }

    private void updateOutlineNow() {
        if (outlinePanel == null) {
            return;
        }
        EditorTab tab = currentTab;
        if (tab == null) {
            outlinePanel.setItems(Collections.emptyList(), true, false);
            return;
        }
        if (!tab.isJavaFile()) {
            outlinePanel.setItems(Collections.emptyList(), false, true);
            return;
        }
        outlinePanel.setItems(JavaLanguage.outline(tab.getEditor().getText()), true, true);
    }

    private void outlineItemSelected(OutlineItem item) {
        EditorTab tab = currentTab;
        if (tab == null || item == null) {
            return;
        }
        tab.getEditor().gotoLine(item.line());
        tab.getEditor().focusEditor();
    }

    private void withActiveEditor(java.util.function.Consumer<CodeEditor> action) {
        if (currentTab != null) {
            action.accept(currentTab.getEditor());
        }
    }

    private void cutActive() {
        withActiveEditor(editor -> editor.getTextPane().cut());
    }

    private void copyActive() {
        withActiveEditor(editor -> editor.getTextPane().copy());
    }

    private void pasteActive() {
        withActiveEditor(editor -> editor.getTextPane().paste());
    }

    private void selectAllActive() {
        withActiveEditor(editor -> editor.getTextPane().selectAll());
    }

    // ==================================================================
    // 打开文件与文件夹
    // ==================================================================

    private boolean openFile(Path rawPath) {
        if (rawPath == null) {
            return false;
        }
        Path path = rawPath.toAbsolutePath().normalize();
        if (Files.isDirectory(path)) {
            openFolder(path, true);
            return false;
        }
        if (!Files.exists(path)) {
            showError(I18n.f("dialog.fileMissing", path));
            settings.removeRecent(path);
            refreshRecentUi();
            return false;
        }
        for (EditorTab tab : tabs) {
            if (path.equals(tab.getPath())) {
                selectTab(tab);
                return true;
            }
        }
        FileSupport.ReadResult read;
        try {
            read = FileSupport.read(path);
        } catch (IOException e) {
            showError(I18n.f("dialog.openFailed", FileSupport.fileName(path), friendlyMessage(e)));
            return false;
        }
        boolean javaFile = FileSupport.isJavaFile(path);
        CodeEditor editor = new CodeEditor(theme, settings.getEditorFontSize());
        editor.setJavaFile(javaFile);
        editor.setText(read.text());
        editor.setZoomRequestHandler(this::adjustFontSize);
        EditorTab[] holder = new EditorTab[1];
        EditorTab tab = new EditorTab(theme, editor, path, read.charset(), read.lineSeparator(), read.bom(),
                FileSupport.fileName(path), javaFile,
                () -> closeTab(holder[0]), () -> selectTab(holder[0]));
        holder[0] = tab;
        editor.setListener(editorListener(tab));
        if (projectPanel.getProjectRoot() == null && path.getParent() != null) {
            projectPanel.setProject(path.getParent());
            settings.setLastFolder(path.getParent().toString());
        }
        applyDiagnosticMarkersToTab(tab);
        addTab(tab);
        projectPanel.reveal(path);
        settings.addRecent(path);
        refreshRecentUi();
        setStatus(I18n.f("status.opened", FileSupport.fileName(path)), StatusBar.Tone.INFO);
        return true;
    }

    @Override
    public void openFileFromTree(Path file) {
        openFile(file);
    }

    public void openFileDialog() {
        JFileChooser chooser = Ui.fileChooser(theme, initialChooserDirectory(), I18n.t("dialog.openFileTitle"));
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setMultiSelectionEnabled(true);
        chooser.addChoosableFileFilter(new JavaFileFilter());
        chooser.addChoosableFileFilter(new TextFileFilter());
        chooser.addChoosableFileFilter(new AllFileFilter());
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new JavaFileFilter());
        int result = chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }
        rememberDirectory(chooser.getCurrentDirectory());
        File[] files = chooser.getSelectedFiles();
        if (files == null || files.length == 0) {
            File selected = chooser.getSelectedFile();
            if (selected != null) {
                files = new File[]{selected};
            }
        }
        if (files == null) {
            return;
        }
        int opened = 0;
        for (File file : files) {
            if (file.isDirectory()) {
                openFolder(file.toPath(), true);
            } else if (openFile(file.toPath())) {
                opened++;
            }
        }
        if (opened > 1) {
            setStatus(I18n.f("status.openedFiles", opened), StatusBar.Tone.INFO);
        }
    }

    @Override
    public void openFolderDialog() {
        JFileChooser chooser = Ui.fileChooser(theme, initialChooserDirectory(), I18n.t("dialog.openFolderTitle"));
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        chooser.setMultiSelectionEnabled(false);
        int result = chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File selected = chooser.getSelectedFile();
        if (selected == null) {
            return;
        }
        rememberDirectory(selected.getParentFile() != null ? selected.getParentFile() : selected);
        openFolder(selected.toPath(), true);
    }

    private boolean openFolder(Path rawFolder, boolean addToRecent) {
        if (rawFolder == null) {
            return false;
        }
        Path folder = rawFolder.toAbsolutePath().normalize();
        if (!Files.isDirectory(folder)) {
            showError(I18n.f("dialog.folderMissing", folder));
            return false;
        }
        if (!projectPanel.setProject(folder)) {
            showError(I18n.f("dialog.openFolderFailed", folder));
            return false;
        }
        settings.setLastFolder(folder.toString());
        settings.setLastDirectory(folder.toString());
        if (addToRecent) {
            settings.addRecent(folder);
            refreshRecentUi();
        }
        setStatus(I18n.f("status.openedFolder", folder.getFileName()), StatusBar.Tone.INFO);
        updateActions();
        return true;
    }

    @Override
    public void refreshProject() {
        if (projectPanel.getProjectRoot() == null) {
            return;
        }
        projectPanel.refresh();
        setStatus(I18n.t("status.projectRefreshed"), StatusBar.Tone.INFO);
        updateActions();
    }

    @Override
    public void openSampleProject() {
        try {
            Path folder = SampleProject.ensureExtracted();
            openFolder(folder, true);
            Path first = folder.resolve(SampleProject.firstSampleFileName());
            if (Files.isRegularFile(first)) {
                openFile(first);
            }
        } catch (IOException e) {
            showError(I18n.f("dialog.sampleFailed", friendlyMessage(e)));
        }
    }

    @Override
    public void toggleShowAllFiles() {
        settings.setShowAllFiles(!settings.isShowAllFiles());
        if (projectPanel.getProjectRoot() != null) {
            projectPanel.refresh();
        }
        setStatus(I18n.t(settings.isShowAllFiles() ? "status.showAllFilesOn" : "status.showAllFilesOff"),
                StatusBar.Tone.INFO);
        updateActions();
    }

    @Override
    public boolean isShowAllFiles() {
        return settings.isShowAllFiles();
    }

    @Override
    public void openRecentPath(Path path) {
        if (path == null) {
            return;
        }
        Path normalized = path.toAbsolutePath().normalize();
        if (!Files.exists(normalized)) {
            showError(I18n.f("dialog.recentMissing", normalized));
            settings.removeRecent(normalized);
            refreshRecentUi();
            return;
        }
        if (Files.isDirectory(normalized)) {
            openFolder(normalized, true);
        } else {
            openFile(normalized);
        }
    }

    @Override
    public void clearRecentHistory() {
        settings.clearRecent();
        refreshRecentUi();
        setStatus(I18n.t("status.recentCleared"), StatusBar.Tone.INFO);
    }

    private void updateRecentUi() {
        if (welcomePanel != null) {
            welcomePanel.setRecentFiles(settings.getRecentFiles());
        }
        refreshRecentMenu();
    }

    private void refreshRecentUi() {
        updateRecentUi();
    }

    private File initialChooserDirectory() {
        String last = settings.getLastDirectory();
        if (last != null && !last.isBlank()) {
            try {
                Path path = Path.of(last);
                if (Files.isDirectory(path)) {
                    return path.toFile();
                }
                if (Files.isRegularFile(path) && path.getParent() != null) {
                    return path.getParent().toFile();
                }
            } catch (Exception ignored) {
            }
        }
        Path project = projectPanel == null ? null : projectPanel.getProjectRoot();
        if (project != null && Files.isDirectory(project)) {
            return project.toFile();
        }
        return new File(System.getProperty("user.home"));
    }

    private void rememberDirectory(File directory) {
        if (directory == null) {
            return;
        }
        File dir = directory.isDirectory() ? directory : directory.getParentFile();
        if (dir != null) {
            settings.setLastDirectory(dir.getAbsolutePath());
        }
    }

    // ==================================================================
    // 新建、保存、另存为
    // ==================================================================

    @Override
    public void newUntitledJava() {
        String title = nextUntitledTitle();
        String className = FileSupport.baseName(title);
        CodeEditor editor = new CodeEditor(theme, settings.getEditorFontSize());
        editor.setJavaFile(true);
        editor.setText(JavaLanguage.untitledJavaSource(className));
        editor.setZoomRequestHandler(this::adjustFontSize);
        EditorTab[] holder = new EditorTab[1];
        EditorTab tab = new EditorTab(theme, editor, null, StandardCharsets.UTF_8, System.lineSeparator(), false,
                title, true, () -> closeTab(holder[0]), () -> selectTab(holder[0]));
        holder[0] = tab;
        editor.setListener(editorListener(tab));
        editor.markDirty();
        tab.refresh();
        addTab(tab);
        setStatus(I18n.f("status.untitledCreated", title), StatusBar.Tone.INFO);
    }

    private String nextUntitledTitle() {
        for (int n = 1; ; n++) {
            String base = I18n.t("editor.tab.untitledBase") + (n == 1 ? "" : n);
            String title = base + ".java";
            boolean used = false;
            for (EditorTab tab : tabs) {
                if (title.equals(tab.getTitle())) {
                    used = true;
                    break;
                }
            }
            if (!used) {
                return title;
            }
        }
    }

    private boolean saveCurrent() {
        return currentTab != null && saveTab(currentTab);
    }

    private void saveCurrentAs() {
        if (currentTab != null) {
            saveTabAs(currentTab);
        }
    }

    private boolean saveAll() {
        for (EditorTab tab : new ArrayList<>(tabs)) {
            if (tab.isDirty() || tab.isUntitled()) {
                if (!saveTab(tab)) {
                    return false;
                }
            }
        }
        setStatus(I18n.t("status.savedAll"), StatusBar.Tone.SUCCESS);
        return true;
    }

    private boolean saveTab(EditorTab tab) {
        if (tab == null) {
            return false;
        }
        if (tab.getPath() == null) {
            return saveTabAs(tab);
        }
        try {
            FileSupport.write(tab.getPath(), tab.getEditor().getText(), tab.getCharset(),
                    tab.getLineSeparator(), tab.isBom());
        } catch (IOException e) {
            setStatus(I18n.f("status.saveFailed", tab.getTitle()), StatusBar.Tone.ERROR);
            showError(I18n.f("dialog.saveFailed", tab.getTitle(), friendlyMessage(e)));
            return false;
        }
        finishSave(tab, tab.getPath());
        return true;
    }

    private void finishSave(EditorTab tab, Path path) {
        tab.getEditor().markClean();
        tab.refresh();
        if (tab == currentTab) {
            statusBar.setDocumentInfo(true, tab.getCharset().name(),
                    FileSupport.lineSeparatorName(tab.getLineSeparator()), tab.isJavaFile());
            statusBar.setPosition(tab.getEditor().getCaretLine(), tab.getEditor().getCaretColumn());
        }
        settings.addRecent(path);
        refreshRecentUi();
        updateWindowTitle();
        updateActions();
        if (tab == currentTab) {
            updateOutlineNow();
        }
        setStatus(I18n.f("status.saved", tab.getTitle()), StatusBar.Tone.SUCCESS);
    }

    private boolean saveTabAs(EditorTab tab) {
        Path target = chooseSavePath(tab);
        if (target == null) {
            return false;
        }
        boolean newJava = FileSupport.isJavaFile(target);
        if (tab.isJavaFile() && !newJava) {
            if (!confirm(I18n.t("dialog.saveAsTitle"), I18n.t("dialog.saveAsNotJava"))) {
                return false;
            }
        }
        if (tab.isUntitled() && tab.isJavaFile() && newJava) {
            String oldClassName = FileSupport.baseName(tab.getTitle());
            String newClassName = FileSupport.baseName(target);
            if (!FileSupport.isValidJavaIdentifier(newClassName)) {
                if (!confirm(I18n.t("dialog.fileNameTitle"),
                        I18n.f("dialog.saveAsClassNameWarning", newClassName))) {
                    return false;
                }
            } else if (!oldClassName.equals(newClassName)) {
                Pattern pattern = Pattern.compile("(?m)(\\bpublic\\s+class\\s+)("
                        + Pattern.quote(oldClassName) + ")(?=\\s|\\{|$)");
                Matcher matcher = pattern.matcher(tab.getEditor().getText());
                if (matcher.find()) {
                    tab.getEditor().replaceRange(matcher.start(2), matcher.end(2), newClassName);
                }
            }
        }
        Path targetFolder = target.getParent();
        try {
            FileSupport.write(target, tab.getEditor().getText(), tab.getCharset(),
                    tab.getLineSeparator(), tab.isBom());
        } catch (IOException e) {
            setStatus(I18n.f("status.saveFailed", tab.getTitle()), StatusBar.Tone.ERROR);
            showError(I18n.f("dialog.saveFailed", FileSupport.fileName(target), friendlyMessage(e)));
            return false;
        }
        tab.setPath(target);
        tab.setTitle(FileSupport.fileName(target));
        if (tab.isJavaFile() != newJava) {
            tab.setJavaFile(newJava);
        }
        if (targetFolder != null) {
            settings.setLastDirectory(targetFolder.toString());
        }
        Path project = projectPanel.getProjectRoot();
        if (project == null) {
            if (targetFolder != null) {
                projectPanel.setProject(targetFolder);
                settings.setLastFolder(targetFolder.toString());
            }
        } else if (target.startsWith(project)) {
            projectPanel.refresh();
        }
        if (projectPanel.getProjectRoot() != null && target.startsWith(projectPanel.getProjectRoot())) {
            projectPanel.reveal(target);
        }
        finishSave(tab, target);
        return true;
    }

    private Path chooseSavePath(EditorTab tab) {
        JFileChooser chooser = Ui.fileChooser(theme, initialChooserDirectory(), I18n.t("dialog.saveAsTitle"));
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setMultiSelectionEnabled(false);
        JavaFileFilter javaFilter = new JavaFileFilter();
        AllFileFilter allFilter = new AllFileFilter();
        chooser.addChoosableFileFilter(javaFilter);
        chooser.addChoosableFileFilter(allFilter);
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(tab.isJavaFile() ? javaFilter : allFilter);
        File startFile = tab.getPath() != null
                ? tab.getPath().toFile()
                : new File(initialChooserDirectory(), tab.getTitle());
        chooser.setSelectedFile(startFile);
        int result = chooser.showSaveDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        rememberDirectory(chooser.getCurrentDirectory());
        File selected = chooser.getSelectedFile();
        if (selected == null) {
            return null;
        }
        Path target = selected.toPath().toAbsolutePath().normalize();
        boolean javaFilterSelected = chooser.getFileFilter() instanceof JavaFileFilter;
        String name = target.getFileName() == null ? "" : target.getFileName().toString();
        if (!name.contains(".") && (tab.isJavaFile() || javaFilterSelected)) {
            target = target.resolveSibling(name + ".java");
        }
        if (Files.isDirectory(target)) {
            showError(I18n.t("dialog.saveAsCannotFolder"));
            return null;
        }
        if (Files.exists(target) && (tab.getPath() == null || !target.equals(tab.getPath()))) {
            if (!confirm(I18n.t("dialog.overwriteTitle"), I18n.f("dialog.overwriteMessage", target))) {
                return null;
            }
        }
        return target;
    }

    // ==================================================================
    // 项目管理：新建、重命名、删除、定位
    // ==================================================================

    @Override
    public void createJavaClassIn(Path folder) {
        if (folder == null || !Files.isDirectory(folder)) {
            showError(I18n.t("dialog.targetMissing"));
            return;
        }
        Path normalizedFolder = folder.toAbsolutePath().normalize();
        String defaultPackage = packageForFolder(normalizedFolder);
        JTextField classField = new JTextField(22);
        JTextField packageField = new JTextField(22);
        packageField.setText(defaultPackage);
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.gridx = 0;
        gbc.gridy = 0;
        panel.add(new JLabel(I18n.t("dialog.class.name")), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1;
        panel.add(classField, gbc);
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0;
        panel.add(new JLabel(I18n.t("dialog.class.package")), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1;
        panel.add(packageField, gbc);
        JLabel hint = new JLabel("<html><span style='font-size:11px'>" + I18n.t("dialog.class.hint") + "</span></html>");
        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panel.add(hint, gbc);
        while (true) {
            int result = JOptionPane.showConfirmDialog(this, panel, I18n.t("dialog.classTitle"),
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (result != JOptionPane.OK_OPTION) {
                return;
            }
            String className = classField.getText().trim();
            String packageName = packageField.getText().trim();
            if (className.isEmpty()) {
                showError(I18n.t("dialog.class.nameEmpty"));
                continue;
            }
            if (!FileSupport.isValidJavaIdentifier(className) || JavaLanguage.KEYWORDS.contains(className)) {
                showError(I18n.t("dialog.class.nameInvalid"));
                continue;
            }
            if (!JavaLanguage.isValidPackageName(packageName)) {
                showError(I18n.t("dialog.class.packageInvalid"));
                continue;
            }
            Path file = normalizedFolder.resolve(className + ".java");
            if (Files.exists(file)) {
                showError(I18n.f("dialog.class.exists", className));
                continue;
            }
            try {
                FileSupport.write(file, JavaLanguage.classSource(packageName, className),
                        StandardCharsets.UTF_8, System.lineSeparator(), false);
            } catch (IOException e) {
                showError(I18n.f("dialog.class.createFailed", friendlyMessage(e)));
                return;
            }
            projectPanel.refresh();
            projectPanel.reveal(file);
            openFile(file);
            setStatus(I18n.f("status.createdClass", className), StatusBar.Tone.SUCCESS);
            return;
        }
    }

    private String packageForFolder(Path folder) {
        Path root = projectPanel.getProjectRoot();
        if (root == null || folder.equals(root) || !folder.startsWith(root)) {
            return "";
        }
        Path relative = root.relativize(folder);
        List<String> parts = new ArrayList<>();
        for (Path part : relative) {
            String name = part.toString();
            if (!FileSupport.isValidJavaIdentifier(name) || JavaLanguage.KEYWORDS.contains(name)) {
                return "";
            }
            parts.add(name);
        }
        return String.join(".", parts);
    }

    @Override
    public void createFileIn(Path folder) {
        if (folder == null || !Files.isDirectory(folder)) {
            showError(I18n.t("dialog.targetMissing"));
            return;
        }
        Path normalizedFolder = folder.toAbsolutePath().normalize();
        while (true) {
            String input = JOptionPane.showInputDialog(this, I18n.t("dialog.filePrompt"),
                    I18n.t("dialog.fileTitle"), JOptionPane.PLAIN_MESSAGE);
            if (input == null) {
                return;
            }
            String name = input.trim();
            if (!name.contains(".")) {
                name += ".txt";
            }
            String error = validateFileName(name);
            if (error != null) {
                showError(error);
                continue;
            }
            if (name.toLowerCase(Locale.ROOT).endsWith(".java")) {
                showError(I18n.t("dialog.fileIsJava"));
                continue;
            }
            if (!FileSupport.isSupportedTextFile(Path.of(name))) {
                showError(I18n.t("dialog.fileUnsupported"));
                continue;
            }
            Path file = normalizedFolder.resolve(name);
            if (Files.exists(file)) {
                showError(I18n.f("dialog.fileExists", name));
                continue;
            }
            try {
                FileSupport.write(file, "", StandardCharsets.UTF_8, System.lineSeparator(), false);
            } catch (IOException e) {
                showError(I18n.f("dialog.fileCreateFailed", friendlyMessage(e)));
                return;
            }
            projectPanel.refresh();
            projectPanel.reveal(file);
            openFile(file);
            setStatus(I18n.f("status.createdFile", name), StatusBar.Tone.SUCCESS);
            return;
        }
    }

    @Override
    public void createDirectoryIn(Path folder) {
        if (folder == null || !Files.isDirectory(folder)) {
            showError(I18n.t("dialog.targetMissing"));
            return;
        }
        Path normalizedFolder = folder.toAbsolutePath().normalize();
        while (true) {
            String input = JOptionPane.showInputDialog(this, I18n.t("dialog.folderPrompt"),
                    I18n.t("dialog.folderTitle"), JOptionPane.PLAIN_MESSAGE);
            if (input == null) {
                return;
            }
            String name = input.trim();
            String error = validateFileName(name);
            if (error != null) {
                showError(error);
                continue;
            }
            Path directory = normalizedFolder.resolve(name);
            if (Files.exists(directory)) {
                showError(I18n.f("dialog.folderExists", name));
                continue;
            }
            try {
                Files.createDirectory(directory);
            } catch (IOException e) {
                showError(I18n.f("dialog.folderCreateFailed", friendlyMessage(e)));
                return;
            }
            projectPanel.refresh();
            projectPanel.reveal(directory);
            setStatus(I18n.f("status.createdFolder", name), StatusBar.Tone.SUCCESS);
            return;
        }
    }

    private static String validateFileName(String name) {
        if (name == null || name.isBlank()) {
            return I18n.t("dialog.fileName.empty");
        }
        name = name.trim();
        if (name.equals(".") || name.equals("..")) {
            return I18n.t("dialog.fileName.dots");
        }
        if (name.matches(".*[\\\\/:*?\"<>|].*")) {
            return I18n.t("dialog.fileName.invalidChars");
        }
        if (name.endsWith(".") || name.endsWith(" ")) {
            return I18n.t("dialog.fileName.trailing");
        }
        String base = name.contains(".") ? name.substring(0, name.indexOf('.')) : name;
        if (base.matches("(?i)CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]")) {
            return I18n.t("dialog.fileName.reserved");
        }
        return null;
    }

    @Override
    public void renamePath(Path rawPath) {
        if (rawPath == null) {
            return;
        }
        Path path = rawPath.toAbsolutePath().normalize();
        if (!Files.exists(path)) {
            projectPanel.refresh();
            return;
        }
        Path root = projectPanel.getProjectRoot();
        if (path.equals(root)) {
            showError(I18n.t("dialog.renameRoot"));
            return;
        }
        Path target;
        while (true) {
            String input = JOptionPane.showInputDialog(this,
                    I18n.f("dialog.renamePrompt", FileSupport.fileName(path)),
                    I18n.t("dialog.renameTitle"), JOptionPane.PLAIN_MESSAGE);
            if (input == null) {
                return;
            }
            String name = input.trim();
            String error = validateFileName(name);
            if (error != null) {
                showError(error);
                continue;
            }
            if (name.equals(FileSupport.fileName(path))) {
                return;
            }
            target = path.resolveSibling(name);
            if (Files.exists(target)) {
                showError(I18n.f("dialog.renameExists", name));
                continue;
            }
            try {
                Files.move(path, target);
            } catch (IOException e) {
                showError(I18n.f("dialog.renameFailed", friendlyMessage(e)));
                return;
            }
            break;
        }
        boolean javaChanged = false;
        for (EditorTab tab : tabs) {
            Path tabPath = tab.getPath();
            if (tabPath != null && (tabPath.equals(path) || tabPath.startsWith(path))) {
                Path newTabPath = target.resolve(path.relativize(tabPath));
                tab.setPath(newTabPath);
                tab.setTitle(FileSupport.fileName(newTabPath));
                boolean nowJava = FileSupport.isJavaFile(newTabPath);
                if (nowJava != tab.isJavaFile()) {
                    tab.setJavaFile(nowJava);
                    javaChanged = true;
                }
                tab.refresh();
            }
        }
        settings.remapRecent(path, target);
        refreshRecentUi();
        projectPanel.refresh();
        projectPanel.reveal(target);
        if (currentTab != null) {
            statusBar.setDocumentInfo(true, currentTab.getCharset().name(),
                    FileSupport.lineSeparatorName(currentTab.getLineSeparator()), currentTab.isJavaFile());
        }
        if (javaChanged) {
            updateOutlineNow();
        }
        updateWindowTitle();
        updateActions();
        setStatus(I18n.f("status.renamed", FileSupport.fileName(target)), StatusBar.Tone.SUCCESS);
    }

    @Override
    public void deletePath(Path rawPath) {
        if (rawPath == null) {
            return;
        }
        Path path = rawPath.toAbsolutePath().normalize();
        if (!Files.exists(path)) {
            projectPanel.refresh();
            return;
        }
        Path root = projectPanel.getProjectRoot();
        if (path.equals(root)) {
            showError(I18n.t("dialog.deleteRoot"));
            return;
        }
        boolean directory = Files.isDirectory(path);
        boolean hasOpenDirty = false;
        for (EditorTab tab : tabs) {
            if (tab.getPath() != null && (tab.getPath().equals(path) || tab.getPath().startsWith(path))
                    && tab.isDirty()) {
                hasOpenDirty = true;
                break;
            }
        }
        String message = I18n.f("dialog.deleteMessage", FileSupport.fileName(path),
                directory ? I18n.t("dialog.deleteDir") : "",
                hasOpenDirty ? I18n.t("dialog.deleteDirty") : "");
        if (!confirm(I18n.t("dialog.deleteTitle"), message)) {
            return;
        }
        try {
            if (directory) {
                JavaCompilerService.deleteRecursively(path);
            } else {
                Files.delete(path);
            }
        } catch (IOException e) {
            showError(I18n.f("dialog.deleteFailed", friendlyMessage(e)));
            return;
        }
        for (EditorTab tab : new ArrayList<>(tabs)) {
            if (tab.getPath() != null && (tab.getPath().equals(path) || tab.getPath().startsWith(path))) {
                removeTab(tab, tab == currentTab);
            }
        }
        diagnosticMarkers.keySet().removeIf(p -> p.equals(path) || p.startsWith(path));
        settings.removeRecentUnder(path);
        refreshRecentUi();
        projectPanel.refresh();
        updateWindowTitle();
        updateActions();
        setStatus(I18n.f("status.deleted", FileSupport.fileName(path)), StatusBar.Tone.INFO);
    }

    @Override
    public void revealPath(Path path) {
        if (path == null || !Files.exists(path)) {
            showError(I18n.t("dialog.revealMissing"));
            return;
        }
        try {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (os.contains("win")) {
                if (Files.isDirectory(path)) {
                    new ProcessBuilder("explorer.exe", path.toAbsolutePath().normalize().toString()).start();
                } else {
                    new ProcessBuilder("explorer.exe", "/select,", path.toAbsolutePath().normalize().toString()).start();
                }
            } else {
                File target = Files.isDirectory(path) ? path.toFile() : path.getParent().toFile();
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().open(target);
                }
            }
        } catch (IOException e) {
            showError(I18n.f("dialog.revealFailed", friendlyMessage(e)));
        }
    }

    @Override
    public void copyPath(Path path) {
        if (path == null) {
            return;
        }
        try {
            String value = path.toAbsolutePath().normalize().toString();
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(value), null);
            setStatus(I18n.f("status.pathCopied", shortenMiddle(value, 60)), StatusBar.Tone.INFO);
        } catch (RuntimeException e) {
            showError(I18n.f("dialog.copyPathFailed", friendlyMessage(e)));
        }
    }

    private void copyCurrentFilePath() {
        if (currentTab == null) {
            return;
        }
        if (currentTab.getPath() == null) {
            showInfo(I18n.t("dialog.infoTitle"), I18n.t("dialog.noDiskPath"));
            return;
        }
        copyPath(currentTab.getPath());
    }

    private void revealCurrentFile() {
        if (currentTab == null) {
            return;
        }
        if (currentTab.getPath() == null) {
            showInfo(I18n.t("dialog.infoTitle"), I18n.t("dialog.noDiskPath"));
            return;
        }
        revealPath(currentTab.getPath());
    }

    // ==================================================================
    // 编码与换行符、查找、转到行
    // ==================================================================

    private void changeEncoding(Charset charset) {
        if (currentTab == null) {
            return;
        }
        if (charset.equals(currentTab.getCharset())) {
            updateActions();
            return;
        }
        currentTab.setCharset(charset);
        boolean bom = charset.equals(StandardCharsets.UTF_16LE) || charset.equals(StandardCharsets.UTF_16BE);
        currentTab.setBom(bom);
        currentTab.getEditor().markDirty();
        statusBar.setDocumentInfo(true, charset.name(),
                FileSupport.lineSeparatorName(currentTab.getLineSeparator()), currentTab.isJavaFile());
        setStatus(I18n.f("status.encodingSet", charset.name()), StatusBar.Tone.INFO);
        updateActions();
    }

    private void changeLineSeparator(String separator) {
        if (currentTab == null) {
            return;
        }
        if (Objects.equals(separator, currentTab.getLineSeparator())) {
            updateActions();
            return;
        }
        currentTab.setLineSeparator(separator);
        currentTab.getEditor().markDirty();
        statusBar.setDocumentInfo(true, currentTab.getCharset().name(),
                FileSupport.lineSeparatorName(separator), currentTab.isJavaFile());
        setStatus(I18n.f("status.lineSeparatorSet", FileSupport.lineSeparatorName(separator)), StatusBar.Tone.INFO);
        updateActions();
    }

    private void openFindDialog(boolean replaceMode) {
        if (currentTab == null) {
            showInfo(I18n.t("dialog.infoTitle"), I18n.t("dialog.openFileFirstShort"));
            return;
        }
        findDialog.showFor(currentTab.getEditor(), replaceMode);
    }

    private void gotoLineDialog() {
        if (currentTab == null) {
            return;
        }
        CodeEditor editor = currentTab.getEditor();
        int count = editor.getLineCount();
        String input = (String) JOptionPane.showInputDialog(this,
                I18n.f("dialog.gotoPrompt", count), I18n.t("dialog.gotoTitle"),
                JOptionPane.PLAIN_MESSAGE, null, null, Integer.toString(editor.getCaretLine()));
        if (input == null) {
            return;
        }
        try {
            int line = Integer.parseInt(input.trim());
            if (line < 1 || line > count) {
                throw new NumberFormatException();
            }
            editor.gotoLine(line);
        } catch (NumberFormatException e) {
            showError(I18n.f("dialog.gotoInvalid", count));
        }
    }

    // ==================================================================
    // 编译、运行与问题面板
    // ==================================================================

    private void startCompile(boolean thenRun) {
        if (building) {
            return;
        }
        if (running) {
            showInfo(I18n.t("dialog.infoTitle"), I18n.t("dialog.runningCompile"));
            return;
        }
        EditorTab tab = currentTab;
        if (tab == null) {
            showInfo(I18n.t("dialog.infoTitle"), I18n.t("dialog.openFileFirst"));
            return;
        }
        if (!tab.isJavaFile()) {
            showInfo(I18n.t("dialog.infoTitle"), I18n.t("dialog.notJava"));
            return;
        }
        if (thenRun && !JavaLanguage.hasMainMethod(tab.getEditor().getText())) {
            showInfo(I18n.t("dialog.noMainTitle"), I18n.t("dialog.noMainMessage"));
            return;
        }
        if (!saveTab(tab)) {
            return;
        }
        if (!tab.isJavaFile() || tab.getPath() == null) {
            showInfo(I18n.t("dialog.infoTitle"), I18n.t("dialog.notCompilable"));
            return;
        }
        Path source = tab.getPath();
        String text = tab.getEditor().getText();
        String mainClass = thenRun ? JavaLanguage.detectMainClass(source, text) : null;
        if (thenRun && mainClass == null) {
            showInfo(I18n.t("dialog.noMainTitle"), I18n.t("dialog.noRunnableMain"));
            return;
        }
        Path project = effectiveProjectFor(source);
        Charset charset = tab.getCharset();

        setConsoleVisible(true);
        bottomPanel.selectOutputTab();
        bottomPanel.clearProblems();
        clearAllDiagnosticMarkers();
        appendSection(I18n.f("console.section.compile", FileSupport.fileName(source)));
        building = true;
        setStatus(I18n.f("status.compiling", FileSupport.fileName(source)), StatusBar.Tone.RUNNING);
        updateActions();

        SwingWorker<JavaCompilerService.CompileResult, Void> worker = new SwingWorker<>() {
            @Override
            protected JavaCompilerService.CompileResult doInBackground() {
                Path buildDir = JavaCompilerService.buildDir(source, project);
                return JavaCompilerService.compile(source, project, charset, buildDir);
            }

            @Override
            protected void done() {
                JavaCompilerService.CompileResult result;
                try {
                    result = get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    result = JavaCompilerService.CompileResult.fatal(I18n.t("compiler.taskInterrupted"));
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause() != null ? e.getCause() : e;
                    result = JavaCompilerService.CompileResult.fatal(
                            I18n.f("compiler.taskFailed", friendlyMessage(cause)));
                }
                building = false;
                handleCompileResult(result, source, project, mainClass, thenRun);
            }
        };
        worker.execute();
    }

    private Path effectiveProjectFor(Path source) {
        Path root = projectPanel.getProjectRoot();
        if (source != null && root != null && source.startsWith(root)) {
            return root;
        }
        return null;
    }

    private void appendSection(String title) {
        if (!bottomPanel.endsWithNewline()) {
            bottomPanel.appendOutput("\n", BottomPanel.OutputKind.OUTPUT);
        }
        bottomPanel.appendOutput("\n────────── " + title + " ──────────\n", BottomPanel.OutputKind.SYSTEM);
    }

    private void handleCompileResult(JavaCompilerService.CompileResult result, Path source, Path project,
                                     String mainClass, boolean thenRun) {
        setDiagnosticMarkers(result.diagnostics());
        bottomPanel.setProblems(result.diagnostics());
        String elapsed = I18n.f("console.elapsed", result.elapsedMs());
        if (result.success()) {
            long warnings = result.warningCount();
            String message = warnings > 0
                    ? I18n.f("console.compileSuccessWithWarnings", elapsed, warnings)
                    : I18n.f("console.compileSuccess", elapsed);
            bottomPanel.appendOutput(message + "\n", BottomPanel.OutputKind.SUCCESS);
            if (result.otherOutput() != null && !result.otherOutput().isBlank()) {
                bottomPanel.appendOutput(result.otherOutput() + "\n", BottomPanel.OutputKind.INFO);
            }
            setStatus(warnings > 0 ? I18n.f("status.compileSuccessWarnings", warnings)
                    : I18n.t("status.compileSuccess"), StatusBar.Tone.SUCCESS);
            if (thenRun && mainClass != null) {
                startRun(source, project, result.outputDir(), mainClass);
            }
        } else {
            long errors = result.errorCount();
            long warnings = result.warningCount();
            String message = warnings > 0
                    ? I18n.f("console.compileFailedWithWarnings", errors, warnings, elapsed)
                    : I18n.f("console.compileFailed", errors, elapsed);
            bottomPanel.appendOutput(message + "\n", BottomPanel.OutputKind.ERROR);
            if (result.fatalMessage() != null && result.outputDir() == null) {
                bottomPanel.appendOutput(result.fatalMessage() + "\n", BottomPanel.OutputKind.ERROR);
            } else {
                for (JavaCompilerService.DiagnosticInfo info : result.diagnostics()) {
                    BottomPanel.OutputKind kind = switch (info.kind()) {
                        case ERROR -> BottomPanel.OutputKind.ERROR;
                        case WARNING -> BottomPanel.OutputKind.WARNING;
                        case INFO -> BottomPanel.OutputKind.INFO;
                    };
                    bottomPanel.appendOutput(JavaCompilerService.formatDiagnostic(info) + "\n", kind);
                }
            }
            bottomPanel.selectProblemsTab();
            setStatus(I18n.f("status.compileFailed", errors), StatusBar.Tone.ERROR);
        }
        updateActions();
    }

    private void setDiagnosticMarkers(List<JavaCompilerService.DiagnosticInfo> diagnostics) {
        diagnosticMarkers.clear();
        Map<Path, Set<Integer>> errors = new HashMap<>();
        Map<Path, Set<Integer>> warnings = new HashMap<>();
        if (diagnostics != null) {
            for (JavaCompilerService.DiagnosticInfo info : diagnostics) {
                if (info.file() == null || info.line() < 1) {
                    continue;
                }
                Path path = info.file().toAbsolutePath().normalize();
                if (info.kind() == JavaCompilerService.Kind.ERROR) {
                    errors.computeIfAbsent(path, key -> new HashSet<>()).add((int) info.line());
                } else if (info.kind() == JavaCompilerService.Kind.WARNING) {
                    warnings.computeIfAbsent(path, key -> new HashSet<>()).add((int) info.line());
                }
            }
        }
        Set<Path> files = new HashSet<>();
        files.addAll(errors.keySet());
        files.addAll(warnings.keySet());
        for (Path file : files) {
            Set<Integer> errorLines = errors.getOrDefault(file, Collections.emptySet());
            Set<Integer> warningLines = warnings.getOrDefault(file, Collections.emptySet());
            diagnosticMarkers.put(file, new DiagnosticLines(
                    Collections.unmodifiableSet(new HashSet<>(errorLines)),
                    Collections.unmodifiableSet(new HashSet<>(warningLines))));
        }
        applyDiagnosticMarkersToTabs();
    }

    private void applyDiagnosticMarkersToTabs() {
        for (EditorTab tab : tabs) {
            applyDiagnosticMarkersToTab(tab);
        }
    }

    private void applyDiagnosticMarkersToTab(EditorTab tab) {
        DiagnosticLines lines = tab.getPath() == null ? null : diagnosticMarkers.get(tab.getPath());
        if (lines == null) {
            tab.getEditor().setDiagnosticLines(Collections.emptySet(), Collections.emptySet());
        } else {
            tab.getEditor().setDiagnosticLines(lines.errors(), lines.warnings());
        }
    }

    private void clearAllDiagnosticMarkers() {
        diagnosticMarkers.clear();
        for (EditorTab tab : tabs) {
            tab.getEditor().setDiagnosticLines(Collections.emptySet(), Collections.emptySet());
        }
    }

    private void jumpToDiagnostic(JavaCompilerService.DiagnosticInfo info) {
        if (info == null) {
            return;
        }
        if (info.file() == null) {
            showInfo(I18n.t("dialog.infoTitle"), I18n.t("dialog.noDiagnosticFile"));
            return;
        }
        Path file = info.file().toAbsolutePath().normalize();
        if (!Files.isRegularFile(file)) {
            showError(I18n.f("dialog.diagnosticFileMissing", file));
            return;
        }
        EditorTab tab = findOpenTab(file);
        if (tab == null) {
            openFile(file);
            tab = findOpenTab(file);
        }
        if (tab == null) {
            return;
        }
        selectTab(tab);
        tab.getEditor().gotoPosition((int) Math.max(1, info.line()), (int) Math.max(1, info.column()));
        if (diagnosticMarkers.containsKey(file)) {
            applyDiagnosticMarkersToTab(tab);
        }
        bottomPanel.selectProblemsTab();
    }

    private EditorTab findOpenTab(Path file) {
        if (file == null) {
            return null;
        }
        Path normalized = file.toAbsolutePath().normalize();
        for (EditorTab tab : tabs) {
            if (normalized.equals(tab.getPath())) {
                return tab;
            }
        }
        return null;
    }

    private void startRun(Path source, Path project, Path outputDir, String mainClass) {
        if (outputDir == null) {
            bottomPanel.appendOutput(I18n.t("console.cannotRun") + "\n", BottomPanel.OutputKind.ERROR);
            setStatus(I18n.t("status.startFailed"), StatusBar.Tone.ERROR);
            return;
        }
        Path workDir = project != null ? project : source.getParent();
        List<Path> classpath = JavaCompilerService.classpath(project, outputDir);
        bottomPanel.selectOutputTab();
        appendSection(I18n.f("console.section.run", mainClass));
        Runner runner = new Runner();
        Runner.Listener listener = new Runner.Listener() {
            @Override
            public void onOutput(String text, boolean error) {
                SwingUtilities.invokeLater(() -> {
                    if (currentRunner == runner) {
                        bottomPanel.appendOutput(text, error ? BottomPanel.OutputKind.STDERR : BottomPanel.OutputKind.OUTPUT);
                    }
                });
            }

            @Override
            public void onExit(int exitCode, boolean stopped) {
                SwingUtilities.invokeLater(() -> handleRunExit(runner, exitCode, stopped));
            }

            @Override
            public void onFailure(String message) {
                SwingUtilities.invokeLater(() -> {
                    if (currentRunner == runner) {
                        bottomPanel.appendOutput("\n" + message + "\n", BottomPanel.OutputKind.ERROR);
                    }
                });
            }
        };
        currentRunner = runner;
        try {
            runner.start(mainClass, workDir, classpath, listener);
        } catch (IOException e) {
            currentRunner = null;
            bottomPanel.appendOutput(I18n.f("console.cannotStart", friendlyMessage(e)) + "\n",
                    BottomPanel.OutputKind.ERROR);
            setStatus(I18n.t("status.startFailed"), StatusBar.Tone.ERROR);
            bottomPanel.selectOutputTab();
            updateActions();
            return;
        }
        running = true;
        bottomPanel.setRunning(true);
        bottomPanel.selectOutputTab();
        setStatus(I18n.f("status.running", mainClass), StatusBar.Tone.RUNNING);
        updateActions();
    }

    private void handleRunExit(Runner runner, int exitCode, boolean stopped) {
        if (currentRunner != runner) {
            return;
        }
        currentRunner = null;
        running = false;
        bottomPanel.setRunning(false);
        if (!bottomPanel.endsWithNewline()) {
            bottomPanel.appendOutput("\n", BottomPanel.OutputKind.OUTPUT);
        }
        if (stopped) {
            bottomPanel.appendOutput(I18n.t("console.programStopped") + "\n", BottomPanel.OutputKind.WARNING);
            setStatus(I18n.t("status.programStopped"), StatusBar.Tone.INFO);
        } else if (exitCode == 0) {
            bottomPanel.appendOutput(I18n.t("console.programExitSuccess") + "\n", BottomPanel.OutputKind.SUCCESS);
            setStatus(I18n.t("status.runSuccess"), StatusBar.Tone.SUCCESS);
        } else {
            bottomPanel.appendOutput(I18n.f("console.programExitFailure", exitCode) + "\n",
                    BottomPanel.OutputKind.ERROR);
            setStatus(I18n.f("status.runFailed", exitCode), StatusBar.Tone.ERROR);
        }
        bottomPanel.selectOutputTab();
        updateActions();
        if (currentTab != null) {
            SwingUtilities.invokeLater(() -> currentTab.getEditor().focusEditor());
        }
    }

    private void stopProgram() {
        Runner runner = currentRunner;
        if (runner == null || !running) {
            return;
        }
        if (!bottomPanel.endsWithNewline()) {
            bottomPanel.appendOutput("\n", BottomPanel.OutputKind.OUTPUT);
        }
        bottomPanel.appendOutput(I18n.t("console.stopping") + "\n", BottomPanel.OutputKind.WARNING);
        setStatus(I18n.t("status.stopping"), StatusBar.Tone.INFO);
        runner.stop();
    }

    private void cleanBuild() {
        if (building || running) {
            return;
        }
        boolean cleaned = false;
        try {
            Path root = projectPanel.getProjectRoot();
            if (root != null) {
                Path build = root.resolve(BUILD_DIR_NAME);
                if (Files.exists(build)) {
                    JavaCompilerService.deleteRecursively(build);
                    cleaned = true;
                }
            }
            EditorTab tab = currentTab;
            if (tab != null && tab.isJavaFile() && tab.getPath() != null
                    && (root == null || !tab.getPath().startsWith(root))) {
                Path build = JavaCompilerService.buildDir(tab.getPath(), null);
                if (Files.exists(build)) {
                    JavaCompilerService.deleteRecursively(build);
                    cleaned = true;
                }
            }
        } catch (IOException e) {
            showError(I18n.f("dialog.cleanFailed", friendlyMessage(e)));
            return;
        }
        clearAllDiagnosticMarkers();
        bottomPanel.clearProblems();
        setStatus(I18n.t(cleaned ? "status.cleanDone" : "status.cleanNothing"),
                cleaned ? StatusBar.Tone.SUCCESS : StatusBar.Tone.INFO);
        updateActions();
    }

    // ==================================================================
    // 帮助与快捷键
    // ==================================================================

    private void showShortcuts() {
        String[][] rows = {
                {I18n.t("menu.file.newJava"), I18n.t("help.key.new")},
                {I18n.t("menu.file.openFile"), I18n.t("help.key.open")},
                {I18n.t("menu.file.openFolder"), I18n.t("help.key.openFolder")},
                {I18n.t("menu.file.save"), I18n.t("help.key.save")},
                {I18n.t("menu.file.saveAs"), I18n.t("help.key.saveAs")},
                {I18n.t("menu.file.close"), I18n.t("help.key.close")},
                {I18n.t("menu.edit.undo") + " / " + I18n.t("menu.edit.redo"), I18n.t("help.key.undoRedo")},
                {I18n.t("menu.edit.cut") + " / " + I18n.t("menu.edit.copy") + " / "
                        + I18n.t("menu.edit.paste") + " / " + I18n.t("menu.edit.selectAll"),
                        I18n.t("help.key.clipboard")},
                {I18n.t("menu.edit.find") + " / " + I18n.t("menu.edit.replace") + " / "
                        + I18n.t("menu.edit.goto"), I18n.t("help.key.find")},
                {I18n.t("menu.edit.comment"), I18n.t("help.key.comment")},
                {I18n.t("menu.edit.complete"), I18n.t("help.key.complete")},
                {I18n.t("menu.edit.duplicateLine"), I18n.t("help.key.duplicate")},
                {I18n.t("menu.build.compile"), I18n.t("help.key.compile")},
                {I18n.t("menu.build.run"), I18n.t("help.key.run")},
                {I18n.t("menu.build.stop"), I18n.t("help.key.stop")},
                {I18n.t("menu.view.zoomIn") + " / " + I18n.t("menu.view.zoomOut") + " / "
                        + I18n.t("menu.view.zoomReset"), I18n.t("help.key.zoom")},
                {I18n.t("menu.view.showProject"), I18n.t("help.key.project")},
                {I18n.t("menu.view.showOutline"), I18n.t("help.key.outline")},
                {I18n.t("menu.view.showConsole"), I18n.t("help.key.console")},
                {I18n.t("menu.view.nextTab") + " / " + I18n.t("menu.view.previousTab"), I18n.t("help.key.tabs")},
                {I18n.t("menu.help.shortcuts"), I18n.t("help.key.shortcuts")}
        };
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(theme.surface);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 10, 4, 10);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.gridx = 0;
        gbc.gridy = 0;
        JLabel actionHeader = new JLabel(I18n.t("help.shortcutsAction"));
        actionHeader.setFont(Ui.uiFont(Font.BOLD, 13));
        actionHeader.setForeground(theme.textSecondary);
        panel.add(actionHeader, gbc);
        gbc.gridx = 1;
        JLabel keyHeader = new JLabel(I18n.t("help.shortcutsKey"));
        keyHeader.setFont(Ui.uiFont(Font.BOLD, 13));
        keyHeader.setForeground(theme.textSecondary);
        panel.add(keyHeader, gbc);
        for (int i = 0; i < rows.length; i++) {
            gbc.gridy = i + 1;
            gbc.gridx = 0;
            JLabel action = new JLabel(rows[i][0]);
            action.setFont(Ui.uiFont(Font.PLAIN, 13));
            action.setForeground(theme.text);
            panel.add(action, gbc);
            gbc.gridx = 1;
            JLabel keys = new JLabel(rows[i][1]);
            keys.setFont(Ui.editorFont(Font.PLAIN, 12));
            keys.setForeground(theme.accent);
            panel.add(keys, gbc);
        }
        JScrollPane scroll = new JScrollPane(panel);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(theme.surface);
        scroll.setPreferredSize(new Dimension(560, 520));
        JOptionPane.showMessageDialog(this, scroll, I18n.t("menu.help.shortcuts"), JOptionPane.INFORMATION_MESSAGE);
    }

    private void showAbout() {
        JPanel panel = new JPanel();
        panel.setBackground(theme.surface);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        JLabel iconLabel = new JLabel(Ui.loadAppIcon(64));
        iconLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(iconLabel);
        panel.add(Box.createVerticalStrut(10));
        JLabel title = new JLabel(I18n.t("app.title"));
        title.setFont(Ui.uiFont(Font.BOLD, 20));
        title.setForeground(theme.text);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(title);
        JLabel version = new JLabel(I18n.f("app.version", AppInfo.VERSION));
        version.setFont(Ui.uiFont(Font.PLAIN, 12));
        version.setForeground(theme.textSecondary);
        version.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(version);
        panel.add(Box.createVerticalStrut(12));
        JLabel description = new JLabel(I18n.t("about.description"));
        description.setFont(Ui.uiFont(Font.PLAIN, 13));
        description.setForeground(theme.text);
        description.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(description);
        panel.add(Box.createVerticalStrut(10));
        JOptionPane.showMessageDialog(this, panel, I18n.t("dialog.aboutTitle"), JOptionPane.INFORMATION_MESSAGE);
    }

    private void openLogFolder() {
        try {
            AppLog.initialize();
            Ui.openDirectory(AppLog.directory());
        } catch (Exception e) {
            AppLog.error("Could not open log folder", e);
            showError(I18n.f("dialog.openLogsFailed", friendlyMessage(e)));
        }
    }

    private void copyDiagnostics() {
        try {
            String text = AppLog.diagnostics();
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
            setStatus(I18n.t("blocks.status.diagnosticsCopied"), StatusBar.Tone.SUCCESS);
        } catch (RuntimeException e) {
            AppLog.error("Could not copy diagnostics", e);
            showError(I18n.f("dialog.actionFailed", friendlyMessage(e)));
        }
    }

    private void showInfo(String title, String message) {
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.INFORMATION_MESSAGE);
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, I18n.t("dialog.errorTitle"), JOptionPane.ERROR_MESSAGE);
    }

    private boolean confirm(String title, String message) {
        return JOptionPane.showConfirmDialog(this, message, title, JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    // ==================================================================
    // 文件选择器与过滤器
    // ==================================================================

    private static final class JavaFileFilter extends FileFilter {
        @Override
        public boolean accept(File file) {
            return file.isDirectory() || file.getName().toLowerCase(Locale.ROOT).endsWith(".java");
        }

        @Override
        public String getDescription() {
            return I18n.t("filter.java");
        }
    }

    private static final class TextFileFilter extends FileFilter {
        @Override
        public boolean accept(File file) {
            return file.isDirectory() || FileSupport.isSupportedTextFile(file.toPath());
        }

        @Override
        public String getDescription() {
            return I18n.t("filter.text");
        }
    }

    private static final class AllFileFilter extends FileFilter {
        @Override
        public boolean accept(File file) {
            return true;
        }

        @Override
        public String getDescription() {
            return I18n.t("filter.all");
        }
    }

    // ==================================================================
    // 启动恢复、分隔条记录与退出
    // ==================================================================

    private List<TabSnapshot> captureTabSnapshots() {
        List<TabSnapshot> snapshots = new ArrayList<>();
        for (EditorTab tab : tabs) {
            CodeEditor editor = tab.getEditor();
            snapshots.add(new TabSnapshot(tab.getTitle(), tab.getPath(), tab.getCharset(),
                    tab.getLineSeparator(), tab.isBom(), tab.isJavaFile(), editor.getText(),
                    editor.isDirty(), editor.getCaretLine(), editor.getCaretColumn()));
        }
        return snapshots;
    }

    private void switchLanguage(I18n.Language target) {
        if (target == null || target == I18n.getLanguage()) {
            return;
        }
        if (building || running) {
            showInfo(I18n.t("dialog.languageBusyTitle"), I18n.t("dialog.languageBusy"));
            return;
        }
        List<TabSnapshot> snapshots = captureTabSnapshots();
        int selectedIndex = tabbedPane.getSelectedIndex();
        Path project = projectPanel.getProjectRoot();
        persistSettings();
        settings.setLanguage(target.code());
        MainFrame next = new MainFrame(settings);
        next.restoreLanguageTabs(project, snapshots, selectedIndex);
        next.setVisible(true);
        next.setStatus(I18n.t("status.languageChanged"), StatusBar.Tone.INFO);
        dispose();
    }

    private void restoreLanguageTabs(Path previousProject, List<TabSnapshot> snapshots, int selectedIndex) {
        if (previousProject != null && Files.isDirectory(previousProject)) {
            projectPanel.setProject(previousProject);
            settings.setLastFolder(previousProject.toString());
        }
        for (TabSnapshot snapshot : snapshots) {
            CodeEditor editor = new CodeEditor(theme, settings.getEditorFontSize());
            editor.setJavaFile(snapshot.javaFile());
            editor.setText(snapshot.text());
            editor.setZoomRequestHandler(this::adjustFontSize);
            EditorTab[] holder = new EditorTab[1];
            EditorTab tab = new EditorTab(theme, editor, snapshot.path(), snapshot.charset(),
                    snapshot.lineSeparator(), snapshot.bom(), snapshot.title(), snapshot.javaFile(),
                    () -> closeTab(holder[0]), () -> selectTab(holder[0]));
            holder[0] = tab;
            editor.setListener(editorListener(tab));
            if (snapshot.dirty()) {
                editor.markDirty();
            }
            tab.refresh();
            addTab(tab);
        }
        if (!snapshots.isEmpty()) {
            int target = Math.max(0, Math.min(snapshots.size() - 1, selectedIndex));
            tabbedPane.setSelectedIndex(target);
            activeTabChanged();
            TabSnapshot activeSnapshot = snapshots.get(target);
            EditorTab active = activeTab();
            if (active != null) {
                if (activeSnapshot.caretLine() > 0) {
                    active.getEditor().gotoPosition(activeSnapshot.caretLine(), activeSnapshot.caretColumn());
                }
                if (active.getPath() != null) {
                    projectPanel.reveal(active.getPath());
                }
                SwingUtilities.invokeLater(() -> active.getEditor().focusEditor());
            }
        }
        updateWindowTitle();
        updateActions();
    }

    public void restoreWorkspace(List<Path> initialPaths) {
        if (initialPaths != null) {
            for (Path raw : initialPaths) {
                if (raw == null) {
                    continue;
                }
                Path path = raw.toAbsolutePath().normalize();
                if (Files.isDirectory(path)) {
                    openFolder(path, true);
                } else if (Files.isRegularFile(path)) {
                    openFile(path);
                } else {
                    setStatus(I18n.f("status.pathMissing", path), StatusBar.Tone.ERROR);
                }
            }
        }
        if (tabs.isEmpty() && projectPanel.getProjectRoot() == null) {
            String last = settings.getLastFolder();
            if (last != null && !last.isBlank()) {
                try {
                    Path folder = Path.of(last);
                    if (Files.isDirectory(folder)) {
                        openFolder(folder, false);
                    }
                } catch (Exception ignored) {
                }
            }
        }
        updateWindowTitle();
        updateActions();
    }

    private void captureLayoutState() {
        settings.setShowProject(projectPanel.isVisible());
        settings.setShowOutline(outlinePanel.isVisible());
        settings.setShowConsole(bottomPanel.isVisible());
        if (projectPanel.isVisible()) {
            int location = projectSplit.getDividerLocation();
            if (location > 0) {
                settings.setProjectWidth(location);
            }
        }
        if (outlinePanel.isVisible()) {
            int width = editorOutlineSplit.getWidth() - editorOutlineSplit.getDividerLocation();
            if (width > 0) {
                settings.setOutlineWidth(width);
            }
        }
        if (bottomPanel.isVisible()) {
            int height = mainVerticalSplit.getHeight() - mainVerticalSplit.getDividerLocation();
            if (height > 0) {
                settings.setConsoleHeight(height);
            }
        }
        Path root = projectPanel.getProjectRoot();
        if (root != null) {
            settings.setLastFolder(root.toString());
        }
    }

    private void persistSettings() {
        captureLayoutState();
        Rectangle bounds = lastNormalBounds;
        if ((getExtendedState() & Frame.MAXIMIZED_BOTH) == 0) {
            bounds = getBounds();
        }
        if (bounds != null && bounds.width > 0 && bounds.height > 0) {
            settings.setWindowX(bounds.x);
            settings.setWindowY(bounds.y);
            settings.setWindowWidth(bounds.width);
            settings.setWindowHeight(bounds.height);
            settings.setWindowBoundsValid(true);
        }
        settings.setWindowMaximized((getExtendedState() & Frame.MAXIMIZED_BOTH) != 0);
        settings.setDarkTheme(theme.dark);
        settings.setLanguage(I18n.getLanguage().code());
        settings.save();
    }

    private void handleExit() {
        if (running) {
            if (!confirm(I18n.t("dialog.runningTitle"), I18n.t("dialog.runningExit"))) {
                return;
            }
        }
        for (EditorTab tab : new ArrayList<>(tabs)) {
            if (!confirmCloseTab(tab)) {
                return;
            }
        }
        ErrorReporting.setShuttingDown(true);
        Runner runner = currentRunner;
        if (runner != null) {
            runner.stopAndWait(1500);
        }
        persistSettings();
        AppLog.info("Application exit requested (legacy code editor)");
        dispose();
        System.exit(0);
    }

    // ==================================================================
    // 内部组件
    // ==================================================================

    private static final class ToolbarSeparator extends JComponent {
        private Color color;

        ToolbarSeparator(Color color) {
            this.color = color;
            setOpaque(false);
            setAlignmentY(Component.CENTER_ALIGNMENT);
            setPreferredSize(new Dimension(11, 24));
            setMaximumSize(new Dimension(11, 24));
            setMinimumSize(new Dimension(11, 24));
        }

        void setColor(Color color) {
            this.color = color;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            g2.setColor(color);
            int x = getWidth() / 2;
            g2.drawLine(x, 2, x, getHeight() - 2);
            g2.dispose();
        }
    }
}
