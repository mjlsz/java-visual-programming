package cn.javacn.editor.ui;

import cn.javacn.editor.blocks.Block;
import cn.javacn.editor.blocks.BlockCodeGenerator;
import cn.javacn.editor.blocks.BlockFactory;
import cn.javacn.editor.blocks.BlockProjectIO;
import cn.javacn.editor.blocks.BlockType;
import cn.javacn.editor.blocks.JavaToBlocks;
import cn.javacn.editor.core.AppSettings;
import cn.javacn.editor.core.AppInfo;
import cn.javacn.editor.core.AppLog;
import cn.javacn.editor.core.FileSupport;
import cn.javacn.editor.core.JavaCompilerService;
import cn.javacn.editor.core.JavaLanguage;
import cn.javacn.editor.core.Runner;
import cn.javacn.editor.core.RunWorkspace;
import cn.javacn.editor.i18n.I18n;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicMenuBarUI;
import javax.swing.plaf.basic.BasicMenuItemUI;
import javax.swing.plaf.basic.BasicMenuUI;
import javax.swing.plaf.basic.BasicPopupMenuSeparatorUI;
import javax.swing.plaf.basic.BasicPopupMenuUI;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.border.MatteBorder;
import javax.swing.filechooser.FileFilter;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutionException;

/**
 * 积木式图形化编程主窗口：左侧积木面板、中间积木工作区、右侧实时 Java 代码，
 * 下方控制台/问题面板，并集成保存、打开、运行、中英文切换。
 */
public final class BlocksFrame extends JFrame {

    private final AppSettings settings;
    private Theme theme;
    private final BlockRenderer renderer = new BlockRenderer();

    private BlockCanvas canvas;
    private BlockPalette palette;
    private CodeEditor codeEditor;
    private BottomPanel bottomPanel;
    private StatusBar statusBar;
    private JPanel mainRoot;
    private JPanel toolbar;
    private JLabel brandLabel;
    private JPanel codePanel;
    private JPanel codeHeader;
    private JLabel codeTitleLabel;
    private JLabel codeReadOnlyLabel;
    private FlatButton codeCopyButton;
    private JPanel centerCards;
    private CardLayout centerCardsLayout;
    private JPanel manualCodePanel;
    private JPanel manualCodeHeader;
    private JLabel manualCodeTitleLabel;
    private JLabel manualCodeStateLabel;
    private FlatButton manualConvertButton;
    private FlatButton manualFromBlocksButton;
    private FlatButton manualBackButton;
    private CodeEditor manualEditor;
    private JScrollPane canvasScroll;
    private JSplitPane paletteSplit;
    private JSplitPane editorCodeSplit;
    private JSplitPane mainVerticalSplit;

    private JMenuBar menuBar;
    private JMenu languageMenu;
    private JMenuItem newProgramItem;
    private JMenuItem openProgramItem;
    private JMenuItem sampleProgramItem;
    private JMenuItem saveItem;
    private JMenuItem saveAsItem;
    private JMenuItem undoItem;
    private JMenuItem redoItem;
    private JMenuItem duplicateItem;
    private JMenuItem moveUpItem;
    private JMenuItem moveDownItem;
    private JMenuItem deleteItem;
    private JMenuItem clearItem;
    private JMenuItem showPaletteItem;
    private JMenuItem showCodeItem;
    private JMenuItem showOutputItem;
    private JMenuItem blocksModeItem;
    private JMenuItem codeModeItem;
    private JMenuItem darkThemeItem;
    private JMenuItem languageZhItem;
    private JMenuItem languageEnItem;
    private JMenuItem checkItem;
    private JMenuItem runItem;
    private JMenuItem stopItem;
    private JMenuItem shortcutsItem;
    private JMenuItem aboutItem;

    private FlatButton toolbarNew;
    private FlatButton toolbarOpen;
    private FlatButton toolbarSave;
    private FlatButton toolbarUndo;
    private FlatButton toolbarRedo;
    private FlatButton toolbarCheck;
    private FlatButton toolbarRun;
    private FlatButton toolbarStop;
    private FlatButton toolbarBlocksMode;
    private FlatButton toolbarCodeMode;
    private FlatButton toolbarPalette;
    private FlatButton toolbarCode;
    private FlatButton toolbarOutput;
    private FlatButton toolbarLanguage;
    private FlatButton toolbarTheme;
    private final List<FlatButton> toolbarButtons = new ArrayList<>();
    private final List<ToolbarSeparator> toolbarSeparators = new ArrayList<>();

    private Path programPath;
    private boolean unsavedSample;
    private boolean dirty;
    private volatile boolean building;
    private boolean running;
    private volatile Runner currentRunner;
    private volatile Path currentRunDirectory;
    private long codeVersion;
    private String lastGeneratedCode = "";
    private boolean codeMode;
    private boolean manualCodeInitialized;
    private boolean manualCodeEdited;
    private boolean suppressManualEditorEvents;
    private boolean initialLayoutApplied;
    private Rectangle lastNormalBounds;
    private int lastPaletteWidth;
    private int lastCodeWidth;
    private int lastOutputHeight;
    private int toolbarFullPreferredWidth = -1;
    private boolean toolbarCompact;

    public BlocksFrame(AppSettings settings) {
        // 初始积木不能在设置语言之前创建，否则英文启动时默认文字仍是中文。
        this(settings, null, null, false, false);
    }

