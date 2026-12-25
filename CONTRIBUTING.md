# 贡献指南 / Contributing

感谢你愿意改进 Java 图形化编程。提交问题前请先搜索现有 issue；安全问题请遵循 [SECURITY.md](SECURITY.md)，不要在公开 issue 中披露。

## 开发环境

- Windows 10/11 x64；
- 完整 JDK 17 或更高版本（当前构建与 CI 使用 JDK 25，包含 `javac`、`jar` 和 `jpackage`）；
- 不需要额外安装第三方 Java 库；测试不依赖 Maven/Gradle。

## 构建与测试

```powershell
# 只构建 JAR
powershell -ExecutionPolicy Bypass -File .\build.ps1 -SkipPackage

# 构建完整 Windows 便携包
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Jdk "C:\Program Files\Java\jdk-25"

# 默认：无界面测试（CI 使用同一组测试）
powershell -ExecutionPolicy Bypass -File .\scripts\test.ps1 -Jdk "C:\Program Files\Java\jdk-25"

# 追加界面回归（需要可交互的 Windows 桌面和 Robot 权限）
powershell -ExecutionPolicy Bypass -File .\scripts\test.ps1 -Jdk "C:\Program Files\Java\jdk-25" -IncludeUi

# 只运行指定测试
powershell -ExecutionPolicy Bypass -File .\scripts\test.ps1 -Jdk "C:\Program Files\Java\jdk-25" -Tests BlockProductionSmoke
```

测试脚本会为每个测试隔离 `APPDATA`、`LOCALAPPDATA`、`user.home` 和日志目录；失败的测试会保留运行数据目录并在控制台打印末尾输出。界面测试会打开真实窗口并使用 `Robot`，请勿同时运行多个界面测试进程。

生产就绪相关的覆盖包括：

- 编译、运行和代码转积木：`BlockCodeSmoke`、`BlockCodeToBlocksSmoke`、`BlockManualSourceSmoke`、`BlockJavaCommandsSmoke`；
- 完整 JDK API 运行时：`BlockFullRuntimeProbe`；
- 日志、原子写入、项目限制和设置恢复：`BlockProductionSmoke`；
- 运行进程树清理：`BlockRunnerLifecycleSmoke`；
- 界面交互、保存关闭、语言/主题、关于对话框等：`scripts/test.ps1 -IncludeUi`。

## 代码约定

- Java 源码以 `--release 17` 编译；请保持 Java 17 兼容。
- 不引入第三方运行时依赖；界面只使用 Swing/JDK。
- 新文件保存路径必须使用原子写入（`FileSupport.writeAtomic` 或已有封装），并避免吞掉 `IOException`。
- 需要诊断信息的失败应写入 `AppLog`，不要在 `javaw` 环境下只调用 `printStackTrace()`。
- 新增用户可见文本时，必须同时更新 `resources/i18n/messages_zh.properties` 和 `messages_en.properties`；测试脚本会检查两边 key 数量与集合一致。
- 修改运行时元数据或版本时，只改 `resources/version.properties`，不要手改界面字符串；构建脚本会读取同一版本并写入 JAR 清单、安装元数据。
- 版本号遵循 `major.minor.patch` 的纯数字形式，便于 `jpackage` 使用。
- 构建脚本 `build.ps1` 需要保留 UTF-8 BOM（Windows PowerShell 5.1 对中文脚本的兼容要求）。
- 涉及编译输出或子进程生命周期的修改，应同步更新测试，尤其是 `BlockRunnerLifecycleSmoke` 和 `BlockProductionSmoke`。

## 提交与 Pull Request

1. 从最新 `main` 创建分支。
2. 提交前运行 `scripts/test.ps1`，涉及界面时再运行 `-IncludeUi`。
3. 在 PR 描述中写明变更、测试方式和多语言/许可证影响。
4. 项目以 **GNU GPL-3.0** 发布；除非明确声明，否则提交的贡献按相同许可证提供。

## English Summary

Use a full JDK 17+ (CI uses JDK 25). Run `scripts/test.ps1` for headless tests and add `-IncludeUi` for desktop Robot tests. Keep Java 17 compatibility, avoid third-party runtime dependencies, use atomic writes and `AppLog` for failures, keep Chinese/English i18n keys in sync, and keep the version in `resources/version.properties`. Contributions are provided under GPL-3.0.
