# Changelog

本项目从 1.1.0 起按生产发布标准维护；版本号来自 `resources/version.properties`。

## [Unreleased]

### Fixed

- 修复 GitHub Actions 的 Windows 打包在无 jmods 的 Temurin JDK 25 上失败的问题。`jlink` 从运行时镜像链接时不允许包含 `jdk.jlink`，而 `jdk.jpackage` 依赖该模块；应用运行时现在排除这两个仅用于打包的工具模块，不影响代码模式与标准 JDK API。
- 修复英文 Windows CI 上 `jpackage` 将中文名称、厂商和版权参数转换为 `?` 的问题（Windows JDK 启动器按系统 ANSI 代码页转换命令行参数，JDK-8368853）。打包阶段现在使用 ASCII 内部名和英文文件元数据，完成后再把应用目录、启动器和 `.cfg` 重命名为中文；CI 运行时验证在 ASCII 路径副本中执行。

## [1.1.0] - 2026-12-25

### Added

- 持久化、可轮转的应用日志（`%LOCALAPPDATA%\JavaVisualProgramming\logs\app.log`），以及 **帮助 → 打开日志文件夹 / 复制诊断信息**。
- 全局未捕获异常处理和启动失败提示；错误会先写入日志再向用户显示可操作信息。
- 设置、积木项目和代码编辑文件保存使用同目录临时文件 + 原子替换，避免崩溃留下半写入文件。
- 项目文件 16 MB、设置文件 1 MB 的大小限制，JSON 嵌套深度限制，以及项目格式/版本校验。
- 编译时自动禁用注解处理器（`-proc:none`）。
- 每次编译使用独立的临时运行目录，启动时清理过期的遗留目录，避免多个应用实例互相覆盖。
- 停止程序和退出应用时等待并清理用户程序及其子进程，修复退出后可能残留后台进程的问题。
- 集中版本来源 `resources/version.properties`；同时写入 JAR 清单、关于对话框和 Windows 应用元数据。
- `scripts/test.ps1` 自动回归脚本（支持无界面/界面测试矩阵）和 GitHub Actions Windows CI。
- 标签 `v*` 触发的 Release 工作流：校验版本、测试、构建、源码归档和校验和，并创建草稿 GitHub Release 供签名与核对后发布。
- 生产文档：`SECURITY.md`、`CONTRIBUTING.md`、`docs/ARCHITECTURE.md`、`docs/PRODUCTION_READINESS.md`。

### Fixed

- 设置或项目文件写入中断时可能损坏原文件的问题。
- 设置文件损坏（包括非法 Unicode 转义）可能导致启动读取异常的问题；现在会记录日志并回退到默认值。
- 退出应用时仅异步停止子进程，可能导致子进程在应用结束后继续运行的问题。
- 运行目录固定为单一 `blocks-run`，多实例并发时会互相删除或覆盖编译结果的问题。

### Changed

- 关于对话框中的版本号改为从共享版本文件读取，界面版本为 **1.1.0**。
- 构建脚本会校验版本格式、生成带实现元数据的 JAR 清单、复制生产文档并生成 `SHA256SUMS.txt`。
- 构建脚本可在未传 `-Jdk` 时从 `JAVA_HOME` 或常见 Java 安装目录查找 JDK。
- 代码模式/积木模式的历史功能和中文/英文界面保持不变。

## [1.0.0] - 2026-12-25

- 首个公开版本：积木拖拽与嵌套、可编辑 Java 代码模式、Java 代码转积木、完整 JDK 模块运行时、中英文界面、深浅主题、`.jblocks` 项目保存、示例程序、GPL-3.0 许可和作者署名。