    public BlocksFrame(AppSettings settings, Block initialRoot, Path programPath, boolean unsavedSample, boolean dirty) {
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

        this.settings = settings;
        this.programPath = programPath;
        this.unsavedSample = unsavedSample;
        this.dirty = dirty;
        this.theme = settings.isDarkTheme() ? Theme.dark() : Theme.light();
        Ui.applyUiDefaults(theme);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1180, 680));
        setupWindowIcon();
        lastPaletteWidth = clamp(settings.getPaletteWidth(), 210, 520);
        lastCodeWidth = clamp(settings.getCodeWidth(), 260, 800);
        lastOutputHeight = clamp(settings.getOutputHeight(), 100, 520);

        buildUi(initialRoot == null ? BlockFactory.newStarterProgram() : initialRoot);
        buildMenuBar();
        canvas.setOnChange(this::onBlocksChanged);
        canvas.setOnSelectionChange(this::updateActions);
        restoreWindowBounds();
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                SwingUtilities.invokeLater(BlocksFrame.this::requestEditorFocus);
            }

            @Override
            public void windowClosing(WindowEvent e) {
                safe(BlocksFrame.this::handleExit).run();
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
        refreshCodePreview(false);
        applyTheme(theme);
        updateTitle();
        updateActions();
        setStatus(I18n.t("status.ready"), StatusBar.Tone.READY);
    }

    @Override
    public void setVisible(boolean visible) {
        super.setVisible(visible);
        if (visible && !initialLayoutApplied) {
            initialLayoutApplied = true;
            SwingUtilities.invokeLater(() -> {
                revalidate();
                applyDividerState();
                updateToolbarResponsiveness();
                requestEditorFocus();
                SwingUtilities.invokeLater(this::applyDividerState);
            });
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    // ==================================================================
    // 对外读取（也供开发测试与命令行启动使用）
    // ==================================================================

    public BlockCanvas getCanvas() {
        return canvas;
    }

    public CodeEditor getCodeEditor() {
        return codeEditor;
    }

    public BottomPanel getBottomPanel() {
        return bottomPanel;
    }

    public boolean isProgramDirty() {
        return dirty;
    }

    public boolean isCodeMode() {
        return codeMode;
    }

    public CodeEditor getManualCodeEditor() {
        return manualEditor;
    }

    public boolean hasManualCode() {
        return manualCodeInitialized;
    }

    public Path getProgramPath() {
        return programPath;
    }

    /**
     * 供命令行直接打开一个积木项目文件（不弹出“保存更改”确认）。
     */
    public boolean openProgramFile(Path file) {
        if (file == null) {
            return false;
        }
        Path normalized = file.toAbsolutePath().normalize();
        if (!Files.isRegularFile(normalized)) {
            return false;
        }
        BlockProjectIO.Project project;
        try {
            project = BlockProjectIO.loadProject(normalized);
        } catch (Exception e) {
            AppLog.error("Failed to open project: " + normalized, e);
            showError(I18n.f("blocks.error.read", friendlyMessage(e)));
            return false;
        }
        loadRootState(project.root(), normalized, false, false, project.javaSource(), project.codeMode());
        setStatus(I18n.f("blocks.status.opened", normalized.getFileName().toString()), StatusBar.Tone.INFO);
        return true;
    }

    // ==================================================================
    // 初始化
    // ==================================================================

    private void setupWindowIcon() {
        List<Image> images = new ArrayList<>();
        for (int size : new int[]{16, 24, 32, 48, 64, 128}) {
            javax.swing.ImageIcon icon = Ui.loadAppIcon(size);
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
            width = Math.max(1180, width);
            height = Math.max(680, height);
            int x = available.x + (available.width - width) / 2;
            int y = available.y + (available.height - height) / 2;
            setBounds(x, y, width, height);
            lastNormalBounds = getBounds();
        }
        if (settings.isWindowMaximized()) {
            setExtendedState(MAXIMIZED_BOTH);
        }
    }

    private void buildUi(Block initialRoot) {
        canvas = new BlockCanvas(theme, renderer, initialRoot);
        palette = new BlockPalette(theme, renderer, canvas);
        codeEditor = new CodeEditor(theme, settings.getEditorFontSize());
        codeEditor.setEditable(false);
        codeEditor.setJavaFile(true);

        manualEditor = new CodeEditor(theme, settings.getEditorFontSize());
        manualEditor.setEditable(true);
        manualEditor.setJavaFile(true);
        manualEditor.setListener(new CodeEditor.Listener() {
            @Override
            public void onEditorChanged(CodeEditor editor) {
                if (!suppressManualEditorEvents) {
                    onManualCodeChanged();
                }
            }

            @Override
            public void onCaretChanged(CodeEditor editor, int line, int column) {
                // 不需要额外处理
            }
        });

        bottomPanel = new BottomPanel(theme);
        bottomPanel.setInputSender(this::sendProgramInput);
        bottomPanel.setHideAction(() -> setOutputVisible(false));
        bottomPanel.setIssueActivator(this::jumpToDiagnostic);

        canvasScroll = new JScrollPane(canvas, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        canvasScroll.setBorder(BorderFactory.createEmptyBorder());
        canvasScroll.getViewport().setBackground(theme.editorBg);
        canvasScroll.setBackground(theme.editorBg);
        canvasScroll.getVerticalScrollBar().setUnitIncrement(20);
        canvasScroll.getHorizontalScrollBar().setUnitIncrement(20);
        Ui.styleScrollBars(canvasScroll, theme);

        codeHeader = new JPanel(new BorderLayout(8, 0));
        codeHeader.setBackground(theme.panelHeader);
        codeHeader.setBorder(new CompoundBorder(new MatteBorder(0, 0, 1, 0, theme.border),
                new EmptyBorder(6, 10, 6, 10)));
        JPanel codeTitleBox = new JPanel();
        codeTitleBox.setOpaque(false);
        codeTitleBox.setLayout(new BoxLayout(codeTitleBox, BoxLayout.X_AXIS));
        codeTitleBox.setBorder(new EmptyBorder(0, 6, 0, 0));
        codeTitleLabel = new JLabel(I18n.t("blocks.code.title"));
        codeTitleLabel.setFont(Ui.uiFont(Font.BOLD, 13));
        codeTitleLabel.setForeground(theme.text);
        codeTitleLabel.setAlignmentY(Component.CENTER_ALIGNMENT);
        codeReadOnlyLabel = new JLabel(I18n.t("blocks.code.readonly"));
        codeReadOnlyLabel.setFont(Ui.uiFont(Font.PLAIN, 11));
        codeReadOnlyLabel.setForeground(theme.muted);
        codeReadOnlyLabel.setBorder(new EmptyBorder(0, 8, 0, 0));
        codeReadOnlyLabel.setAlignmentY(Component.CENTER_ALIGNMENT);
        codeTitleBox.add(codeTitleLabel);
        codeTitleBox.add(codeReadOnlyLabel);
        codeCopyButton = new FlatButton(theme, I18n.t("blocks.code.copy"), Icons.Type.COPY,
                FlatButton.Style.SECONDARY).withHeight(28).withPadding(8).withIconSize(14).withIconGap(5);
        codeCopyButton.setToolTipText(I18n.t("blocks.code.copyTooltip"));
        codeCopyButton.addActionListener(e -> safe(this::copyGeneratedCode).run());
        JPanel copyWrap = new JPanel(new BorderLayout());
        copyWrap.setOpaque(false);
        copyWrap.setBorder(new EmptyBorder(0, 0, 0, 4));
        copyWrap.add(codeCopyButton, BorderLayout.CENTER);
        codeHeader.add(codeTitleBox, BorderLayout.WEST);
        codeHeader.add(copyWrap, BorderLayout.EAST);

        codePanel = new JPanel(new BorderLayout());
        codePanel.setBackground(theme.editorBg);
        codePanel.setBorder(new MatteBorder(0, 1, 0, 0, theme.border));
        codePanel.setMinimumSize(new Dimension(260, 0));
        codePanel.add(codeHeader, BorderLayout.NORTH);
        codePanel.add(codeEditor, BorderLayout.CENTER);
        codePanel.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                updateCodeReadOnlyVisibility();
            }
        });

        manualCodeHeader = new JPanel(new BorderLayout(8, 0));
        manualCodeHeader.setBackground(theme.panelHeader);
        manualCodeHeader.setBorder(new CompoundBorder(new MatteBorder(0, 0, 1, 0, theme.border),
                new EmptyBorder(6, 10, 6, 10)));
        JPanel manualTitleBox = new JPanel();
        manualTitleBox.setOpaque(false);
        manualTitleBox.setLayout(new BoxLayout(manualTitleBox, BoxLayout.X_AXIS));
        manualTitleBox.setBorder(new EmptyBorder(0, 6, 0, 0));
        manualCodeTitleLabel = new JLabel(I18n.t("blocks.manual.title"));
        manualCodeTitleLabel.setFont(Ui.uiFont(Font.BOLD, 13));
        manualCodeTitleLabel.setForeground(theme.text);
        manualCodeTitleLabel.setAlignmentY(Component.CENTER_ALIGNMENT);
        manualCodeStateLabel = new JLabel(I18n.t("blocks.manual.stateEditable"));
        manualCodeStateLabel.setFont(Ui.uiFont(Font.PLAIN, 11));
        manualCodeStateLabel.setForeground(theme.muted);
        manualCodeStateLabel.setBorder(new EmptyBorder(0, 8, 0, 0));
        manualCodeStateLabel.setAlignmentY(Component.CENTER_ALIGNMENT);
        manualTitleBox.add(manualCodeTitleLabel);
        manualTitleBox.add(manualCodeStateLabel);

        manualConvertButton = new FlatButton(theme, I18n.t("blocks.manual.convert"),
                Icons.Type.REPLACE, FlatButton.Style.SECONDARY)
                .withHeight(28).withPadding(8).withIconSize(14).withIconGap(5);
        manualConvertButton.setAlignmentY(Component.CENTER_ALIGNMENT);
        manualConvertButton.setToolTipText(I18n.t("blocks.manual.convertTooltip"));
        manualConvertButton.addActionListener(e -> safe(this::convertCodeToBlocks).run());
        manualFromBlocksButton = new FlatButton(theme, I18n.t("blocks.manual.fromBlocks"),
                Icons.Type.REFRESH, FlatButton.Style.SECONDARY)
                .withHeight(28).withPadding(8).withIconSize(14).withIconGap(5);
        manualFromBlocksButton.setAlignmentY(Component.CENTER_ALIGNMENT);
        manualFromBlocksButton.setToolTipText(I18n.t("blocks.manual.fromBlocksTooltip"));
        manualFromBlocksButton.addActionListener(e -> safe(this::useBlocksCode).run());
        manualBackButton = new FlatButton(theme, I18n.t("blocks.manual.back"),
                Icons.Type.CHEVRON_LEFT, FlatButton.Style.SECONDARY)
                .withHeight(28).withPadding(8).withIconSize(14).withIconGap(4);
        manualBackButton.setAlignmentY(Component.CENTER_ALIGNMENT);
        manualBackButton.setToolTipText(I18n.t("blocks.manual.backTooltip"));
        manualBackButton.addActionListener(e -> safe(this::exitCodeMode).run());
        JPanel manualActions = new JPanel();
        manualActions.setOpaque(false);
        manualActions.setLayout(new BoxLayout(manualActions, BoxLayout.X_AXIS));
        manualActions.add(manualConvertButton);
        manualActions.add(Box.createHorizontalStrut(6));
        manualActions.add(manualFromBlocksButton);
        manualActions.add(Box.createHorizontalStrut(6));
        manualActions.add(manualBackButton);
        manualCodeHeader.add(manualTitleBox, BorderLayout.WEST);
        manualCodeHeader.add(manualActions, BorderLayout.EAST);

        manualCodePanel = new JPanel(new BorderLayout());
        manualCodePanel.setBackground(theme.editorBg);
        manualCodePanel.add(manualCodeHeader, BorderLayout.NORTH);
        manualCodePanel.add(manualEditor, BorderLayout.CENTER);

        paletteSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, palette, null);
        editorCodeSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, canvasScroll, codePanel);
        editorCodeSplit.setResizeWeight(1.0);
        styleSplitPane(editorCodeSplit);
        paletteSplit.setRightComponent(editorCodeSplit);
        paletteSplit.setResizeWeight(0.0);
        styleSplitPane(paletteSplit);

        centerCardsLayout = new CardLayout();
        centerCards = new JPanel(centerCardsLayout);
        centerCards.setBackground(theme.window);
        centerCards.add(paletteSplit, "blocks");
        centerCards.add(manualCodePanel, "code");

        mainVerticalSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, centerCards, bottomPanel);
        mainVerticalSplit.setResizeWeight(1.0);
        styleSplitPane(mainVerticalSplit);

        palette.setMinimumSize(new Dimension(210, 0));
        bottomPanel.setMinimumSize(new Dimension(0, 90));
        paletteSplit.setMinimumSize(new Dimension(400, 0));
        editorCodeSplit.setMinimumSize(new Dimension(400, 0));

        palette.setVisible(settings.isShowPalette());
        codePanel.setVisible(settings.isShowCode());
        bottomPanel.setVisible(settings.isShowOutput());

        statusBar = new StatusBar(theme);
        statusBar.setDocumentInfo(false, "", "", false);
        toolbar = buildToolbar();
        toolbar.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                updateToolbarResponsiveness();
            }
        });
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

        brandLabel = new JLabel(I18n.t("blocks.appTitle"), Ui.loadAppIcon(24), SwingConstants.LEFT);
        brandLabel.setFont(Ui.uiFont(Font.BOLD, 14));
        brandLabel.setForeground(theme.text);
        brandLabel.setIconTextGap(8);
        brandLabel.setAlignmentY(Component.CENTER_ALIGNMENT);
        brandLabel.setBorder(new EmptyBorder(0, 2, 0, 4));
        bar.add(brandLabel);
        bar.add(addToolbarSeparator());

        toolbarNew = makeToolbarButton(I18n.t("toolbar.label.new"), Icons.Type.NEW,
                I18n.t("blocks.toolbar.new"), this::newProgram);
        toolbarOpen = makeToolbarButton(I18n.t("toolbar.label.open"), Icons.Type.OPEN,
                I18n.t("blocks.toolbar.open"), this::openProgramDialog);
        toolbarSave = makeToolbarButton(I18n.t("toolbar.label.save"), Icons.Type.SAVE,
                I18n.t("blocks.toolbar.save"), this::saveProgram);
        bar.add(toolbarNew);
        bar.add(toolbarOpen);
        bar.add(toolbarSave);
        bar.add(addToolbarSeparator());

        toolbarUndo = makeToolbarButton(I18n.t("toolbar.label.undo"), Icons.Type.UNDO,
                I18n.t("toolbar.undo"), this::doUndo);
        toolbarRedo = makeToolbarButton(I18n.t("toolbar.label.redo"), Icons.Type.REDO,
                I18n.t("toolbar.redo"), this::doRedo);
        bar.add(toolbarUndo);
        bar.add(toolbarRedo);
        bar.add(addToolbarSeparator());

        toolbarCheck = makeToolbarButton(I18n.t("blocks.toolbar.label.check"), Icons.Type.COMPILE,
                I18n.t("blocks.toolbar.check"), () -> startCheck(false));
        toolbarRun = makeToolbarButton(I18n.t("toolbar.label.run"), Icons.Type.RUN,
                I18n.t("blocks.toolbar.run"), () -> startCheck(true));
        toolbarStop = makeToolbarButton(I18n.t("toolbar.label.stop"), Icons.Type.STOP,
                I18n.t("toolbar.stop"), this::stopProgram);
        bar.add(toolbarCheck);
        bar.add(toolbarRun);
        bar.add(toolbarStop);

        bar.add(addToolbarSeparator());
        toolbarBlocksMode = new FlatButton(theme, I18n.t("blocks.mode.blocks"), null,
                FlatButton.Style.TOOLBAR).withHeight(34).withPadding(9);
        toolbarBlocksMode.setAlignmentY(Component.CENTER_ALIGNMENT);
        toolbarBlocksMode.setToolTipText(I18n.t("blocks.toolbar.blocksMode"));
        toolbarBlocksMode.addActionListener(e -> safe(this::exitCodeMode).run());
        toolbarButtons.add(toolbarBlocksMode);
        toolbarCodeMode = new FlatButton(theme, I18n.t("blocks.mode.code"), null,
                FlatButton.Style.TOOLBAR).withHeight(34).withPadding(9);
        toolbarCodeMode.setAlignmentY(Component.CENTER_ALIGNMENT);
        toolbarCodeMode.setToolTipText(I18n.t("blocks.toolbar.codeMode"));
        toolbarCodeMode.addActionListener(e -> safe(this::enterCodeMode).run());
        toolbarButtons.add(toolbarCodeMode);
        bar.add(toolbarBlocksMode);
        bar.add(toolbarCodeMode);
        bar.add(Box.createHorizontalGlue());

        toolbarPalette = makeToolbarIconButton(Icons.Type.PANEL_LEFT, I18n.t("blocks.toolbar.palette"),
                this::togglePalettePanel);
        toolbarCode = makeToolbarIconButton(Icons.Type.PANEL_RIGHT, I18n.t("blocks.toolbar.code"),
                this::toggleCodePanel);
        toolbarOutput = makeToolbarIconButton(Icons.Type.PANEL_BOTTOM, I18n.t("toolbar.toggleConsole"),
                this::toggleOutputPanel);
        bar.add(toolbarPalette);
        bar.add(toolbarCode);
        bar.add(toolbarOutput);
        bar.add(addToolbarSeparator());

        toolbarLanguage = new FlatButton(theme, I18n.getLanguage() == I18n.Language.ZH ? "EN" : "中文",
                null, FlatButton.Style.TOOLBAR).withHeight(34).withPadding(9);
        toolbarLanguage.setAlignmentY(Component.CENTER_ALIGNMENT);
        toolbarLanguage.setToolTipText(I18n.t("blocks.toolbar.language"));
        toolbarLanguage.addActionListener(e -> switchLanguage(
                I18n.getLanguage() == I18n.Language.ZH ? I18n.Language.EN : I18n.Language.ZH));
        toolbarButtons.add(toolbarLanguage);
        bar.add(toolbarLanguage);

        toolbarTheme = makeToolbarIconButton(theme.dark ? Icons.Type.SUN : Icons.Type.MOON,
                theme.dark ? I18n.t("toolbar.theme.toLight") : I18n.t("toolbar.theme.toDark"), this::toggleTheme);
        bar.add(toolbarTheme);
        toolbarFullPreferredWidth = bar.getPreferredSize().width;
        bar.setPreferredSize(new Dimension(400, 48));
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

        JMenu fileMenu = new JMenu(I18n.t("menu.file"));
        newProgramItem = menuItem(I18n.t("blocks.menu.file.new"), ctrl(KeyEvent.VK_N), this::newProgram);
        openProgramItem = menuItem(I18n.t("blocks.menu.file.open"), ctrl(KeyEvent.VK_O), this::openProgramDialog);
        sampleProgramItem = menuItem(I18n.t("blocks.menu.file.sample"), null, this::openSampleProgram);
        fileMenu.add(newProgramItem);
        fileMenu.add(openProgramItem);
        fileMenu.add(sampleProgramItem);
        fileMenu.addSeparator();
        saveItem = menuItem(I18n.t("menu.file.save"), ctrl(KeyEvent.VK_S), this::saveProgram);
        saveAsItem = menuItem(I18n.t("menu.file.saveAs"), ctrlShift(KeyEvent.VK_S), this::saveProgramAs);
        fileMenu.add(saveItem);
        fileMenu.add(saveAsItem);
        fileMenu.addSeparator();
        fileMenu.add(menuItem(I18n.t("menu.file.exit"), null, this::handleExit));

        JMenu editMenu = new JMenu(I18n.t("menu.edit"));
        undoItem = menuItem(I18n.t("menu.edit.undo"), ctrl(KeyEvent.VK_Z), this::doUndo);
        redoItem = menuItem(I18n.t("menu.edit.redo"), ctrl(KeyEvent.VK_Y), this::doRedo);
        editMenu.add(undoItem);
        editMenu.add(redoItem);
        editMenu.addSeparator();
        duplicateItem = menuItem(I18n.t("blocks.menu.edit.duplicate"), ctrl(KeyEvent.VK_D), canvas::duplicateSelection);
        moveUpItem = menuItem(I18n.t("blocks.moveUp"), null, () -> canvas.moveSelection(true));
        moveDownItem = menuItem(I18n.t("blocks.moveDown"), null, () -> canvas.moveSelection(false));
        deleteItem = menuItem(I18n.t("blocks.menu.edit.delete"), null, canvas::deleteSelection);
        editMenu.add(duplicateItem);
        editMenu.add(moveUpItem);
        editMenu.add(moveDownItem);
        editMenu.add(deleteItem);
        editMenu.addSeparator();
        clearItem = menuItem(I18n.t("blocks.menu.edit.clear"), null, canvas::clearWorkspace);
        editMenu.add(clearItem);

        JMenu viewMenu = new JMenu(I18n.t("menu.view"));
        blocksModeItem = menuItem(I18n.t("blocks.menu.view.blocksMode"), null, this::exitCodeMode);
        codeModeItem = menuItem(I18n.t("blocks.menu.view.codeMode"), null, this::enterCodeMode);
        viewMenu.add(blocksModeItem);
        viewMenu.add(codeModeItem);
        viewMenu.addSeparator();
        showPaletteItem = menuItem(I18n.t("blocks.menu.view.palette"), alt(KeyEvent.VK_1), this::togglePalettePanel);
        showCodeItem = menuItem(I18n.t("blocks.menu.view.code"), alt(KeyEvent.VK_2), this::toggleCodePanel);
        showOutputItem = menuItem(I18n.t("menu.view.showConsole"), alt(KeyEvent.VK_3), this::toggleOutputPanel);
        viewMenu.add(showPaletteItem);
        viewMenu.add(showCodeItem);
        viewMenu.add(showOutputItem);
        viewMenu.addSeparator();
        darkThemeItem = menuItem(I18n.t("menu.view.darkTheme"), null, this::toggleTheme);
        viewMenu.add(darkThemeItem);
        viewMenu.addSeparator();
        languageMenu = new JMenu(I18n.t("menu.view.language"));
        languageZhItem = menuItem(I18n.t("language.zh"), null, () -> switchLanguage(I18n.Language.ZH));
        languageEnItem = menuItem(I18n.t("language.en"), null, () -> switchLanguage(I18n.Language.EN));
        languageMenu.add(languageZhItem);
        languageMenu.add(languageEnItem);
        viewMenu.add(languageMenu);

        JMenu runMenu = new JMenu(I18n.t("blocks.menu.run"));
        checkItem = menuItem(I18n.t("blocks.menu.run.check"), key(KeyEvent.VK_F9), () -> startCheck(false));
        runItem = menuItem(I18n.t("blocks.menu.run.run"), key(KeyEvent.VK_F5), () -> startCheck(true));
        stopItem = menuItem(I18n.t("menu.build.stop"),
                KeyStroke.getKeyStroke(KeyEvent.VK_F5, InputEvent.SHIFT_DOWN_MASK), this::stopProgram);
        runMenu.add(checkItem);
        runMenu.add(runItem);
        runMenu.add(stopItem);

        JMenu helpMenu = new JMenu(I18n.t("menu.help"));
        shortcutsItem = menuItem(I18n.t("menu.help.shortcuts"), key(KeyEvent.VK_F1), this::showShortcuts);
        aboutItem = menuItem(I18n.t("blocks.menu.help.about"), null, this::showAbout);
        helpMenu.add(shortcutsItem);
        helpMenu.add(menuItem(I18n.t("blocks.menu.help.openLogs"), null, this::openLogFolder));
        helpMenu.add(menuItem(I18n.t("blocks.menu.help.copyDiagnostics"), null, this::copyDiagnostics));
        helpMenu.addSeparator();
        helpMenu.add(aboutItem);

        menuBar.add(fileMenu);
        menuBar.add(editMenu);
        menuBar.add(viewMenu);
        menuBar.add(runMenu);
        menuBar.add(helpMenu);
        setJMenuBar(menuBar);
    }

    // ==================================================================
    // 菜单主题、窗口布局与面板显示
    // ==================================================================

    private void setupMenuUiKeys() {
        UIManager.put("MenuItem.selectionBackground", theme.accentSoft);
        UIManager.put("MenuItem.selectionForeground", theme.text);
        UIManager.put("MenuItem.acceleratorForeground", theme.muted);
        UIManager.put("MenuItem.acceleratorSelectionForeground", theme.accent);
        UIManager.put("MenuItem.disabledForeground", theme.muted);
        UIManager.put("MenuItem.acceleratorFont", new javax.swing.plaf.FontUIResource(Ui.uiFont(Font.PLAIN, 12)));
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
        javax.swing.JPopupMenu popup = menu.getPopupMenu();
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
            if (component instanceof javax.swing.JSeparator separator) {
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

    private void applyDividerState() {
        if (!codeMode) {
            if (palette.isVisible()) {
                int available = paletteSplit.getWidth();
                int desired = clamp(lastPaletteWidth, 210, Math.max(210, Math.min(520, available - 400)));
                paletteSplit.setDividerLocation(desired);
            } else {
                paletteSplit.setDividerLocation(0);
            }
            if (codePanel.isVisible()) {
                int available = editorCodeSplit.getWidth();
                int desired = clamp(lastCodeWidth, 260, Math.max(260, Math.min(560, available - 360)));
                editorCodeSplit.setDividerLocation(Math.max(0, available - desired));
            } else {
                editorCodeSplit.setDividerLocation(editorCodeSplit.getWidth());
            }
        }
        if (bottomPanel.isVisible()) {
            int available = mainVerticalSplit.getHeight();
            int desired = clamp(lastOutputHeight, 110, Math.max(110, Math.min(520, available - 220)));
            mainVerticalSplit.setDividerLocation(Math.max(0, available - desired));
        } else {
            mainVerticalSplit.setDividerLocation(mainVerticalSplit.getHeight());
        }
        updateCodeReadOnlyVisibility();
        updateToolbarResponsiveness();
    }

    /**
     * 英文按钮较宽。窗口变窄时把撤销、重做、检查改成纯图标，避免工具栏右侧被裁掉。
     */
    private void updateToolbarResponsiveness() {
        if (toolbar == null || toolbarUndo == null || toolbarFullPreferredWidth <= 0 || toolbar.getWidth() <= 0) {
            return;
        }
        boolean compact = toolbar.getWidth() < toolbarFullPreferredWidth;
        if (compact == toolbarCompact) {
            return;
        }
        toolbarCompact = compact;
        toolbarUndo.setText(compact ? "" : I18n.t("toolbar.label.undo"));
        toolbarRedo.setText(compact ? "" : I18n.t("toolbar.label.redo"));
        toolbarCheck.setText(compact ? "" : I18n.t("blocks.toolbar.label.check"));
        toolbar.revalidate();
        toolbar.repaint();
    }

    private void togglePalettePanel() {
        if (codeMode) {
            return;
        }
        setPaletteVisible(!palette.isVisible());
    }

    private void setPaletteVisible(boolean show) {
        if (codeMode) {
            return;
        }
        if (show == palette.isVisible()) {
            return;
        }
        if (!show) {
            int location = paletteSplit.getDividerLocation();
            if (location > 0) {
                lastPaletteWidth = location;
                settings.setPaletteWidth(location);
            }
            palette.setVisible(false);
            paletteSplit.setDividerLocation(0);
        } else {
            palette.setVisible(true);
            SwingUtilities.invokeLater(() -> {
                int available = paletteSplit.getWidth();
                int desired = clamp(lastPaletteWidth, 210, Math.max(210, Math.min(520, available - 400)));
                paletteSplit.setDividerLocation(desired);
            });
        }
        settings.setShowPalette(show);
        updateActions();
        revalidate();
        repaint();
    }

    private void toggleCodePanel() {
        if (codeMode) {
            return;
        }
        setCodeVisible(!codePanel.isVisible());
    }

    private void setCodeVisible(boolean show) {
        if (codeMode) {
            return;
        }
        if (show == codePanel.isVisible()) {
            return;
        }
        if (!show) {
            int width = editorCodeSplit.getWidth() - editorCodeSplit.getDividerLocation();
            if (width > 0) {
                lastCodeWidth = width;
                settings.setCodeWidth(width);
            }
            codePanel.setVisible(false);
            editorCodeSplit.setDividerLocation(editorCodeSplit.getWidth());
        } else {
            codePanel.setVisible(true);
            SwingUtilities.invokeLater(() -> {
                int available = editorCodeSplit.getWidth();
                int desired = clamp(lastCodeWidth, 260, Math.max(260, Math.min(560, available - 360)));
                editorCodeSplit.setDividerLocation(Math.max(0, available - desired));
            });
        }
        settings.setShowCode(show);
        updateActions();
        revalidate();
        repaint();
    }

    private void updateCodeReadOnlyVisibility() {
        if (codeReadOnlyLabel == null || codePanel == null) {
            return;
        }
        boolean show = codePanel.getWidth() >= 340;
        if (codeReadOnlyLabel.isVisible() != show) {
            codeReadOnlyLabel.setVisible(show);
            if (codeHeader != null) {
                codeHeader.revalidate();
            }
        }
    }

    private void toggleOutputPanel() {
        setOutputVisible(!bottomPanel.isVisible());
    }

    private void setOutputVisible(boolean show) {
        if (show == bottomPanel.isVisible()) {
            return;
        }
        if (!show) {
            int height = mainVerticalSplit.getHeight() - mainVerticalSplit.getDividerLocation();
            if (height > 0) {
                lastOutputHeight = height;
                settings.setOutputHeight(height);
            }
            bottomPanel.setVisible(false);
            mainVerticalSplit.setDividerLocation(mainVerticalSplit.getHeight());
        } else {
            bottomPanel.setVisible(true);
            SwingUtilities.invokeLater(() -> {
                int available = mainVerticalSplit.getHeight();
                int desired = clamp(lastOutputHeight, 110, Math.max(110, Math.min(520, available - 220)));
                mainVerticalSplit.setDividerLocation(Math.max(0, available - desired));
            });
        }
        settings.setShowOutput(show);
        updateActions();
        revalidate();
        repaint();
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
        commitFieldEdit();
        this.theme = newTheme;
        settings.setDarkTheme(newTheme.dark);
        Ui.applyUiDefaults(newTheme);
        if (mainRoot != null) {
            mainRoot.setBackground(newTheme.window);
        }
        if (toolbar != null) {
            toolbar.setBackground(newTheme.toolbar);
            toolbar.setBorder(new CompoundBorder(new MatteBorder(0, 0, 1, 0, newTheme.border),
                    new EmptyBorder(6, 10, 6, 10)));
        }
        if (brandLabel != null) {
            brandLabel.setForeground(newTheme.text);
        }
        for (FlatButton button : toolbarButtons) {
            button.setTheme(newTheme);
        }
        for (ToolbarSeparator separator : toolbarSeparators) {
            separator.setColor(newTheme.border);
        }
        if (toolbarTheme != null) {
            toolbarTheme.setIconType(newTheme.dark ? Icons.Type.SUN : Icons.Type.MOON);
            toolbarTheme.setToolTipText(newTheme.dark ? I18n.t("toolbar.theme.toLight")
                    : I18n.t("toolbar.theme.toDark"));
        }
        if (codeHeader != null) {
            codeHeader.setBackground(newTheme.panelHeader);
            codeHeader.setBorder(new CompoundBorder(new MatteBorder(0, 0, 1, 0, newTheme.border),
                    new EmptyBorder(6, 10, 6, 10)));
            codeTitleLabel.setForeground(newTheme.text);
            codeReadOnlyLabel.setForeground(newTheme.muted);
        }
        if (codePanel != null) {
            codePanel.setBackground(newTheme.editorBg);
            codePanel.setBorder(new MatteBorder(0, 1, 0, 0, newTheme.border));
        }
        if (codeCopyButton != null) {
            codeCopyButton.setTheme(newTheme);
        }
        if (manualCodeHeader != null) {
            manualCodeHeader.setBackground(newTheme.panelHeader);
            manualCodeHeader.setBorder(new CompoundBorder(new MatteBorder(0, 0, 1, 0, newTheme.border),
                    new EmptyBorder(6, 10, 6, 10)));
            manualCodeTitleLabel.setForeground(newTheme.text);
            manualCodeStateLabel.setForeground(newTheme.muted);
        }
        if (manualCodePanel != null) {
            manualCodePanel.setBackground(newTheme.editorBg);
        }
        if (manualFromBlocksButton != null) {
            manualConvertButton.setTheme(newTheme);
            manualFromBlocksButton.setTheme(newTheme);
        }
        if (manualBackButton != null) {
            manualBackButton.setTheme(newTheme);
        }
        if (centerCards != null) {
            centerCards.setBackground(newTheme.window);
        }
        if (canvasScroll != null) {
            canvasScroll.setBackground(newTheme.editorBg);
            canvasScroll.getViewport().setBackground(newTheme.editorBg);
            Ui.styleScrollBars(canvasScroll, newTheme);
        }
        if (palette != null) {
            palette.applyTheme(newTheme);
        }
        if (canvas != null) {
            canvas.applyTheme(newTheme);
        }
        if (codeEditor != null) {
            codeEditor.applyTheme(newTheme);
        }
        if (manualEditor != null) {
            manualEditor.applyTheme(newTheme);
        }
        if (bottomPanel != null) {
            bottomPanel.applyTheme(newTheme);
        }
        if (statusBar != null) {
            statusBar.applyTheme(newTheme);
        }
        if (paletteSplit != null) {
            styleSplitPane(paletteSplit);
            styleSplitPane(editorCodeSplit);
            styleSplitPane(mainVerticalSplit);
        }
        styleMenuBar();
        updateActions();
        repaint();
    }

    private void commitFieldEdit() {
        if (canvas != null) {
            canvas.commitFieldEdit();
        }
    }

    // ==================================================================
    // 状态、标题与菜单启用状态
    // ==================================================================

    private String programDisplayName() {
        if (programPath != null) {
            Path name = programPath.getFileName();
            if (name != null) {
                return name.toString();
            }
        }
        return I18n.t(unsavedSample ? "blocks.sampleTitle" : "blocks.newProgram");
    }

    private void updateTitle() {
        String prefix = dirty ? "● " : "";
        setTitle(prefix + programDisplayName() + " - " + I18n.t("blocks.appTitle"));
    }

    private void updateActions() {
        boolean busy = building || running;
        boolean hasBlocks = canvas != null && !canvas.getRoot().body.isEmpty();
        boolean canUndo = codeMode ? manualEditor.canUndo() : canvas.canUndo();
        boolean canRedo = codeMode ? manualEditor.canRedo() : canvas.canRedo();
        if (toolbarNew != null) {
            toolbarNew.setEnabled(!busy);
            toolbarOpen.setEnabled(!busy);
            toolbarSave.setEnabled(true);
            toolbarUndo.setEnabled(!busy && canUndo);
            toolbarRedo.setEnabled(!busy && canRedo);
            toolbarCheck.setEnabled(!busy);
            toolbarRun.setEnabled(!busy);
            toolbarStop.setEnabled(running);
            toolbarBlocksMode.setEnabled(!busy);
            toolbarCodeMode.setEnabled(!busy);
            toolbarBlocksMode.setSelected(!codeMode);
            toolbarCodeMode.setSelected(codeMode);
            toolbarPalette.setEnabled(!codeMode);
            toolbarCode.setEnabled(!codeMode);
            toolbarPalette.setSelected(!codeMode && palette.isVisible());
            toolbarCode.setSelected(!codeMode && codePanel.isVisible());
            toolbarOutput.setSelected(bottomPanel.isVisible());
            toolbarLanguage.setText(I18n.getLanguage() == I18n.Language.ZH ? "EN" : "中文");
        }
        if (toolbarLanguage != null) {
            toolbarLanguage.setSelected(false);
        }
        if (newProgramItem != null) {
            newProgramItem.setEnabled(!busy);
            openProgramItem.setEnabled(!busy);
            sampleProgramItem.setEnabled(!busy);
            saveItem.setEnabled(true);
            saveAsItem.setEnabled(true);
            undoItem.setEnabled(!busy && canUndo);
            redoItem.setEnabled(!busy && canRedo);
            duplicateItem.setEnabled(!busy && !codeMode && canvas.canDuplicateSelection());
            moveUpItem.setEnabled(!busy && !codeMode && canvas.canMoveSelection(true));
            moveDownItem.setEnabled(!busy && !codeMode && canvas.canMoveSelection(false));
            deleteItem.setEnabled(!busy && !codeMode && canvas.canDeleteSelection());
            clearItem.setEnabled(!busy && !codeMode && hasBlocks);
            blocksModeItem.setEnabled(!busy);
            codeModeItem.setEnabled(!busy);
            showPaletteItem.setEnabled(!codeMode);
            showCodeItem.setEnabled(!codeMode);
            manualFromBlocksButton.setEnabled(!busy);
            manualConvertButton.setEnabled(!busy);
            manualBackButton.setEnabled(!busy);
            checkItem.setEnabled(!busy);
            runItem.setEnabled(!busy);
            stopItem.setEnabled(running);
        }
        if (showPaletteItem != null) {
            setMenuText(showPaletteItem, (codeMode ? "　 " : (palette.isVisible() ? "✓ " : "　 "))
                    + I18n.t("blocks.menu.view.palette"));
            setMenuText(showCodeItem, (codeMode ? "　 " : (codePanel.isVisible() ? "✓ " : "　 "))
                    + I18n.t("blocks.menu.view.code"));
            setMenuText(showOutputItem, (bottomPanel.isVisible() ? "✓ " : "　 ")
                    + I18n.t("menu.view.showConsole"));
            setMenuText(darkThemeItem, (theme.dark ? "✓ " : "　 ") + I18n.t("menu.view.darkTheme"));
            setMenuText(languageZhItem, (I18n.getLanguage() == I18n.Language.ZH ? "● " : "○ ")
                    + I18n.t("language.zh"));
            setMenuText(languageEnItem, (I18n.getLanguage() == I18n.Language.EN ? "● " : "○ ")
                    + I18n.t("language.en"));
            setMenuText(blocksModeItem, (codeMode ? "　 " : "✓ ") + I18n.t("blocks.menu.view.blocksMode"));
            setMenuText(codeModeItem, (codeMode ? "✓ " : "　 ") + I18n.t("blocks.menu.view.codeMode"));
        }
    }

    private void setMenuText(JMenuItem item, String text) {
        if (item != null && !text.equals(item.getText())) {
            item.setText(text);
        }
    }

    private void setStatus(String text, StatusBar.Tone tone) {
        if (statusBar != null) {
            statusBar.setMessage(text, tone);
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

    private static String friendlyMessage(Throwable error) {
        if (error == null) {
            return "";
        }
        String message = error.getMessage();
        if (message == null || message.isBlank()) {
            return error.getClass().getSimpleName();
        }
        return message;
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
    // 积木 / Java 代码两种编辑模式
    // ==================================================================

    private void doUndo() {
        if (codeMode) {
            if (manualEditor.canUndo()) {
                manualEditor.undo();
            }
        } else {
            canvas.undo();
        }
    }

    private void doRedo() {
        if (codeMode) {
            if (manualEditor.canRedo()) {
                manualEditor.redo();
            }
        } else {
            canvas.redo();
        }
    }

    private void enterCodeMode() {
        if (codeMode || building || running) {
            return;
        }
        commitFieldEdit();
        if (!manualCodeInitialized) {
            setManualCodeText(lastGeneratedCode);
            manualCodeInitialized = true;
            manualCodeEdited = false;
        } else if (!manualCodeEdited && !manualEditor.getText().equals(lastGeneratedCode)) {
            setManualCodeText(lastGeneratedCode);
        }
        codeMode = true;
        centerCardsLayout.show(centerCards, "code");
        clearDiagnosticsAndProblems();
        updateManualCodeState();
        updateActions();
        if (centerCards != null) {
            centerCards.revalidate();
            centerCards.repaint();
        }
        setStatus(I18n.t("blocks.status.codeMode"), StatusBar.Tone.INFO);
        SwingUtilities.invokeLater(this::requestEditorFocus);
    }

    private void exitCodeMode() {
        if (!codeMode || building || running) {
            return;
        }
        codeMode = false;
        centerCardsLayout.show(centerCards, "blocks");
        clearDiagnosticsAndProblems();
        updateManualCodeState();
        updateActions();
        if (centerCards != null) {
            centerCards.revalidate();
            centerCards.repaint();
        }
        setStatus(I18n.t("blocks.status.blocksMode"), StatusBar.Tone.INFO);
        SwingUtilities.invokeLater(() -> {
            applyDividerState();
            requestEditorFocus();
        });
    }

    private void useBlocksCode() {
        if (!codeMode || building || running) {
            return;
        }
        String generated = BlockCodeGenerator.generate(canvas.getRoot());
        if (manualEditor.getText().equals(generated)) {
            updateManualCodeState();
            setStatus(I18n.t("blocks.status.blocksCodeApplied"), StatusBar.Tone.INFO);
            return;
        }
        Object[] options = {I18n.t("blocks.manual.overwriteOption"), I18n.t("dialog.cancelOption")};
        int choice = JOptionPane.showOptionDialog(this, I18n.t("blocks.manual.overwriteMessage"),
                I18n.t("blocks.manual.overwriteTitle"), JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE, null, options, options[1]);
        if (choice != 0) {
            return;
        }
        setManualCodeText(generated);
        manualCodeInitialized = true;
        manualCodeEdited = false;
        dirty = true;
        codeVersion++;
        clearDiagnosticsAndProblems();
        updateTitle();
        updateActions();
        updateManualCodeState();
        setStatus(I18n.t("blocks.status.blocksCodeApplied"), StatusBar.Tone.SUCCESS);
        SwingUtilities.invokeLater(this::requestEditorFocus);
    }

    /**
     * 把当前手写 Java 代码解析成积木，并替换画布中的积木程序。
     * 原手写代码仍保留在代码模式中，方便对照或继续修改。
     */
    private void convertCodeToBlocks() {
        if (!codeMode || building || running) {
            return;
        }
        Block converted;
        try {
            converted = JavaToBlocks.convert(manualEditor.getText());
        } catch (JavaToBlocks.ConversionException exception) {
            JOptionPane.showMessageDialog(this, exception.getMessage(),
                    I18n.t("blocks.convert.errorTitle"), JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (!canvas.getRoot().body.isEmpty()) {
            Object[] options = {I18n.t("blocks.convert.replaceOption"),
                    I18n.t("dialog.cancelOption")};
            int choice = JOptionPane.showOptionDialog(this, I18n.t("blocks.convert.confirmMessage"),
                    I18n.t("blocks.convert.confirmTitle"), JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE, null, options, options[1]);
            if (choice != 0) {
                return;
            }
        }
        lastGeneratedCode = "";
        canvas.setRoot(converted);
        refreshCodePreview(true);
        canvas.scrollToTop();
        dirty = true;
        codeMode = false;
        centerCardsLayout.show(centerCards, "blocks");
        clearDiagnosticsAndProblems();
        updateTitle();
        updateActions();
        updateManualCodeState();
        if (centerCards != null) {
            centerCards.revalidate();
            centerCards.repaint();
        }
        boolean customCode = containsCustomJavaBlocks(converted);
        setStatus(I18n.t(customCode ? "blocks.status.codeConvertedWithCustom"
                        : "blocks.status.codeConverted"),
                customCode ? StatusBar.Tone.INFO : StatusBar.Tone.SUCCESS);
        SwingUtilities.invokeLater(() -> {
            applyDividerState();
            requestEditorFocus();
        });
    }

    private void onManualCodeChanged() {
        manualCodeInitialized = true;
        manualCodeEdited = true;
        dirty = true;
        codeVersion++;
        clearDiagnosticsAndProblems();
        updateTitle();
        updateActions();
        updateManualCodeState();
        if (!building && !running) {
            setStatus(I18n.t("status.ready"), StatusBar.Tone.READY);
        }
    }

    private void setManualCodeText(String code) {
        suppressManualEditorEvents = true;
        try {
            manualEditor.setText(code == null ? "" : code);
        } finally {
            suppressManualEditorEvents = false;
        }
    }

    private void updateManualCodeState() {
        if (manualCodeStateLabel == null || manualEditor == null) {
            return;
        }
        String key;
        if (!manualCodeInitialized) {
            key = "blocks.manual.stateEditable";
        } else if (manualEditor.getText().equals(lastGeneratedCode)) {
            key = "blocks.manual.stateInSync";
        } else {
            key = "blocks.manual.stateEdited";
        }
        String text = I18n.t(key);
        if (!text.equals(manualCodeStateLabel.getText())) {
            manualCodeStateLabel.setText(text);
        }
    }

    private void clearDiagnosticsAndProblems() {
        if (codeEditor != null) {
            codeEditor.setDiagnosticLines(Set.of(), Set.of());
        }
        if (manualEditor != null) {
            manualEditor.setDiagnosticLines(Set.of(), Set.of());
        }
        if (bottomPanel != null) {
            bottomPanel.clearProblems();
        }
    }

    private static boolean containsCustomJavaBlocks(Block block) {
        if (block == null) {
            return false;
        }
        if (block.type == BlockType.CUSTOM_STATEMENT
                || block.type == BlockType.CUSTOM_EXPRESSION) {
            return true;
        }
        for (Block child : block.body) {
            if (containsCustomJavaBlocks(child)) {
                return true;
            }
        }
        for (Block child : block.elseBody) {
            if (containsCustomJavaBlocks(child)) {
                return true;
            }
        }
        for (Block child : block.inputs.values()) {
            if (containsCustomJavaBlocks(child)) {
                return true;
            }
        }
        return false;
    }

    private void requestEditorFocus() {
        if (codeMode && manualEditor != null) {
            manualEditor.focusEditor();
        } else if (canvas != null) {
            canvas.requestFocusInWindow();
        }
    }

    /**
     * 用于语言切换、项目加载后恢复手改代码状态；不修改脏标记。
     */
    private void restoreManualCodeState(String javaSource, boolean initialized, boolean edited,
                                        boolean openInCodeMode) {
        manualCodeInitialized = initialized;
        manualCodeEdited = edited;
        if (initialized) {
            setManualCodeText(javaSource);
        } else {
            setManualCodeText("");
        }
        codeMode = false;
        centerCardsLayout.show(centerCards, "blocks");
        if (openInCodeMode && initialized) {
            if (!manualCodeEdited && !manualEditor.getText().equals(lastGeneratedCode)) {
                setManualCodeText(lastGeneratedCode);
            }
            codeMode = true;
            centerCardsLayout.show(centerCards, "code");
        }
        updateManualCodeState();
    }

    // ==================================================================
    // 代码预览
    // ==================================================================

    private void refreshCodePreview(boolean clearDiagnostics) {
        String code = BlockCodeGenerator.generate(canvas.getRoot());
        if (!code.equals(lastGeneratedCode)) {
            lastGeneratedCode = code;
            codeEditor.setText(code);
        }
        codeVersion++;
        if (clearDiagnostics) {
            codeEditor.setDiagnosticLines(Set.of(), Set.of());
            bottomPanel.clearProblems();
        }
    }

    private void onBlocksChanged() {
        dirty = true;
        updateTitle();
        refreshCodePreview(true);
        if (!building && !running) {
            setStatus(I18n.t("status.ready"), StatusBar.Tone.READY);
        }
        updateActions();
    }

    private void copyGeneratedCode() {
        StringSelection selection = new StringSelection(codeEditor.getText());
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(selection, selection);
        setStatus(I18n.t("blocks.code.copied"), StatusBar.Tone.SUCCESS);
    }

    // ==================================================================
    // 文件操作
    // ==================================================================

    private void newProgram() {
        if (building || running) {
            return;
        }
        if (!confirmUnsavedChanges()) {
            return;
        }
        loadRootState(BlockFactory.newStarterProgram(), null, false, false);
        setStatus(I18n.t("blocks.status.new"), StatusBar.Tone.INFO);
    }

    private void openSampleProgram() {
        if (building || running) {
            return;
        }
        if (!confirmUnsavedChanges()) {
            return;
        }
        loadRootState(BlockFactory.newSampleProgram(), null, true, false);
        setStatus(I18n.t("blocks.status.sample"), StatusBar.Tone.INFO);
    }

    private void openProgramDialog() {
        if (building || running) {
            return;
        }
        Path selected = chooseOpenFile();
        if (selected == null) {
            return;
        }
        if (!confirmUnsavedChanges()) {
            return;
        }
        if (!loadProgramFile(selected)) {
            setStatus(I18n.t("blocks.status.openFailed"), StatusBar.Tone.ERROR);
        }
    }

    private boolean loadProgramFile(Path file) {
        BlockProjectIO.Project project;
        try {
            project = BlockProjectIO.loadProject(file);
        } catch (Exception e) {
            AppLog.error("Failed to load project: " + file, e);
            showError(I18n.f("blocks.error.read", friendlyMessage(e)));
            return false;
        }
        loadRootState(project.root(), file, false, false, project.javaSource(), project.codeMode());
        setStatus(I18n.f("blocks.status.opened", file.getFileName().toString()), StatusBar.Tone.INFO);
        return true;
    }

    private void loadRootState(Block newRoot, Path path, boolean sample, boolean newDirty) {
        loadRootState(newRoot, path, sample, newDirty, null, false);
    }

    private void loadRootState(Block newRoot, Path path, boolean sample, boolean newDirty,
                               String javaSource, boolean openInCodeMode) {
        programPath = path;
        unsavedSample = sample;
        dirty = newDirty;
        lastGeneratedCode = "";
        canvas.setRoot(newRoot);
        refreshCodePreview(true);
        boolean manualInitialized = javaSource != null;
        boolean manualEdited = manualInitialized && !javaSource.equals(lastGeneratedCode);
        restoreManualCodeState(javaSource, manualInitialized, manualEdited, openInCodeMode);
        clearDiagnosticsAndProblems();
        canvas.scrollToTop();
        if (path != null) {
            Path parent = path.toAbsolutePath().getParent();
            if (parent != null) {
                settings.setLastDirectory(parent.toString());
            }
            settings.addRecent(path);
        }
        updateTitle();
        updateActions();
        if (centerCards != null) {
            centerCards.revalidate();
            centerCards.repaint();
        }
        SwingUtilities.invokeLater(this::requestEditorFocus);
    }

    private boolean saveProgram() {
        commitFieldEdit();
        if (programPath == null) {
            return saveProgramAs();
        }
        return writeProgram(programPath);
    }

    private boolean saveProgramAs() {
        commitFieldEdit();
        Path target = chooseSaveFile();
        if (target == null) {
            return false;
        }
        return writeProgram(target);
    }

    private boolean writeProgram(Path file) {
        try {
            String manualSource = manualCodeInitialized ? manualEditor.getText() : null;
            BlockProjectIO.save(canvas.getRoot(), manualSource, codeMode, file);
        } catch (Exception e) {
            AppLog.error("Failed to save project: " + file, e);
            showError(I18n.f("blocks.error.save", friendlyMessage(e)));
            setStatus(I18n.t("blocks.status.saveFailed"), StatusBar.Tone.ERROR);
            return false;
        }
        programPath = file;
        unsavedSample = false;
        dirty = false;
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            settings.setLastDirectory(parent.toString());
        }
        settings.addRecent(file);
        updateTitle();
        updateActions();
        setStatus(I18n.f("blocks.status.saved", file.getFileName().toString()), StatusBar.Tone.SUCCESS);
        return true;
    }

    private boolean confirmUnsavedChanges() {
        commitFieldEdit();
        if (!dirty) {
            return true;
        }
        Object[] options = {I18n.t("dialog.saveOption"), I18n.t("dialog.dontSaveOption"),
                I18n.t("dialog.cancelOption")};
        String message = I18n.f("dialog.saveChangesMessage", programDisplayName());
        int choice = JOptionPane.showOptionDialog(this, message, I18n.t("dialog.saveChangesTitle"),
                JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (choice == 0) {
            return saveProgram();
        }
        return choice == 1;
    }

    private Path chooseOpenFile() {
        JFileChooser chooser = Ui.fileChooser(theme, chooserDirectory(), I18n.t("blocks.dialog.openTitle"));
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        BlockFileFilter filter = new BlockFileFilter();
        chooser.addChoosableFileFilter(filter);
        chooser.setFileFilter(filter);
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        File selected = chooser.getSelectedFile();
        return selected == null ? null : selected.toPath().toAbsolutePath().normalize();
    }

    private Path chooseSaveFile() {
        JFileChooser chooser = Ui.fileChooser(theme, chooserDirectory(), I18n.t("blocks.dialog.saveTitle"));
        BlockFileFilter filter = new BlockFileFilter();
        chooser.addChoosableFileFilter(filter);
        chooser.setFileFilter(filter);
        File directory = chooserDirectory();
        String baseName;
        if (programPath != null && programPath.getFileName() != null) {
            baseName = programPath.getFileName().toString();
        } else {
            baseName = sanitizeFileName(programDisplayName()) + ".jblocks";
        }
        chooser.setSelectedFile(new File(directory, baseName));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        File selected = chooser.getSelectedFile();
        if (selected == null) {
            return null;
        }
        Path target = ensureBlockExtension(selected.toPath().toAbsolutePath().normalize());
        if (Files.exists(target)) {
            String message = I18n.f("dialog.overwriteMessage", target.toString());
            if (JOptionPane.showConfirmDialog(this, message, I18n.t("dialog.overwriteTitle"),
                    JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
                return null;
            }
        }
        return target;
    }

    private File chooserDirectory() {
        if (programPath != null) {
            Path parent = programPath.toAbsolutePath().getParent();
            if (parent != null && Files.isDirectory(parent)) {
                return parent.toFile();
            }
        }
        String last = settings.getLastDirectory();
        if (last != null && !last.isBlank()) {
            try {
                Path directory = Path.of(last);
                if (Files.isDirectory(directory)) {
                    return directory.toFile();
                }
            } catch (Exception ignored) {
                // 使用用户目录
            }
        }
        return new File(System.getProperty("user.home"));
    }

    private static Path ensureBlockExtension(Path path) {
        String name = path.getFileName() == null ? "" : path.getFileName().toString();
        if (!name.toLowerCase(Locale.ROOT).endsWith(".jblocks")) {
            return path.resolveSibling(name + ".jblocks");
        }
        return path;
    }

    private static String sanitizeFileName(String value) {
        String name = value == null ? "" : value;
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (name.isEmpty()) {
            return "untitled";
        }
        return name;
    }

    private static final class BlockFileFilter extends FileFilter {
        @Override
        public boolean accept(File file) {
            return file.isDirectory()
                    || file.getName().toLowerCase(Locale.ROOT).endsWith(".jblocks");
        }

        @Override
        public String getDescription() {
            return I18n.t("blocks.filter.project");
        }
    }

    // ==================================================================
    // 语言切换、设置持久化与退出
    // ==================================================================

    private void switchLanguage(I18n.Language target) {
        if (target == null || target == I18n.getLanguage()) {
            return;
        }
        if (building || running) {
            showInfo(I18n.t("dialog.languageBusyTitle"), I18n.t("dialog.languageBusy"));
            return;
        }
        commitFieldEdit();
        Block snapshot = canvas.getRoot().deepCopy();
        Path path = programPath;
        boolean sample = unsavedSample;
        boolean wasDirty = dirty;
        String manualText = manualCodeInitialized ? manualEditor.getText() : null;
        boolean manualInitialized = manualCodeInitialized;
        boolean manualEdited = manualCodeEdited;
        boolean wasCodeMode = codeMode;
        persistSettings();
        settings.setLanguage(target.code());
        BlocksFrame next = new BlocksFrame(settings, snapshot, path, sample, wasDirty);
        next.restoreManualCodeState(manualText, manualInitialized, manualEdited, wasCodeMode);
        next.updateActions();
        next.setVisible(true);
        next.setStatus(I18n.t("blocks.status.languageChanged"), StatusBar.Tone.INFO);
        RunWorkspace.delete(currentRunDirectory);
        dispose();
    }

    private void captureLayoutState() {
        settings.setShowPalette(palette.isVisible());
        settings.setShowCode(codePanel.isVisible());
        settings.setShowOutput(bottomPanel.isVisible());
        if (!codeMode && palette.isVisible()) {
            int location = paletteSplit.getDividerLocation();
            if (location > 0) {
                settings.setPaletteWidth(location);
            }
        }
        if (!codeMode && codePanel.isVisible()) {
            int width = editorCodeSplit.getWidth() - editorCodeSplit.getDividerLocation();
            if (width > 0) {
                settings.setCodeWidth(width);
            }
        }
        if (bottomPanel.isVisible()) {
            int height = mainVerticalSplit.getHeight() - mainVerticalSplit.getDividerLocation();
            if (height > 0) {
                settings.setOutputHeight(height);
            }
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
        if (!confirmUnsavedChanges()) {
            return;
        }
        ErrorReporting.setShuttingDown(true);
        Runner runner = currentRunner;
        if (runner != null) {
            runner.stopAndWait(1500);
        }
        RunWorkspace.delete(currentRunDirectory);
        persistSettings();
        AppLog.info("Application exit requested");
        dispose();
        System.exit(0);
    }

    // ==================================================================
    // 积木程序的编译与运行
    // ==================================================================

    private void appendSection(String title) {
        if (!bottomPanel.endsWithNewline()) {
            bottomPanel.appendOutput("\n", BottomPanel.OutputKind.OUTPUT);
        }
        bottomPanel.appendOutput("\n────────── " + title + " ──────────\n", BottomPanel.OutputKind.SYSTEM);
    }

    private void startCheck(boolean thenRun) {
        if (building) {
            return;
        }
        if (running) {
            showInfo(I18n.t("dialog.infoTitle"), I18n.t("dialog.runningCompile"));
            return;
        }
        String code;
        String sourceFileName;
        String mainClass;
        if (codeMode) {
            code = manualEditor.getText();
            JavaLanguage.RunnableSource source = JavaLanguage.runnableSource(code);
            if (source == null) {
                showInfo(I18n.t("dialog.noMainTitle"), I18n.t("blocks.manual.noMain"));
                return;
            }
            sourceFileName = source.fileName();
            mainClass = source.mainClass();
        } else {
            commitFieldEdit();
            code = BlockCodeGenerator.generate(canvas.getRoot());
            if (!code.equals(lastGeneratedCode)) {
                lastGeneratedCode = code;
                codeEditor.setText(code);
                codeVersion++;
            }
            sourceFileName = "Main.java";
            mainClass = "Main";
        }
        final String compiledCode = code;
        final String compiledSourceName = sourceFileName;
        final String compiledMainClass = mainClass;
        final long version = codeVersion;

        setOutputVisible(true);
        bottomPanel.selectOutputTab();
        bottomPanel.clearProblems();
        codeEditor.setDiagnosticLines(Set.of(), Set.of());
        manualEditor.setDiagnosticLines(Set.of(), Set.of());
        appendSection(I18n.f("console.section.compile", programDisplayName()));
        AppLog.info("Compile started: mode=" + (codeMode ? "code" : "blocks")
                + ", mainClass=" + compiledMainClass);
        building = true;
        setStatus(I18n.f("status.compiling", codeMode ? I18n.t("blocks.codeModeShort")
                : I18n.t("blocks.programShort")), StatusBar.Tone.RUNNING);
        updateActions();

        SwingWorker<JavaCompilerService.CompileResult, Void> worker = new SwingWorker<>() {
            @Override
            protected JavaCompilerService.CompileResult doInBackground() {
                try {
                    RunWorkspace.delete(currentRunDirectory);
                    Path runDir = RunWorkspace.create();
                    currentRunDirectory = runDir;
                    Path sourceDir = runDir.resolve("src");
                    Path classesDir = runDir.resolve("classes");
                    Files.createDirectories(sourceDir);
                    Path source = sourceDir.resolve(compiledSourceName);
                    Files.writeString(source, compiledCode, StandardCharsets.UTF_8);
                    return JavaCompilerService.compile(source, null, StandardCharsets.UTF_8, classesDir);
                } catch (IOException e) {
                    AppLog.error("Could not prepare compiled source", e);
                    return JavaCompilerService.CompileResult.fatal(
                            I18n.f("blocks.error.writeJava", friendlyMessage(e)));
                }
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
                if (codeVersion != version) {
                    AppLog.info("Compile result discarded because source changed while compiling");
                    bottomPanel.appendOutput(I18n.t("blocks.console.changedDuringCompile") + "\n",
                            BottomPanel.OutputKind.WARNING);
                    setStatus(I18n.t("blocks.status.changedDuringCompile"), StatusBar.Tone.INFO);
                    updateActions();
                    return;
                }
                handleCompileResult(result, thenRun, compiledMainClass);
            }
        };
        worker.execute();
    }

    private void handleCompileResult(JavaCompilerService.CompileResult result, boolean thenRun, String mainClass) {
        AppLog.info("Compile finished: success=" + result.success()
                + ", errors=" + result.errorCount()
                + ", warnings=" + result.warningCount()
                + ", elapsedMs=" + result.elapsedMs());
        bottomPanel.setProblems(result.diagnostics());
        applyPreviewDiagnostics(result.diagnostics());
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
            if (thenRun) {
                startRun(result.outputDir(), mainClass);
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

    private void applyPreviewDiagnostics(List<JavaCompilerService.DiagnosticInfo> diagnostics) {
        Set<Integer> errors = new java.util.HashSet<>();
        Set<Integer> warnings = new java.util.HashSet<>();
        if (diagnostics != null) {
            for (JavaCompilerService.DiagnosticInfo info : diagnostics) {
                if (info.line() < 1) {
                    continue;
                }
                if (info.kind() == JavaCompilerService.Kind.ERROR) {
                    errors.add((int) info.line());
                } else if (info.kind() == JavaCompilerService.Kind.WARNING) {
                    warnings.add((int) info.line());
                }
            }
        }
        if (codeMode) {
            manualEditor.setDiagnosticLines(errors, warnings);
        } else {
            codeEditor.setDiagnosticLines(errors, warnings);
        }
    }

    private void jumpToDiagnostic(JavaCompilerService.DiagnosticInfo info) {
        if (info == null) {
            return;
        }
        if (!codeMode && !codePanel.isVisible()) {
            setCodeVisible(true);
        }
        int line = (int) Math.max(1, info.line());
        int column = (int) Math.max(1, info.column());
        SwingUtilities.invokeLater(() -> {
            if (codeMode) {
                manualEditor.focusEditor();
                manualEditor.gotoPosition(line, column);
            } else {
                codeEditor.gotoPosition(line, column);
            }
            bottomPanel.selectProblemsTab();
        });
    }

    private Path programWorkingDirectory() {
        if (programPath != null) {
            Path parent = programPath.toAbsolutePath().getParent();
            if (parent != null && Files.isDirectory(parent)) {
                return parent;
            }
        }
        String last = settings.getLastDirectory();
        if (last != null && !last.isBlank()) {
            try {
                Path directory = Path.of(last);
                if (Files.isDirectory(directory)) {
                    return directory;
                }
            } catch (Exception ignored) {
                // 使用用户目录
            }
        }
        return Path.of(System.getProperty("user.home"));
    }

    private void startRun(Path outputDir, String mainClass) {
        if (outputDir == null) {
            AppLog.warn("Cannot run program: compile output directory is missing");
            bottomPanel.appendOutput(I18n.t("console.cannotRun") + "\n", BottomPanel.OutputKind.ERROR);
            setStatus(I18n.t("status.startFailed"), StatusBar.Tone.ERROR);
            updateActions();
            return;
        }
        bottomPanel.selectOutputTab();
        appendSection(I18n.f("console.section.run", programDisplayName()));
        Runner runner = new Runner();
        Runner.Listener listener = new Runner.Listener() {
            @Override
            public void onOutput(String text, boolean error) {
                SwingUtilities.invokeLater(() -> {
                    if (currentRunner == runner) {
                        bottomPanel.appendOutput(text, error ? BottomPanel.OutputKind.STDERR
                                : BottomPanel.OutputKind.OUTPUT);
                    }
                });
            }

            @Override
            public void onExit(int exitCode, boolean stopped) {
                SwingUtilities.invokeLater(() -> handleRunExit(runner, exitCode, stopped));
            }

            @Override
            public void onFailure(String message) {
                AppLog.warn("Runner failure: " + message);
                SwingUtilities.invokeLater(() -> {
                    if (currentRunner == runner) {
                        bottomPanel.appendOutput("\n" + message + "\n", BottomPanel.OutputKind.ERROR);
                    }
                });
            }
        };
        currentRunner = runner;
        try {
            runner.start(mainClass, programWorkingDirectory(), List.of(outputDir), listener);
        } catch (IOException e) {
            AppLog.error("Could not start program", e);
            currentRunner = null;
            bottomPanel.appendOutput(I18n.f("console.cannotStart", friendlyMessage(e)) + "\n",
                    BottomPanel.OutputKind.ERROR);
            setStatus(I18n.t("status.startFailed"), StatusBar.Tone.ERROR);
            bottomPanel.selectOutputTab();
            updateActions();
            return;
        }
        running = true;
        AppLog.info("Program started");
        bottomPanel.setRunning(true);
        bottomPanel.selectOutputTab();
        setStatus(I18n.f("status.running", programDisplayName()), StatusBar.Tone.RUNNING);
        updateActions();
    }

    private void handleRunExit(Runner runner, int exitCode, boolean stopped) {
        if (currentRunner != runner) {
            return;
        }
        currentRunner = null;
        running = false;
        AppLog.info("Program exited: code=" + exitCode + ", stopped=" + stopped);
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
        SwingUtilities.invokeLater(this::requestEditorFocus);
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

    private void stopProgram() {
        Runner runner = currentRunner;
        if (runner == null || !running) {
            return;
        }
        if (!bottomPanel.endsWithNewline()) {
            bottomPanel.appendOutput("\n", BottomPanel.OutputKind.OUTPUT);
        }
        AppLog.info("Program stop requested");
        bottomPanel.appendOutput(I18n.t("console.stopping") + "\n", BottomPanel.OutputKind.WARNING);
        setStatus(I18n.t("status.stopping"), StatusBar.Tone.INFO);
        runner.stop();
    }

    // ==================================================================
    // 帮助与快捷键
    // ==================================================================

    private void showShortcuts() {
        String[][] rows = {
                {I18n.t("blocks.menu.file.new"), I18n.t("help.key.new")},
                {I18n.t("blocks.menu.file.open"), I18n.t("help.key.open")},
                {I18n.t("menu.file.save"), I18n.t("help.key.save")},
                {I18n.t("menu.file.saveAs"), I18n.t("help.key.saveAs")},
                {I18n.t("menu.edit.undo") + " / " + I18n.t("menu.edit.redo"), I18n.t("blocks.help.key.undoRedo")},
                {I18n.t("blocks.menu.edit.duplicate"), I18n.t("blocks.help.key.duplicate")},
                {I18n.t("blocks.menu.edit.delete"), I18n.t("blocks.help.key.delete")},
                {I18n.t("blocks.menu.run.check"), I18n.t("help.key.compile")},
                {I18n.t("blocks.menu.run.run"), I18n.t("help.key.run")},
                {I18n.t("menu.build.stop"), I18n.t("help.key.stop")},
                {I18n.t("blocks.menu.view.palette"), I18n.t("help.key.project")},
                {I18n.t("blocks.menu.view.code"), I18n.t("help.key.outline")},
                {I18n.t("menu.view.showConsole"), I18n.t("help.key.console")},
                {I18n.t("menu.help.shortcuts"), I18n.t("help.key.shortcuts")}
        };
        JPanel panel = new JPanel(new java.awt.GridBagLayout());
        panel.setBackground(theme.surface);
        java.awt.GridBagConstraints gbc = new java.awt.GridBagConstraints();
        gbc.insets = new java.awt.Insets(4, 10, 4, 10);
        gbc.anchor = java.awt.GridBagConstraints.WEST;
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
        JLabel title = new JLabel(I18n.t("blocks.appTitle"));
        title.setFont(Ui.uiFont(Font.BOLD, 20));
        title.setForeground(theme.text);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(title);
        JLabel version = new JLabel(I18n.f("app.version", AppInfo.VERSION));
        version.setFont(Ui.uiFont(Font.PLAIN, 12));
        version.setForeground(theme.textSecondary);
        version.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(version);
        panel.add(Box.createVerticalStrut(6));
        JLabel author = new JLabel(I18n.t("blocks.about.author"));
        author.setFont(Ui.uiFont(Font.PLAIN, 12));
        author.setForeground(theme.accent);
        author.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(author);
        JLabel license = new JLabel(I18n.t("blocks.about.license"));
        license.setFont(Ui.uiFont(Font.PLAIN, 11));
        license.setForeground(theme.muted);
        license.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(license);
        panel.add(Box.createVerticalStrut(12));
        JLabel description = new JLabel(I18n.t("blocks.about.description"));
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

    // ==================================================================
    // 工具栏分隔线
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
