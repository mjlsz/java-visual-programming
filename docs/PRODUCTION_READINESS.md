# 生产就绪状态

基线版本：**1.1.0**  
评估日期：2026-12-25

## 摘要

应用现在具备可诊断、可恢复、可重复构建和可自动验证的发布基础。对于本地学习和开发用途，便携包和源码已经达到生产发布的质量基线；**正式公开分发前仍需由持证维护者完成 Windows 代码签名，并按发布清单运行一次桌面回归**。

## 能力矩阵

| 领域 | 状态 | 证据 |
| --- | --- | --- |
| 版本一致性 | 完成 | `resources/version.properties` → `AppInfo`、关于对话框、JAR 清单、`jpackage --app-version` |
| 崩溃与错误诊断 | 完成 | `AppLog` 轮转日志、`ErrorReporting` 全局处理器、启动失败提示、帮助菜单日志入口 |
| 数据完整性 | 完成 | 设置/项目/编辑器文件原子写入；设置损坏回退；项目格式版本与大小限制 |
| 项目输入安全 | 完成 | 16 MB 文件上限、JSON 深度上限、格式/版本校验、编译 `-proc:none` |
| 子进程生命周期 | 完成 | 每次编译独立运行目录、应用退出同步停止、停止时清理进程树 |
| 自动化构建 | 完成 | `build.ps1`：版本校验、JAR 清单、app-image、文档、SHA-256 校验文件 |
| 自动化测试 | 完成（CI 无界面） | `scripts/test.ps1`、`BlockProductionSmoke`、`BlockRunnerLifecycleSmoke`、JDK 运行时 API 探针 |
| CI | 已配置，本地等价验证通过 | `.github/workflows/ci.yml`：无界面测试 → Windows 打包 → 打包运行时冒烟；推送后由 GitHub 实际运行 |
| 发布自动化 | 已配置 | `.github/workflows/release.yml`：`v*` 标签 → 版本校验/测试/打包/源码归档/校验和 → 草稿 GitHub Release（签名/核对后发布） |
| 安全与贡献文档 | 完成 | [SECURITY.md](../SECURITY.md)、[CONTRIBUTING.md](../CONTRIBUTING.md)、[SECURITY](../SECURITY.md) 中威胁模型 |
| 许可合规 | 完成 | GPL-3.0 LICENSE；打包 JDK 运行时保留自身许可与 `runtime/legal` |
| 桌面 UI 回归 | 本地可执行，未进入托管 CI | `scripts/test.ps1 -IncludeUi`；需要交互式 Windows 桌面 |
| Windows 代码签名 | **外部前置条件** | 未签名；需要维护者提供 Authenticode 证书 |
| Windows 安装器（MSI/EXE） | **未包含** | 当前发布物为便携 app-image ZIP；安装器需要 WiX/Inno Setup 与签名证书 |

## 发布产物

- `dist\JavaVisualProgramming-Windows-x64.zip`：Windows 便携应用（自带 JDK 运行时）。
- `dist\JavaVisualProgramming.jar`：可单独运行的 JAR（需要外部 Java 17+）。
- `dist\SHA256SUMS.txt`：JAR 与 Windows ZIP 的 SHA-256。
- GitHub 仓库中的源码、GPL-3.0 `LICENSE`、`AUTHORS.md` 和完整测试；推送 `v*` 标签后 Release 工作流还会生成 `JavaVisualProgramming-source.zip` 和 `JavaVisualProgramming-source.bundle`。

## 外部前置条件与已知边界

1. **代码签名**：构建产物目前没有 Authenticode 签名。必须由持有受信任代码签名证书的维护者签名 `Java图形化编程.exe`（以及今后的安装器）；签名后应重新计算并发布校验值。
2. **安装器**：当前交付形式是便携目录 ZIP。若需要 MSI/EXE 安装器，应在构建机安装 WiX Toolset（或 Inno Setup），把 jpackage `--type msi`/安装器构建纳入发布流程并测试升级/卸载。
3. **桌面自动化测试**：GitHub 托管 runner 无法可靠提供交互式桌面，因此公共 CI 只运行无界面测试。发布前应在 Windows 桌面运行 `scripts/test.ps1 -IncludeUi`。如需在 CI 运行，需要自托管交互式 Windows runner。
4. **用户代码信任边界**：运行器没有安全沙箱，用户代码与当前用户同权限。详见 [SECURITY.md](../SECURITY.md)；不要把“打开不可信项目”误认为安全隔离。
5. **运行时体积**：为支持代码模式使用标准 JDK API 及随包提供的 JDK 模块，发布包携带全部可链接的 JDK 模块（排除实验性 incubator 和打包工具模块 `jdk.jlink`、`jdk.jpackage`）。这是有意取舍，体积大于最小运行时。
6. **自动更新**：当前没有内置自动更新；通过 GitHub Release 分发新版本。自动更新会带来签名验证、回滚、网络失败处理等额外要求，未纳入 1.1.0。

