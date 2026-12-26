# 架构说明

本文面向维护者，说明 Java 图形化编程的内部结构、数据流和生产运行边界。

## 1. 入口与界面

- `cn.javacn.editor.Main` 是唯一生产入口。它解析命令行文件参数，初始化 `AppLog` 和全局异常处理，清理过期运行目录，然后在 EDT 启动界面。
- 默认主窗口是 `ui.BlocksFrame`（积木/代码双模式）。`--code-editor` 可启动开发用的旧版 `ui.MainFrame` 编辑器，不进入主界面菜单。
- `cn.javacn.editor.ui` 包负责菜单、工具栏、画布、积木绘制、字段编辑、对话框和主题。界面只依赖 Swing 与 JDK，不依赖第三方 UI 库。
- `i18n.I18n` 在 `zh` / `en` 两套 properties 中加载文案；切换语言时重建主窗口并保留项目树、手写代码、未保存标记和模式。

## 2. 积木与代码

- `blocks.Block` 是积木树节点：类型、字段、值输入、语句主体和 `else` 分支。
- `blocks.BlockType` / `BlockFactory` 定义内置积木、字段/输入模式和默认程序。
- `blocks.BlockCodeGenerator` 把积木树生成为可编译的 Java 源码（`Main` 类、统一 `Map<String,Object>` 变量、标准 import 和辅助方法）。
- `blocks.JavaToBlocks` 使用 JDK 编译器树 API 解析代码模式的 `main` 方法体，把可识别模式还原为积木，其他合法语句/表达式保留为自定义 Java 积木；它对顶层 class/import/main 签名做白名单校验，防止静默丢弃代码。
- `blocks.BlockProjectIO` 读写 `.jblocks` JSON（`MiniJson`）。文档格式版本为 1，保存路径使用原子替换。
- 积木画布的拖拽、嵌套、撤销/重做、字段编辑和渲染在 `BlockCanvas`、`BlockPalette`、`BlockRenderer` 中；它们通过 `setOnChange` 回调更新生成代码和脏状态。

## 3. 编译与运行

- `core.JavaCompilerService` 使用进程内的 `javax.tools.JavaCompiler`，将诊断信息以中/英文返回给底部“问题”页。编译选项包含 `-encoding` 和 `-proc:none`。
- 编译输出不是项目目录，而是 `core.RunWorkspace` 创建的 `%LOCALAPPDATA%\JavaVisualProgramming\blocks-run\run-*` 唯一目录。每次编译前清理上一次会话目录；启动时清理 7 天前的遗留目录。
- `core.Runner` 启动独立的 `javaw.exe` 子进程（找不到时回退 `java`），使用 UTF-8 管道连接标准输入/输出/错误，并在后台线程读取输出。停止时先优雅终止，再对进程树中仍存活的子进程强制终止；退出应用时同步等待停止，避免残留。
- 程序运行时界面禁止再次检查/运行；`currentRunner` 和 `running` 使 GUI 状态与子进程生命周期对应。
- `core.JavaLanguage` 负责手写代码的主类/包/嵌套类检测；代码模式写入的临时源文件由该检测结果决定，支持多顶层类和嵌套 main 类型。

## 4. 持久化与诊断

- `core.FileSupport`：文件编码识别（UTF-8/UTF-16/GB18030 回退）、换行规范化、大小限制和 `writeAtomic`（临时文件 + 文件通道刷盘 + 原子移动）。
- 设置：`%APPDATA%\JavaVisualProgramming\settings.properties`。读取容错（损坏的设置回退默认值并记日志），保存原子写入。
- 日志：`%LOCALAPPDATA%\JavaVisualProgramming\logs\app.log`，由 `AppLog` 同步追加，单文件约 2 MB 后轮转为 `.1`…`.5`；可用系统属性 `javacn.logDir`、`javacn.log.maxBytes`、`javacn.log.maxBackups` 覆盖（用于诊断或测试）。
- 未捕获异常：`core.AppLog` 记录完整栈；`ui.ErrorReporting` 在非关闭状态下显示错误对话框并指向日志路径。EDT 启动失败会同步提示后退出。
- 诊断信息由“帮助 → 复制诊断信息”复制到剪贴板；“帮助 → 打开日志文件夹”打开日志目录。

## 5. 版本与构建

- 版本单一来源：`resources/version.properties`。`AppInfo` 在运行时读取；`build.ps1` 读取同一文件写入 JAR 清单（`Implementation-Version`）、`jpackage --app-version` 和关于对话框。
- `build.ps1`：编译 `src`（`--release 17`）、复制 `resources`、生成带元数据的 JAR、必要时用 `jpackage` 生成 Windows app-image、复制文档/许可/示例、压缩发行 ZIP 并生成 `dist\SHA256SUMS.txt`。
- 打包运行时收集 `java --list-modules` 中的 JDK 模块（排除实验性 `jdk.incubator.*` 和仅用于打包的 `jdk.jlink`、`jdk.jpackage`），以支持代码模式访问标准 JDK API。JDK 24 及以上的 Temurin JDK 不提供 jmods，`jlink` 从运行时镜像链接时不能包含 `jdk.jlink`，而 `jdk.jpackage` 又依赖它。
- Windows JDK 启动器按系统 ANSI 代码页转换命令行参数（JDK-8368853）。为避免英文 CI runner 的 CP1252 损坏中文，`build.ps1` 在 `jpackage` 阶段使用 ASCII 内部名 `JavaVisualProgramming` 和英文文件元数据，生成后把应用目录、启动器和 `.cfg` 重命名为 `Java图形化编程`，并同步 `.jpackage.xml` 中的主启动器名；界面、README、AUTHORS 与关于对话框继续使用中文署名。
- 构建产物不提交到 Git（见 `.gitignore`）；源码仓库保留可复现的构建脚本、版本文件、测试与文档。

## 6. 测试

- `scripts/test.ps1` 统一编译并运行测试。默认执行无界面测试；`-IncludeUi` 追加需要 Windows 桌面与 Robot 的界面回归。
- `test-src` 同时包含积木/代码转换、编译与运行、JDK 运行时 API、进程生命周期和 UI 交互探针。测试进程有独立用户数据目录、日志目录、进程超时和测试运行目录。
- GitHub Actions CI 运行无界面测试、完整 Windows 打包，并通过 `scripts/verify-packaged-runtime.ps1` 在 ASCII 路径副本中再次运行生产冒烟与 JDK 运行时 API 探针（避免 JDK-8368853 破坏中文路径类参数）。推送 `v*` 标签的 Release 工作流完成同样的验证后生成源码归档、校验和与草稿 GitHub Release，等待签名和人工发布。

## 7. 安全边界

- 这是本地编程环境，不是沙箱；用户程序与当前用户同权限，详见 [SECURITY.md](../SECURITY.md)。
- 编译器禁止注解处理器；项目文件有大小/深度/版本约束；设置文件读取容错；没有遥测或自动联网组件。
- 发布包的 Authenticode 签名需要外部证书，目前未签名；签名和安装器属于发布前置条件，详见 [PRODUCTION_READINESS.md](PRODUCTION_READINESS.md)。

## 8. 兼容性与约束

- 目标平台：Windows 10/11 x64；应用以 Java 17 字节码发布，随包运行时为 JDK 25。
- 界面代码仍以 Swing 为主，`BlocksFrame` 较大；后续若继续重构，应保持测试可观察的菜单/字段编辑和项目格式兼容。
- 旧版 `MainFrame` 仅为开发入口保留；生产主入口和主要测试面是 `BlocksFrame`。
