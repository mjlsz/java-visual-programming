package cn.javacn.editor.ui;

import cn.javacn.editor.core.FileSupport;
import cn.javacn.editor.i18n.I18n;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeWillExpandListener;
import javax.swing.tree.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

/**
 * 左侧项目面板：文件树、懒加载、双击打开、右键新建/重命名/删除、刷新和定位。
 */
public final class ProjectPanel extends JPanel {

    public interface Host {
        void openFileFromTree(Path file);

        void createJavaClassIn(Path folder);

        void createFileIn(Path folder);

        void createDirectoryIn(Path folder);

        void renamePath(Path path);

        void deletePath(Path path);

        void revealPath(Path path);

        void copyPath(Path path);

        void refreshProject();

        void openFolderDialog();

        void toggleShowAllFiles();

        boolean isShowAllFiles();
    }

    private static final Object PLACEHOLDER = new Object();

    private final Host host;
    private Theme theme;
    private final CardLayout cards = new CardLayout();
    private final JPanel cardPanel = new JPanel(cards);
    private final JLabel titleLabel = new JLabel(I18n.t("project.title"));
    private final JPanel headerPanel;
    private final FlatButton newClassButton;
    private final FlatButton refreshButton;
    private final FlatButton collapseButton;
    private final JLabel placeholderIcon = new JLabel();
    private final JLabel placeholderTitle = new JLabel(I18n.t("project.placeholderTitle"));
    private final JLabel placeholderHint = new JLabel();
    private final FlatButton openFolderButton;
    private final JPanel placeholder;
    private final JPanel placeholderText;
    private final FileTree tree;
    private final JScrollPane scrollPane;
    private FileTreeModel model;
    private FileNode rootNode;
    private Path projectRoot;