## 发布前清单

- [ ] 更新 `resources/version.properties` 和 `CHANGELOG.md`。
- [ ] 运行 `scripts/test.ps1`（无界面）和 `scripts/test.ps1 -IncludeUi`（交互式桌面）。
- [ ] 运行 `build.ps1 -Jdk <JDK>`，检查 `dist\SHA256SUMS.txt`。
- [ ] 在干净的 Windows 机器解压并启动最终 ZIP；测试 F5、停止、保存/打开、语言/主题和退出。
- [ ] 由证书持有人签名最终可执行文件/安装器，并重新生成校验值。
- [ ] 上传 GitHub Release，附 Windows ZIP、源码归档和校验文件，并说明签名状态。

## 回归基线

当前测试矩阵覆盖：

- 无界面：编译/运行、代码转积木、Java 命令积木、手写源码识别、JDK 运行时 API、持久化/原子写入/输入限制、进程树清理；
- 界面：拖拽/嵌套/重排、下拉、运行/保存、中英文/主题、关闭/未保存提示、双击追加、手写代码、代码转积木界面、关于对话框、日志/诊断入口；
- 打包后：在 `jpackage` 生成的运行时中重新执行生产冒烟与 JDK 运行时 API 探针。

## 本地验证记录（2026-12-25）

- 环境：Windows 11 x64、JDK 25.0.3。
- `scripts/test.ps1 -IncludeUi`：7 项无界面测试和 15 项界面测试，共 22 项全部通过。
- 最终打包运行时：`BlockProductionSmoke`、`BlockCodeSmoke`、`BlockCodeToBlocksSmoke`、`BlockFullRuntimeProbe` 全部通过；在该运行时中执行 `BlockAuthorProbe`、`BlockDiagnosticsProbe` 和 `BlockCodeToBlocksProbe` 也全部通过。
- 最终 EXE 冒烟：F5 编译运行、日志写入、退出清理运行目录和窗口关闭均验证通过。
- GitHub Actions 的 CI/Release 工作流已配置；推送分支或标签后仍需在 GitHub 上确认一次实际运行结果。Release 工作流默认生成草稿发布，供签名和人工核对。

## CI 修复记录（2026-12-26）

- 首次 Windows CI 的 `Build Windows application` 步骤失败。已在本地用同版本 Temurin JDK 25.0.5.1+2 复现：该 JDK 不提供 jmods，`jlink` 从运行时镜像链接时不能包含 `jdk.jlink`，而 `jdk.jpackage` 依赖该模块。
- 修复：应用运行时排除仅用于打包的 `jdk.jlink` 和 `jdk.jpackage`，并同步更新构建说明。
- 首次修复推送后仍在同一阶段失败。进一步用同版本 Temurin JDK 复现：Windows JDK 启动器按系统 ANSI 代码页转换命令行参数（JDK-8368853），英文 runner 的 CP1252 会把中文应用名变为 `?`，使 `jpackage` 校验失败。
- 修复：`jpackage` 阶段使用 ASCII 内部名 `JavaVisualProgramming` 和英文文件元数据，生成后重命名应用目录、启动器和 `.cfg` 为中文；CI 运行时验证通过 `scripts/verify-packaged-runtime.ps1` 在 ASCII 路径副本中执行。
- 验证：7 项无界面测试全部通过；使用过滤后的 67 个模块生成运行时，并在该运行时中执行 `BlockProductionSmoke`、`BlockCodeSmoke`、`BlockCodeToBlocksSmoke`、`BlockFullRuntimeProbe`，全部通过。另完成本地 JDK 25.0.3 完整打包：ASCII 内部名生成、中文目录/启动器/cfg/`.jpackage.xml` 重命名正确，最终 EXE 可启动。待推送到 GitHub 后确认 Actions 的实际结果。
