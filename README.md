# Java 图形化编程 / Java Visual Programming

[![Windows CI](https://github.com/mjlsz/java-visual-programming/actions/workflows/ci.yml/badge.svg)](https://github.com/mjlsz/java-visual-programming/actions/workflows/ci.yml)

> **作者：小雨　·　QQ：1472477891**

> 当前版本：**1.1.1**　·　源码仓库：<https://github.com/mjlsz/java-visual-programming>

面向 Windows 的**积木式 Java 图形化编程环境**。从左侧拖拽积木并在画布中组合程序，右侧实时生成可编译、可运行的 Java 源码；也可以切换到 **Java 代码模式**直接手写或修改 Java 代码，再把代码转换回积木。程序内自带编译器和 JDK 运行时，可直接运行并交互输入。界面、积木标签、菜单、提示与内置示例均支持**简体中文 / English**。

![中文示例界面](screenshots/zh-sample.png)

> 工具栏中间的 **积木 / 代码** 按钮可在积木编程和可编辑 Java 源码之间切换；详细说明见下文「Java 代码模式（手改）」和「Java 代码转积木」。

## 快速开始

1. 解压 `JavaVisualProgramming-Windows-x64.zip`。
2. 双击文件夹中的 `Java图形化编程.exe`。
3. 首次启动会显示一个可立即运行的示例程序：`当程序开始 → 打印 “你好，世界！”`。
4. 按 `F5`，或者点击工具栏的 **运行**，即可编译并运行；结果显示在下方“输出”区域。

应用程序自带 Java 运行时，**不需要另外安装 JDK 或 JRE**。当前构建是未签名的 Windows 应用；如果 Windows 第一次启动时出现 SmartScreen 提示，请选择“更多信息”→“仍要运行”。

> 运行环境：Windows 10 / 11 x64。内置运行时包含 JDK 25 的可链接模块（排除实验性 incubator，以及仅在打包阶段使用的 `jdk.jlink`、`jdk.jpackage`）；应用本身以 `--release 17` 构建，积木/手写代码由内置 JDK 编译器编译。

## 下载与发布

- 官方 Windows 便携包发布在 [GitHub Releases](https://github.com/mjlsz/java-visual-programming/releases)；在 Windows CI 的 Actions 页面也可以下载未发布的分支构建 Artifacts。
- 推送形如 `v1.1.0` 的 Git 标签会触发 Release 工作流：校验版本、运行无界面测试、构建 Windows 应用、在打包运行时中验证，并上传 Windows ZIP、JAR、源码归档和 `SHA256SUMS.txt`，创建**草稿 Release**；完成代码签名与核对后再发布。
- 当前发布包是**未签名的便携 ZIP**，没有 MSI/EXE 安装器。下载后请核对 `SHA256SUMS.txt`；正式分发前应由持证维护者完成 Authenticode 签名。详见 [docs/PRODUCTION_READINESS.md](docs/PRODUCTION_READINESS.md)。
- 排查问题时可从 **帮助 → 打开日志文件夹** 获取日志，或使用 **帮助 → 复制诊断信息**；报告安全问题时请先阅读 [SECURITY.md](SECURITY.md)。

## 界面

- **左侧积木面板**：按“输出 / 输入 / 变量 / 控制 / 运算 / Java 代码”分类。把积木拖到中间画布；语句积木可以放到“当程序开始”的主程序中，也可以放进“重复 / 如果否则 / 当……时重复”的嵌套积木体中。
- **中间积木画布**：支持拖拽、嵌套、重排、删除、右键菜单、撤销/重做。积木之间的缝隙会显示插入位置。
- **右侧 Java 代码预览**（积木模式）：根据积木实时生成，只读，可点击“复制代码”复制。生成代码使用标准 Java 语法和 Swing 弹窗。
- **下方输出面板**：显示编译信息、程序输出、错误信息和运行结束状态。右侧“标准输入”用于向正在运行的程序发送一行输入。
- **工具栏与菜单**：新建、打开、保存、撤销/重做、检查、运行、停止、**积木 / 代码** 模式切换、面板显示开关、界面语言和深色主题。

![English UI](screenshots/en-sample.png)

## 积木使用

### 运行方式

- 语句积木（如“打印”“设置变量”“重复”）拖到画布的积木栈中；空的积木体有“拖入积木”提示。
- 值表达式积木（如“变量”“文本”“数字”“算术”）拖到其他积木上的白色值插槽中；插槽已存在表达式时会被替换。
- 在积木面板中双击语句积木，可以直接把它追加到主程序末尾。
- 点击积木内的白色输入框可编辑文本或整数，点击带箭头的字段可打开下拉选项。
- 选中积木后按 `Delete` 或右键选择“删除积木”。右键菜单还提供复制、上移、下移和清空工作区。
- 支持 `Ctrl+Z` / `Ctrl+Y` 撤销和重做。

### 内置积木

| 分类 | 积木 |
| --- | --- |
| 输出 | 打印（到控制台）、弹窗显示 |
| 输入 | 读取控制台一行并存入变量、弹窗询问并存入变量 |
| 变量 | 设置变量、变量取值 |
| 控制 | 如果 / 否则、重复指定次数、当条件成立时重复、`for` 循环、`break`、`continue` |
| 运算 | 数字、文本、真/假、算术（`+ - * / %`）、比较、并且/或者、取反、随机数、连接文本 |
| Java 代码 | 自定义 Java 语句、自定义 Java 表达式 |

变量由生成程序用 `Map<String, Object>` 保存，所以同一个变量既可以保存文本、整数，也可以保存布尔值；数值转换、除法/取模除数为零、空插槽等情况都做了容错。

`for` 积木的三个字段直接填写 Java 代码（默认是 `int i = 0`、`i < 10`、`i++`），字段末尾多余的分号会自动去掉。它声明的循环变量是 Java 原生变量，不在积木的变量表中；循环体内要使用该变量时，请使用自定义 Java 语句/表达式积木或代码模式。自定义 Java 语句/表达式积木也会把字段内容原样插入生成的 Java；语句请自行写分号。

## Java 代码模式（手改）

点击工具栏的 **代码** 按钮（或 **视图 → Java 代码模式**），中间工作区会切换成完整、可编辑的 Java 代码编辑器。首次进入时会以当前积木生成的代码作为初始内容，之后可以手动输入、修改任意 Java 语法和 JDK 标准库 API。

![Java 代码编辑模式](screenshots/zh-code.png)

- 编辑器支持语法高亮、自动缩进、括号配对、撤销/重做和代码补全（Java 关键字、常用类型、`if` / `for` / `while` / `switch` / `try` / 类和方法模板等）。
- 代码模式下按 `F9` 检查、`F5` 运行当前手写 Java 代码；“问题”页的错误和警告双击可跳转到代码中的对应行列。
- 应用会自动识别包名、任意名称的顶层 `public` 类、多个顶层类以及嵌套主类，并启动包含 `public static void main(String[] args)` 的类。手写代码至少需要保留一个可运行的主类。
- 编辑模式和手改代码与项目一起保存；工具栏、视图菜单会显示当前模式，**返回积木** 不会丢弃手改代码。
- 首次进入代码模式后，如果只是查看生成的代码而没有手改，回到积木模式修改积木后再进入代码模式会自动刷新；一旦手动改过代码，就会保留手改内容。
- “用积木生成”会用当前积木程序重新生成 Java 并替换手改内容，执行前会先确认；“复制代码”仍用于复制积木模式下生成的代码。
- 代码模式与积木模式来回切换不会丢失手改代码；语言切换、主题切换同样会保留。
- 关于“所有 Java 命令”：JDK 有数千个类和方法，逐个做成积木并不现实。本版本在积木中补充了 `for`、`break`、`continue` 和自定义 Java 语句/表达式积木，同时用代码模式开放完整 Java 语法和标准库；任何没有内置成积木的语句或表达式，都可以在自定义 Java 语句/表达式积木中手写，类、方法等顶层结构和完整程序则切换到代码模式编写。

## Java 代码转积木

在代码模式工具栏点击 **转换为积木**。应用会解析当前手写的 Java 源码，把 `main` 方法内部的语句和表达式还原成积木，然后切回积木画布并把程序标记为未保存。

- 能识别的模式会还原为对应积木：打印、弹窗显示/询问、控制台输入、变量读写、`if/else`、`repeat`、`while`、`for`、`break`、`continue`、算术、比较、逻辑、文本连接、随机数等。
- 语法合法但暂无专用积木的语句/表达式，会保留为 **自定义 Java 语句 / 表达式** 积木。多行片段会压缩成单行并去掉注释，以便在积木字段中编辑；文本块（`"""..."""`）保留原样。
- 转换只处理 `main` 方法体，生成的积木类名统一为 `Main`。当前支持范围：
  - 只有一个顶层 `class`，且没有类注解、泛型参数、`extends` 或 `implements`；
  - 有 `public static void main(String[] args)`（也支持 `String... args`），且 `main` 不声明 `throws`；
  - 没有 `package`；
  - 只使用积木模板的 import：`java.util.HashMap`、`java.util.Map`、`java.util.Objects`、`java.util.Scanner`、`javax.swing.JOptionPane`，或 `java.util.*`、`javax.swing.*`；
  - 除 `main` 外只有模板的 `vars` 字段和 `toDouble/toInt/toBool/eq/div/mod` 辅助方法；额外的字段、方法、构造方法、初始化块、嵌套类型和额外的顶层类型会被拒绝。
- 额外的 import、类、方法等不会被静默丢弃：转换会提示无法转换并保留当前积木。`main` 中如果要用其他 JDK 类型，请使用全限定名（例如 `java.sql.Date`），或继续留在代码模式下编写。
- 模板自带的 `vars` 字段和辅助方法会由积木代码重新生成，对它们所做的修改不会被保留。
- 如果画布里已有积木，转换前会确认是否替换；手写 Java 源码会保留在代码模式中。语法错误会显示行列位置并保持当前积木不变。
- 完整 Java 程序中的 `package`、多个类/方法和任意顶层结构不适合全部映射为积木，建议继续使用代码模式。

## 生成代码与运行

- **检查**（`F9`）：只编译当前模式（积木或手写代码）的 Java，不运行。
- **运行**（`F5`）：编译并运行；正在运行或编译时不能再次运行。
- **停止**（`Shift+F5`）：结束正在运行的程序（也适用于被弹窗或死循环阻塞的程序）。
- 运行中的程序使用单独的 `javaw` 子进程，不会弹出额外的黑色控制台窗口；输出和标准输入通过管道与主程序连接。
- 编译错误、警告会进入“问题”页；双击可定位到当前代码编辑器中的对应行列。
- 积木模式生成的 Java 类名为 `Main`。代码模式会自动使用手写代码中的主类名。
- 手写代码使用随应用打包的 JDK 25 编译器，因此可以直接使用该 JDK 支持的 Java 语法和标准库 API。

![深色主题](screenshots/zh-dark.png)

## 示例程序

- **文件 → 打开示例积木程序**：打开当前语言的内置问候示例（“当程序开始”、询问名字、设置问候变量、弹窗显示、重复打印、如果否则）。
- `examples/` 目录中提供四个可直接打开的积木项目：
  - `greeting-zh.jblocks` / `greeting-en.jblocks`
  - `guess-number-zh.jblocks` / `guess-number-en.jblocks`：猜数字控制台小游戏，演示随机数、循环、输入和条件判断。
- 猜数字示例运行后，在“标准输入”中输入 1–10 的整数并发送，直到猜中；程序会输出结果并退出。

## 文件与设置

- 积木项目扩展名为 `.jblocks`，使用 UTF-8 编码、可读的 JSON 结构；其中同时保存积木树、手改 Java 代码和当前编辑模式。项目文件最大 16 MB，并校验格式版本与 JSON 嵌套深度。
- **文件 → 保存 / 另存为 / 打开** 用于管理项目；保存、打开和退出时会提示未保存更改。
- 切换语言、主题或显示/隐藏面板不会丢失当前积木程序；切换语言和主题时保留未保存状态。
- 保存项目、设置以及代码模式的编辑文件时，会先写入同目录临时文件并刷盘，再原子替换目标文件，避免异常退出留下半写入文件。损坏的设置文件会回退到默认值并写入日志。
- 设置保存到 `%APPDATA%\JavaVisualProgramming\settings.properties`。
- 生成的临时源码和类文件位于 `%LOCALAPPDATA%\JavaVisualProgramming\blocks-run\run-*`；每次编译使用独立目录，应用退出时会清理当前会话目录，过期遗留目录会在下次启动时清理。

## 诊断、安全与隐私

- 程序遇到未捕获异常或启动失败时，会先写入日志，再显示包含日志路径的错误对话框；后台编译/运行失败也会记录到日志。
- 日志位于 `%LOCALAPPDATA%\JavaVisualProgramming\logs\app.log`，单文件约 2 MB 后自动轮转（最多保留 5 个备份）。可通过 **帮助 → 打开日志文件夹** 查看，或使用 **帮助 → 复制诊断信息** 复制版本、运行环境、路径和日志位置。
- 本应用不包含遥测或崩溃自动上传，也不会自动联网；你编写的 Java 程序可能自行访问文件、网络或启动子进程。
- **应用不是沙箱**：代码模式和 Java 代码积木会以当前 Windows 用户权限运行用户程序。请只运行你信任的代码；在编译时已禁用注解处理器（`-proc:none`）。详见 [SECURITY.md](SECURITY.md)。

## 快捷键

| 操作 | 快捷键 |
| --- | --- |
| 新建积木程序 | `Ctrl+N` |
| 打开积木项目 | `Ctrl+O` |
| 保存 / 另存为 | `Ctrl+S` / `Ctrl+Shift+S` |
| 撤销 / 重做 | `Ctrl+Z` / `Ctrl+Y` |
| 复制所选语句积木 | `Ctrl+D` |
| 删除所选积木 | `Delete` |
| 检查程序 | `F9` |
| 运行程序 | `F5` |
| 停止运行 | `Shift+F5` |
| 显示/隐藏积木面板、代码面板、输出面板 | `Alt+1` / `Alt+2` / `Alt+3` |
| 快捷键一览 | `F1` |

切换到英文界面：点击工具栏右侧的 `EN / 中文` 按钮，或使用 **视图 → 语言**。

切换积木编程 / Java 代码模式：点击工具栏的 **积木 / 代码** 按钮，或使用 **视图** 菜单。

## 从源码构建与测试

需要 JDK 17 或更高版本（当前版本使用 JDK 25 构建），以及带 `javac`、`jar`、`jpackage` 的完整 JDK。

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Jdk "C:\Program Files\Java\jdk-25"
```

版本号统一来自 `resources/version.properties`。`build.ps1` 未指定 `-Jdk` 时会依次尝试 `JAVA_HOME` 和常见 Java 安装目录。

脚本会：

1. 用 `--release 17` 编译 `src`，复制 `resources`；
2. 生成 `dist\JavaVisualProgramming.jar`，并在清单中写入版本、标题、作者和仓库地址；
3. 用 `jpackage --type app-image` 生成 `dist\Java图形化编程\`（Windows 应用目录）；
4. 把 JDK 的 `java.exe` / `javaw.exe` 放入打包运行时（积木程序需要用它作为子进程运行）；
5. 复制说明、安全/贡献文档、示例、截图、GPL 许可证和 JDK 许可文件；
6. 生成 `dist\JavaVisualProgramming-Windows-x64.zip` 及 `dist\SHA256SUMS.txt`。

为兼容英文 Windows CI 的命令行代码页，`jpackage` 阶段使用 ASCII 内部标识并生成英文文件元数据，然后重命名为 `dist\Java图形化编程\` 及中文启动器；应用内“关于”、README 和 `AUTHORS.md` 中的署名保持不变。

只构建 JAR 时可加 `-SkipPackage`。`build.ps1` 使用标准的 `jpackage` 命令；在受严格限制的沙箱/远程令牌环境中，如果 `jpackage` 报目标目录不可写，请在普通 Windows 桌面会话中重新运行。

自动回归脚本会重建 JAR，并依次运行无界面测试：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\test.ps1 -Jdk "C:\Program Files\Java\jdk-25"

# 追加会打开窗口、使用 Robot 的界面回归（需要可交互的 Windows 桌面）
powershell -ExecutionPolicy Bypass -File .\scripts\test.ps1 -Jdk "C:\Program Files\Java\jdk-25" -IncludeUi
```

测试会为每个进程隔离 `APPDATA`、`LOCALAPPDATA`、`user.home` 和日志目录；失败时保留并打印运行数据目录。GitHub Actions 的 [Windows CI](https://github.com/mjlsz/java-visual-programming/actions/workflows/ci.yml) 运行无界面测试、完整 Windows 打包，并在打包后的运行时里再次验证生产冒烟与 JDK 运行时 API 探针。

维护与发布资料：

- [SECURITY.md](SECURITY.md) — 安全模型、漏洞报告和隐私；
- [CONTRIBUTING.md](CONTRIBUTING.md) — 开发、测试和提交约定；
- [CHANGELOG.md](CHANGELOG.md) — 版本变更；
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — 内部架构；
- [docs/PRODUCTION_READINESS.md](docs/PRODUCTION_READINESS.md) — 生产就绪状态、仍待外部完成的代码签名/安装器和发布清单。

## 当前范围

- 积木模式覆盖基础 Java 程序：控制台/弹窗输入输出、变量、条件、循环、`for`、`break`、`continue`、数学/文本/逻辑表达式和随机数。
- 完整 Java 语法、数组、集合、类、方法、异常处理、`switch`、文件/网络等标准库 API 可以切换到代码模式直接编写；单条语句/表达式也可以在自定义 Java 语句/表达式积木中手写。
- 积木模式生成的程序只使用 JDK 标准库（`java.util`、`javax.swing`），不依赖任何第三方库；代码模式可以使用随应用提供的 JDK 25 标准库。
- Java 代码转积木目前聚焦单个类的 `main` 方法；完整项目、`package`、额外类/方法及其他顶层结构请继续在代码模式中编写。
- 暂不包含 Scratch 风格的角色/舞台动画积木和声音积木；这些可以在现有积木模型和代码生成器上继续扩展。
- 生成的 Java 代码是真正可编译的代码，但变量使用统一的 `Map` 存储，便于图形化编辑，并不追求生成生产级 Java 代码。

---

## English

> **Author: 小雨 (Xiaoyu)　·　QQ: 1472477891**

**Java Visual Programming** is a graphical Java programming environment for Windows. Drag statement blocks into the workspace, drop value expressions into slots, see real Java source generated on the right, and compile/run it inside the app. Switch to **Java Code Mode** to type or edit any Java source directly. The interface, block labels, menus and bundled sample programs support **Simplified Chinese / English**.

### Highlights

- Drag-and-drop block editor with nested `if / else`, `repeat`, `while`, and `for` bodies, `break`/`continue`, reorder, undo/redo, delete, and right-click actions.
- Categories: output, console/dialog input, variables, control flow, value expressions, and custom Java statement/expression blocks.
- Live, read-only Java code preview with a Copy Code button.
- Editable **Java Code Mode** with syntax highlighting, auto-indent, code completion and the ability to compile/run arbitrary Java source, including custom class names and packages.
- **Code-to-blocks conversion** for the `main` method of a single Java class; unsupported but legal statements/expressions are preserved as custom Java blocks.
- In-app compilation and execution using a bundled jlink runtime; generated programs run in a separate `javaw` process with console input and output.
- `.jblocks` project files, built-in sample, two example programs (greeting and guess-the-number), light/dark themes, and a one-click Chinese/English switch that preserves the current program.
- The bundled runtime contains the full linkable JDK 25 module set, except experimental incubator modules and the packaging-only `jdk.jlink` and `jdk.jpackage` modules, so Java Code Mode can use standard JDK APIs and the included JDK modules. No JDK/JRE installation is required to run the packaged app.
- Production hardening: atomic saves, rotating local logs, global crash/startup error reporting, isolated per-compile run directories, process-tree cleanup on stop/exit, a versioned build, and Windows CI.

The `for` block's three fields take raw Java snippets (`int i = 0`, `i < 10`, `i++`). Trailing semicolons are stripped automatically. The loop variable is a native Java variable rather than an entry in the block variable map; access it through custom Java statement/expression blocks or Java Code Mode. Custom Java blocks insert their field text into the generated Java verbatim, so include semicolons in statement snippets.

### Run

1. Extract `JavaVisualProgramming-Windows-x64.zip`.
2. Start `Java图形化编程.exe`.
3. Press `F5` (or use **Run → Run Program**) to compile and run the starter program.
4. Type console input in the **Standard input** row at the bottom and press Enter/Send.

### Download and releases

- Official Windows portable builds are published on [GitHub Releases](https://github.com/mjlsz/java-visual-programming/releases). Branch builds are available as Actions artifacts on the [Windows CI](https://github.com/mjlsz/java-visual-programming/actions/workflows/ci.yml) page.
- Pushing a tag such as `v1.1.0` runs the release workflow: version validation, headless tests, Windows packaging, packaged-runtime verification, and uploading the ZIP, JAR, source archives and `SHA256SUMS.txt` as a **draft GitHub Release**. Sign and review the artifacts before publishing it.
- The current package is an **unsigned portable ZIP**; there is no MSI/EXE installer. Verify `SHA256SUMS.txt` after downloading. Before a formal public release, a maintainer with a trusted certificate should apply Authenticode signing; see [docs/PRODUCTION_READINESS.md](docs/PRODUCTION_READINESS.md).

### Editable Java Code Mode

Click the **Code** button in the toolbar (or **View → Java Code Mode**) to open an editable Java editor seeded with the code generated from the current blocks. Here you can freely type any Java syntax or JDK API.

![Java code editing mode](screenshots/en-code.png)

- Syntax highlighting, auto-indent, bracket pairing, undo/redo, and code completion for Java keywords, common types, and statement templates.
- `F9` checks and `F5` runs the current source; diagnostics open at the exact line/column in the active editor.
- The app detects package declarations, any top-level public class name (including multiple top-level classes and nested main classes) and starts the class containing `public static void main(String[] args)`.
- Switching modes does not lose manual code. **Use Block Code** regenerates Java from the current blocks (with confirmation); **Back to Blocks** returns to the canvas.
- If you only viewed the generated code without editing it, it refreshes automatically after block changes. Once you edit it, your code is preserved.
- Manual code and the active mode are stored in `.jblocks`; language/theme changes keep them.
- About “all Java commands”: the JDK contains thousands of classes and methods, so making every one a block is impractical. The app adds `for`, `break`, `continue`, and custom Java statement/expression blocks, and full Java syntax/JDK APIs are available through Java Code Mode. Unbuilt statements or expressions can go into the custom blocks; top-level structures such as classes and methods belong in Java Code Mode.

### Java Code to Blocks

In Java Code Mode, click **Convert to Blocks**. The app parses the current source, converts the body of `main` into blocks, switches to the blocks workspace, and marks the program dirty.

- Recognized code becomes dedicated blocks (print, dialog/input, variables, `if/else`, `repeat`, `while`, `for`, `break`, `continue`, arithmetic, comparison, logic, text joining, random numbers, and so on).
- Legal Java without a dedicated block is preserved as a **custom Java statement/expression** block. Multi-line snippets are compacted to a single line with comments removed for inline editing; text blocks are kept as-is.
- Only the `main` method is converted, and the generated class name is `Main`. Requirements: one top-level class with no annotations, type parameters, `extends`, or `implements`; a `public static void main(String[] args)` (varargs accepted) without `throws`; no `package`; only the generated imports (`java.util.HashMap`, `Map`, `Objects`, `Scanner`, `javax.swing.JOptionPane`, or `java.util.*` / `javax.swing.*`); and no extra fields, methods, constructors, initializer blocks, nested types, or top-level types besides the generated `vars` field and helper methods.
- Extra imports/classes/methods are reported as conversion errors rather than silently dropped. Use fully qualified names for other JDK types inside `main`, or stay in code mode.
- The generated `vars` field and helper methods are regenerated, so edits to them are not preserved.
- Conversion asks before replacing a non-empty workspace; the manual Java source is kept in code mode. Syntax errors report line/column and leave the current blocks unchanged.
- Package declarations, multiple classes/methods, and other top-level structures should remain in code mode.

### Diagnostics, data safety and security

- **Help → Open Logs Folder** opens `%LOCALAPPDATA%\JavaVisualProgramming\logs`; **Help → Copy Diagnostics** copies version, runtime and path details. `app.log` rotates at about 2 MB with up to five backups.
- Uncaught UI/background exceptions and startup failures are written to the log and surfaced with a dialog that points to the log file.
- Projects, settings and text files are saved through a flush + atomic-replace path. `.jblocks` files are limited to 16 MB and validated for format version and JSON nesting depth; corrupt settings fall back to defaults and are logged.
- User Java code is **not sandboxed**: it runs with the current Windows user's privileges and can access files, the network and subprocesses. Only run trusted code. Annotation processing is disabled during compilation (`-proc:none`). See [SECURITY.md](SECURITY.md) for the security model.
- The app has no telemetry or automatic update service. Review [docs/PRODUCTION_READINESS.md](docs/PRODUCTION_READINESS.md) for the release checklist, unsigned-build status, installer/code-signing prerequisites, and remaining operational boundaries.

### Controls

`Ctrl+N` new, `Ctrl+O` open, `Ctrl+S` save, `Ctrl+Shift+S` save as, `Ctrl+Z/Y` undo/redo, `Ctrl+D` duplicate the selected statement block, `Delete` delete, `F9` check, `F5` run, `Shift+F5` stop, `Alt+1/2/3` toggle the blocks/code/output panels, `F1` shortcuts. Use the `EN / 中文` toolbar button or **View → Language** to switch languages.

![English sample](screenshots/en-sample.png)

### Examples

The built-in sample is available from **File → Open Sample Block Program**. The `examples` folder also contains `greeting-zh.jblocks`, `greeting-en.jblocks`, `guess-number-zh.jblocks`, and `guess-number-en.jblocks`. Open a file with **File → Open Block Project…**.

### Build

Use `build.ps1` with a full JDK 17+ installation (the current build uses JDK 25):

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Jdk "C:\Program Files\Java\jdk-25"
```

The version comes from `resources/version.properties`. The script compiles the sources with `--release 17`, builds a versioned JAR, creates the Windows app image with `jpackage --type app-image`, adds the JDK's `java.exe`/`javaw.exe` launchers to the bundled runtime, copies the documentation/examples/screenshots and license files, creates the Windows zip, and writes `dist\SHA256SUMS.txt`. Because Windows JDK launchers convert command-line arguments through the system ANSI code page, the jpackage phase uses an ASCII internal name and English file metadata, then renames the app directory, launcher and `.cfg` back to `Java图形化编程`; attribution in the About dialog, README and AUTHORS remains unchanged. Use `-SkipPackage` to build only the JAR. When `-Jdk` is omitted, `JAVA_HOME` and common Java installation folders are checked.

Run the automated regression suite with:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\test.ps1 -Jdk "C:\Program Files\Java\jdk-25"

# Add desktop UI/Robot tests (requires an interactive Windows desktop)
powershell -ExecutionPolicy Bypass -File .\scripts\test.ps1 -Jdk "C:\Program Files\Java\jdk-25" -IncludeUi
```

[Windows CI](https://github.com/mjlsz/java-visual-programming/actions/workflows/ci.yml) runs the headless suite, builds the Windows package, and re-runs production/full-runtime probes inside the packaged runtime. See [SECURITY.md](SECURITY.md), [CONTRIBUTING.md](CONTRIBUTING.md), [CHANGELOG.md](CHANGELOG.md), [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), and [docs/PRODUCTION_READINESS.md](docs/PRODUCTION_READINESS.md) for maintenance and release requirements, including unsigned-build and installer/code-signing status.

### Scope

Block mode covers console/dialog I/O, variables, conditionals, loops, `for`, `break`, `continue`, arithmetic/comparison/logic/text expressions, and random numbers. Full Java syntax, arrays, collections, classes, methods, exceptions, `switch`, and file/network APIs can be written directly in Java Code Mode; individual statements/expressions can also be handwritten in the custom Java blocks. Generated block-mode code uses only standard JDK APIs (`java.util`, `javax.swing`). Scratch-style sprites/stage animation and sound blocks are not included in this version.

The bundled JDK runtime is redistributed under its own license; see `LICENSE-JDK.txt`.

---

## 许可证 / License

本项目源码以 **GNU General Public License v3.0 (GPL-3.0)** 发布，详见 [LICENSE](LICENSE)。

应用打包的 JDK/OpenJDK 运行时及其组件适用其自身许可证；相关说明见随附的 `LICENSE-JDK.txt` 和 `runtime/legal/`。

Copyright © 2026 小雨.

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)**; see [LICENSE](LICENSE). The bundled JDK runtime and its components remain under their own licenses; see `LICENSE-JDK.txt` and `runtime/legal/`.

---

## 作者与联系 / Author & Contact

- 作者 / Author：小雨（Xiaoyu）
- QQ：1472477891
- 欢迎通过 QQ 反馈问题和建议。