    public ProjectPanel(Theme theme, Host host) {
        super(new BorderLayout());
        this.theme = theme;
        this.host = host;
        setOpaque(true);
        setBackground(theme.sidebar);

        headerPanel = new JPanel();
        headerPanel.setLayout(new BoxLayout(headerPanel, BoxLayout.X_AXIS));
        headerPanel.setOpaque(true);
        headerPanel.setBackground(theme.sidebar);
        headerPanel.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 1, 0, theme.border),
                new EmptyBorder(0, 10, 0, 6)));
        headerPanel.setPreferredSize(new Dimension(180, 38));
        titleLabel.setFont(Ui.uiFont(Font.BOLD, 13));
        titleLabel.setForeground(theme.text);
        titleLabel.setAlignmentY(Component.CENTER_ALIGNMENT);
        newClassButton = new FlatButton(theme, "", Icons.Type.NEW_FILE, FlatButton.Style.GHOST).iconOnly(28);
        refreshButton = new FlatButton(theme, "", Icons.Type.REFRESH, FlatButton.Style.GHOST).iconOnly(28);
        collapseButton = new FlatButton(theme, "", Icons.Type.COLLAPSE, FlatButton.Style.GHOST).iconOnly(28);
        newClassButton.setToolTipText(I18n.t("project.tooltip.newClass"));
        refreshButton.setToolTipText(I18n.t("project.tooltip.refresh"));
        collapseButton.setToolTipText(I18n.t("project.tooltip.collapse"));
        newClassButton.addActionListener(e -> {
            if (projectRoot != null) {
                host.createJavaClassIn(projectRoot);
            }
        });
        refreshButton.addActionListener(e -> host.refreshProject());
        collapseButton.addActionListener(e -> collapseAll());
        for (FlatButton button : new FlatButton[]{newClassButton, refreshButton, collapseButton}) {
            button.setAlignmentY(Component.CENTER_ALIGNMENT);
        }
        headerPanel.add(titleLabel);
        headerPanel.add(Box.createHorizontalGlue());
        headerPanel.add(newClassButton);
        headerPanel.add(Box.createHorizontalStrut(2));
        headerPanel.add(refreshButton);
        headerPanel.add(Box.createHorizontalStrut(2));
        headerPanel.add(collapseButton);
        add(headerPanel, BorderLayout.NORTH);

        // ---------------- 占位页 ----------------
        placeholder = new JPanel(new GridBagLayout());
        placeholder.setOpaque(true);
        placeholder.setBackground(theme.sidebar);
        placeholderText = new JPanel();
        placeholderText.setOpaque(false);
        placeholderText.setLayout(new BoxLayout(placeholderText, BoxLayout.Y_AXIS));
        placeholderIcon.setAlignmentX(Component.CENTER_ALIGNMENT);
        placeholderTitle.setAlignmentX(Component.CENTER_ALIGNMENT);
        placeholderHint.setAlignmentX(Component.CENTER_ALIGNMENT);
        placeholderHint.setFont(Ui.uiFont(Font.PLAIN, 12));
        placeholderHint.setText("<html><div style='text-align:center;width:172px'>"
                + I18n.t("project.placeholderHint") + "</div></html>");
        placeholderTitle.setFont(Ui.uiFont(Font.BOLD, 14));
        placeholderTitle.setBorder(new EmptyBorder(10, 0, 6, 0));
        openFolderButton = new FlatButton(theme, I18n.t("project.placeholderButton"), Icons.Type.FOLDER_OPEN,
                FlatButton.Style.SECONDARY).withHeight(34).withPadding(13);
        openFolderButton.setAlignmentX(Component.CENTER_ALIGNMENT);
        openFolderButton.addActionListener(e -> host.openFolderDialog());
        placeholderText.add(placeholderIcon);
        placeholderText.add(placeholderTitle);
        placeholderText.add(placeholderHint);
        placeholderText.add(Box.createVerticalStrut(16));
        placeholderText.add(openFolderButton);
        placeholder.add(placeholderText);

        // ---------------- 文件树 ----------------
        tree = new FileTree();
        tree.setOpaque(true);
        tree.setBackground(theme.sidebar);
        tree.setForeground(theme.text);
        tree.setFont(Ui.uiFont(Font.PLAIN, 13));
        tree.setRowHeight(27);
        tree.setRootVisible(true);
        tree.setShowsRootHandles(true);
        tree.setToggleClickCount(2);
        tree.setBorder(BorderFactory.createEmptyBorder(4, 2, 4, 2));
        tree.setCellRenderer(new FileTreeRenderer());
        tree.setModel(new DefaultTreeModel(new DefaultMutableTreeNode("")));
        tree.addTreeWillExpandListener(new TreeWillExpandListener() {
            @Override
            public void treeWillExpand(TreeExpansionEvent event) {
                TreePath path = event.getPath();
                Object last = path.getLastPathComponent();
                if (last instanceof FileNode node && node.file.isDirectory() && !node.loaded) {
                    loadNode(node, true);
                }
            }

            @Override
            public void treeWillCollapse(TreeExpansionEvent event) {
            }
        });
        tree.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    TreePath path = tree.getPathForLocation(e.getX(), e.getY());
                    if (path != null && path.getLastPathComponent() instanceof FileNode node && !node.file.isDirectory()) {
                        host.openFileFromTree(node.file.toPath());
                    }
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                maybeShowPopup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                maybeShowPopup(e);
            }
        });
        installTreeKeys();

        scrollPane = new JScrollPane(tree);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setViewportBorder(null);
        scrollPane.getViewport().setBackground(theme.sidebar);
        scrollPane.setBackground(theme.sidebar);
        Ui.styleScrollBars(scrollPane, theme);

        cardPanel.add(placeholder, "empty");
        cardPanel.add(scrollPane, "tree");
        add(cardPanel, BorderLayout.CENTER);
        updateHeaderButtons();
        applyTheme(theme);
        showPlaceholder();
    }

    private void installTreeKeys() {
        InputMap inputMap = tree.getInputMap(JComponent.WHEN_FOCUSED);
        ActionMap actionMap = tree.getActionMap();
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "open-project-node");
        actionMap.put("open-project-node", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                TreePath path = tree.getSelectionPath();
                if (path == null || !(path.getLastPathComponent() instanceof FileNode node)) {
                    return;
                }
                if (node.file.isDirectory()) {
                    if (tree.isExpanded(path)) {
                        tree.collapsePath(path);
                    } else {
                        tree.expandPath(path);
                    }
                } else {
                    host.openFileFromTree(node.file.toPath());
                }
            }
        });
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0), "rename-project-node");
        actionMap.put("rename-project-node", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                Path path = selectedPath();
                if (path != null) {
                    host.renamePath(path);
                }
            }
        });
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "delete-project-node");
        actionMap.put("delete-project-node", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                Path path = selectedPath();
                if (path != null) {
                    host.deletePath(path);
                }
            }
        });
    }

    private Path selectedPath() {
        TreePath path = tree.getSelectionPath();
        if (path != null && path.getLastPathComponent() instanceof FileNode node) {
            return node.file.toPath().toAbsolutePath().normalize();
        }
        return null;
    }

    private void maybeShowPopup(MouseEvent e) {
        if (!e.isPopupTrigger() || projectRoot == null) {
            return;
        }
        TreePath path = tree.getPathForLocation(e.getX(), e.getY());
        FileNode target = null;
        if (path != null && path.getLastPathComponent() instanceof FileNode node) {
            target = node;
            tree.setSelectionPath(path);
        } else if (rootNode != null) {
            target = rootNode;
            tree.clearSelection();
        }
        if (target == null) {
            return;
        }
        JPopupMenu menu = buildContextMenu(target);
        menu.show(e.getComponent(), e.getX(), e.getY());
    }

    private JPopupMenu buildContextMenu(FileNode node) {
        JPopupMenu menu = new JPopupMenu();
        menu.setBackground(theme.surface);
        menu.setForeground(theme.text);
        menu.setBorder(BorderFactory.createLineBorder(theme.borderStrong));
        menu.setFont(Ui.uiFont(Font.PLAIN, 13));
        Path path = node.file.toPath().toAbsolutePath().normalize();
        if (node.file.isDirectory()) {
            menu.add(menuItem(I18n.t("project.menu.newClass"), () -> host.createJavaClassIn(path)));
            menu.add(menuItem(I18n.t("project.menu.newFile"), () -> host.createFileIn(path)));
            menu.add(menuItem(I18n.t("project.menu.newFolder"), () -> host.createDirectoryIn(path)));
            menu.addSeparator();
            menu.add(menuItem(I18n.t("project.menu.collapseAll"), this::collapseAll));
            menu.add(menuItem(host.isShowAllFiles() ? I18n.t("project.menu.textOnly") : I18n.t("project.menu.showAll"),
                    host::toggleShowAllFiles));
            menu.addSeparator();
            menu.add(menuItem(I18n.t("project.menu.openInExplorer"), () -> host.revealPath(path)));
            menu.add(menuItem(I18n.t("project.menu.copyPath"), () -> host.copyPath(path)));
            menu.addSeparator();
            menu.add(menuItem(I18n.t("project.menu.refresh"), host::refreshProject));
        } else {
            menu.add(menuItem(I18n.t("project.menu.open"), () -> host.openFileFromTree(path)));
            menu.addSeparator();
            menu.add(menuItem(I18n.t("project.menu.rename"), () -> host.renamePath(path)));
            menu.add(menuItem(I18n.t("project.menu.delete"), () -> host.deletePath(path)));
            menu.addSeparator();
            menu.add(menuItem(I18n.t("project.menu.reveal"), () -> host.revealPath(path)));
            menu.add(menuItem(I18n.t("project.menu.copyPath"), () -> host.copyPath(path)));
            menu.addSeparator();
            menu.add(menuItem(I18n.t("project.menu.refresh"), host::refreshProject));
        }
        stylePopup(menu);
        return menu;
    }

    private JMenuItem menuItem(String text, Runnable action) {
        JMenuItem item = new JMenuItem(text);
        item.setFont(Ui.uiFont(Font.PLAIN, 13));
        item.setBackground(theme.surface);
        item.setForeground(theme.text);
        item.addActionListener(e -> action.run());
        return item;
    }

    private static void stylePopup(JPopupMenu menu) {
        for (Component component : menu.getComponents()) {
            if (component instanceof JMenuItem item && !(component instanceof JSeparator)) {
                item.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
                item.setFont(Ui.uiFont(Font.PLAIN, 13));
            }
        }
    }

    // ------------------------------------------------------------------
    // 数据加载
    // ------------------------------------------------------------------

    private static final class FileNode extends DefaultMutableTreeNode {
        final File file;
        boolean loaded;

        FileNode(File file) {
            super(file);
            this.file = file;
        }
    }

    private static final class PlaceholderNode extends DefaultMutableTreeNode {
        PlaceholderNode() {
            super(PLACEHOLDER);
            setAllowsChildren(false);
        }
    }

    private static final class FileTreeModel extends DefaultTreeModel {
        FileTreeModel(FileNode root) {
            super(root);
        }
    }

    private Comparator<File> fileComparator() {
        Collator collator = Collator.getInstance(Locale.CHINA);
        return (a, b) -> {
            if (a.isDirectory() != b.isDirectory()) {
                return a.isDirectory() ? -1 : 1;
            }
            int result = collator.compare(a.getName(), b.getName());
            if (result != 0) {
                return result;
            }
            return a.getName().compareTo(b.getName());
        };
    }

    /**
     * 立即加载某个文件夹节点的直接子项，并给子文件夹添加占位节点。
     */
    private void loadNodeNow(FileNode node) {
        if (node.loaded || !node.file.isDirectory()) {
            return;
        }
        node.removeAllChildren();
        File[] children = node.file.listFiles();
        if (children != null) {
            Arrays.sort(children, fileComparator());
            boolean showAll = host != null && host.isShowAllFiles();
            for (File child : children) {
                if (child.isDirectory()) {
                    if (FileSupport.isExcludedDirectory(child.toPath())) {
                        continue;
                    }
                } else {
                    if (!showAll && !FileSupport.isSupportedTextFile(child.toPath())) {
                        continue;
                    }
                }
                FileNode childNode = new FileNode(child);
                node.add(childNode);
                if (child.isDirectory()) {
                    childNode.add(new PlaceholderNode());
                } else {
                    childNode.loaded = true;
                }
            }
        }
        node.loaded = true;
    }

    private void loadNode(FileNode node, boolean notify) {
        if (node.loaded || !node.file.isDirectory()) {
            return;
        }
        loadNodeNow(node);
        if (notify && model != null) {
            model.nodeStructureChanged(node);
        }
    }

    private void ensureLoaded(FileNode node) {
        if (node != null && node.file.isDirectory() && !node.loaded) {
            loadNodeNow(node);
            if (model != null) {
                model.nodeStructureChanged(node);
            }
        }
    }

    private FileNode findChild(FileNode parent, String name) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            Object child = parent.getChildAt(i);
            if (child instanceof FileNode node && node.file.getName().equalsIgnoreCase(name)) {
                return node;
            }
        }
        return null;
    }

    private FileNode findNode(Path target) {
        if (projectRoot == null || rootNode == null || target == null) {
            return null;
        }
        Path normalized = target.toAbsolutePath().normalize();
        if (!normalized.startsWith(projectRoot)) {
            return null;
        }
        if (normalized.equals(projectRoot)) {
            return rootNode;
        }
        Path relative = projectRoot.relativize(normalized);
        FileNode current = rootNode;
        int index = 0;
        for (Path part : relative) {
            index++;
            ensureLoaded(current);
            FileNode child = findChild(current, part.toString());
            if (child == null) {
                return null;
            }
            current = child;
        }
        return current;
    }

    private void buildTree(Path root, Collection<Path> expanded, Path selected) {
        projectRoot = root.toAbsolutePath().normalize();
        rootNode = new FileNode(projectRoot.toFile());
        loadNodeNow(rootNode);
        model = new FileTreeModel(rootNode);
        tree.setModel(model);
        TreePath rootPath = new TreePath(rootNode.getPath());
        tree.expandPath(rootPath);

        if (expanded != null) {
            List<Path> paths = new ArrayList<>(expanded);
            paths.sort(Comparator.comparingInt(Path::getNameCount));
            for (Path dir : paths) {
                if (dir != null && !dir.equals(projectRoot) && dir.startsWith(projectRoot)) {
                    expandDirectory(dir);
                }
            }
        }
        if (selected != null) {
            FileNode node = findNode(selected);
            if (node != null && node != rootNode) {
                TreePath path = new TreePath(node.getPath());
                tree.setSelectionPath(path);
                tree.scrollPathToVisible(path);
            }
        }
    }

    private void expandDirectory(Path directory) {
        if (projectRoot == null || rootNode == null || directory.equals(projectRoot)) {
            return;
        }
        Path relative = projectRoot.relativize(directory);
        FileNode current = rootNode;
        for (Path part : relative) {
            ensureLoaded(current);
            FileNode child = findChild(current, part.toString());
            if (child == null || !child.file.isDirectory()) {
                return;
            }
            TreePath path = new TreePath(child.getPath());
            tree.expandPath(path);
            current = child;
        }
        ensureLoaded(current);
    }

    // ------------------------------------------------------------------
    // 对外接口
    // ------------------------------------------------------------------

    public boolean setProject(Path root) {
        if (root == null || !Files.isDirectory(root)) {
            return false;
        }
        Path normalized = root.toAbsolutePath().normalize();
        buildTree(normalized, Collections.emptyList(), null);
        cards.show(cardPanel, "tree");
        updateHeaderButtons();
        tree.revalidate();
        repaint();
        return true;
    }

    public void clearProject() {
        projectRoot = null;
        rootNode = null;
        model = null;
        tree.setModel(new DefaultTreeModel(new DefaultMutableTreeNode("")));
        showPlaceholder();
        updateHeaderButtons();
    }

    private void showPlaceholder() {
        cards.show(cardPanel, "empty");
    }

    public Path getProjectRoot() {
        return projectRoot;
    }

    public void refresh() {
        if (projectRoot == null || !Files.isDirectory(projectRoot)) {
            return;
        }
        TreePath rootPath = new TreePath(rootNode.getPath());
        List<Path> expanded = new ArrayList<>();
        Enumeration<TreePath> enumeration = tree.getExpandedDescendants(rootPath);
        if (enumeration != null) {
            while (enumeration.hasMoreElements()) {
                TreePath path = enumeration.nextElement();
                if (path.getLastPathComponent() instanceof FileNode node) {
                    expanded.add(node.file.toPath().toAbsolutePath().normalize());
                }
            }
        }
        Path selected = selectedPath();
        buildTree(projectRoot, expanded, selected);
        cards.show(cardPanel, "tree");
        updateHeaderButtons();
        repaint();
    }

    public void reveal(Path file) {
        if (file == null || projectRoot == null) {
            return;
        }
        FileNode node = findNode(file);
        if (node == null) {
            return;
        }
        TreePath path = new TreePath(node.getPath());
        tree.setSelectionPath(path);
        tree.scrollPathToVisible(path);
        tree.repaint();
    }

    public void collapseAll() {
        if (projectRoot == null || rootNode == null) {
            return;
        }
        TreePath rootPath = new TreePath(rootNode.getPath());
        List<TreePath> expanded = Collections.list(tree.getExpandedDescendants(rootPath));
        expanded.sort((a, b) -> Integer.compare(b.getPathCount(), a.getPathCount()));
        for (TreePath path : expanded) {
            if (path.getPathCount() > rootPath.getPathCount()) {
                tree.collapsePath(path);
            }
        }
        tree.expandPath(rootPath);
    }

    private void updateHeaderButtons() {
        boolean enabled = projectRoot != null;
        newClassButton.setEnabled(enabled);
        refreshButton.setEnabled(enabled);
        collapseButton.setEnabled(enabled);
    }

    public void focusTree() {
        tree.requestFocusInWindow();
    }

    // ------------------------------------------------------------------
    // 主题与渲染
    // ------------------------------------------------------------------

    public void applyTheme(Theme newTheme) {
        this.theme = newTheme;
        setBackground(newTheme.sidebar);
        headerPanel.setBackground(newTheme.sidebar);
        headerPanel.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 1, 0, newTheme.border),
                new EmptyBorder(0, 10, 0, 6)));
        titleLabel.setForeground(newTheme.text);
        newClassButton.setTheme(newTheme);
        refreshButton.setTheme(newTheme);
        collapseButton.setTheme(newTheme);
        openFolderButton.setTheme(newTheme);
        placeholder.setBackground(newTheme.sidebar);
        placeholderTitle.setForeground(newTheme.text);
        placeholderHint.setForeground(newTheme.textSecondary);
        placeholderIcon.setIcon(Icons.of(Icons.Type.FOLDER_OPEN, newTheme.accent, 42));
        tree.setBackground(newTheme.sidebar);
        tree.setForeground(newTheme.text);
        scrollPane.getViewport().setBackground(newTheme.sidebar);
        scrollPane.setBackground(newTheme.sidebar);
        Ui.styleScrollBars(scrollPane, newTheme);
        tree.repaint();
        repaint();
    }

    private String displayName(File file) {
        String name = file.getName();
        if (name == null || name.isEmpty()) {
            return file.getPath();
        }
        return name;
    }

    private final class FileTree extends JTree {
        @Override
        public String getToolTipText(MouseEvent event) {
            TreePath path = getPathForLocation(event.getX(), event.getY());
            if (path != null && path.getLastPathComponent() instanceof FileNode node) {
                return node.file.getAbsolutePath();
            }
            return null;
        }
    }

    private final class FileTreeRenderer extends DefaultTreeCellRenderer {
        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected, boolean expanded,
                                                      boolean leaf, int row, boolean hasFocus) {
            super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, hasFocus);
            if (!(value instanceof FileNode node)) {
                return this;
            }
            File file = node.file;
            boolean directory = file.isDirectory();
            boolean java = !directory && FileSupport.isJavaFile(file.toPath());
            setText(displayName(file));
            setFont(Ui.uiFont(directory ? Font.BOLD : Font.PLAIN, 13));
            Icons.Type iconType = directory
                    ? (expanded ? Icons.Type.FOLDER_OPEN : Icons.Type.FOLDER)
                    : (java ? Icons.Type.JAVA : Icons.Type.FILE);
            Color iconColor = directory ? theme.warning : java ? theme.accent : theme.textSecondary;
            setIcon(Icons.of(iconType, iconColor, 17));
            setBorder(new EmptyBorder(0, 4, 0, 4));
            setOpaque(true);
            if (selected) {
                setBackground(theme.accentSoft);
                setForeground(theme.text);
            } else {
                setBackground(theme.sidebar);
                setForeground(theme.text);
            }
            setToolTipText(file.getAbsolutePath());
            return this;
        }
    }
}
