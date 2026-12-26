# 安全策略 / Security Policy

## 支持的版本

当前对 `1.1.x` 分支提供安全修复。旧版本可能不再收到修复。

## 报告安全漏洞

请优先使用 GitHub 仓库的 **Security → Report a vulnerability** 私密报告功能，或在 GitHub 上创建私密安全公告。请不要在公开 issue 中披露可利用细节、恶意项目文件或用户数据。

如果无法使用 GitHub 私密报告，可通过 QQ `1472477891` 联系作者，并附上：

- 受影响版本和应用包来源；
- 复现步骤、最小示例或项目文件；
- 影响范围和建议修复方式（如有）。

安全问题会先确认、修复并在合适时发布说明；在修复发布前请保持报告私密。

## 安全模型

本软件是一个本地 Java 学习与开发环境，**不是沙箱**：

- 用户可以在代码模式、自定义 Java 积木或内置代码编辑器中编写任意 Java 代码，并按 `F9` / `F5` 编译运行。用户程序以当前 Windows 用户的权限运行，可访问本地文件、网络、环境变量并启动子进程。
- 只应运行你信任的 Java 源码和 `.jblocks` 项目。打开项目文件本身不会自动执行其中代码，但后续检查/运行会执行。
- 应用在编译时使用 `-proc:none` 禁用注解处理器，以降低项目 classpath 中的处理器在编译期间执行代码的风险；运行阶段仍可调用随包提供的 JDK API，包括进程和网络 API。
- 应用阻止明显异常的项目输入：项目文件最大 16 MB、设置文件最大 1 MB、JSON 嵌套深度受限、项目格式版本受限，且保存使用原子替换以避免半写入文件。
- 内置 JDK/OpenJDK 运行时适用其自身许可与安全策略，不属于本项目 GPL-3.0 许可的覆盖范围。运行时中的模块许可文本位于应用目录的 `runtime/legal/`。
- `.jblocks` 是数据文件，不能绕过上述限制直接获得执行权限；但项目内的自定义 Java 代码仍应在运行前审阅。

## 数据与隐私

- 本应用**不包含遥测、崩溃上传或自动更新联网组件**。
- 设置保存在 `%APPDATA%\JavaVisualProgramming\settings.properties`。
- 日志保存在 `%LOCALAPPDATA%\JavaVisualProgramming\logs\app.log`，包含版本、运行环境、路径和异常栈等本地诊断信息。
- 临时编译输出保存在 `%LOCALAPPDATA%\JavaVisualProgramming\blocks-run\`，正常退出时会清理当前会话目录，异常遗留目录会在之后启动时按时间清理。
- 你运行的 Java 程序可能自行访问网络或文件；这属于用户程序行为，不由本应用控制。

## 发布与供应链

- 发布包由 GitHub Actions 从仓库源码构建，并使用 JDK 25 的 `jpackage` 打包；应用运行时不依赖第三方 Java 库。
- **当前发布包尚未使用 Authenticode 代码签名证书。** Windows SmartScreen 可能因此显示提示。下载后请核对发布页或 `SHA256SUMS.txt` 中的 SHA-256；生产分发前应由持证维护者完成签名。
- 项目只使用 JDK 标准库和测试代码；CI 使用 GitHub 官方维护的 actions 和 Temurin JDK 分发。
- 如果发现依赖、构建产物或发布流程被篡改，请按上面的私密渠道报告。

## English Summary

This is a local Java learning/development environment, **not a sandbox**. User Java code runs with the current Windows user's privileges and can access files, the network and subprocesses. Only run trusted code. Annotation processing is disabled during compilation. The project has no telemetry or automatic network services. Security reports should use GitHub private vulnerability reporting where available, or QQ `1472477891`; please do not disclose details publicly before a fix. Releases are currently **unsigned**; verify published SHA-256 checksums and only download from the official repository.
