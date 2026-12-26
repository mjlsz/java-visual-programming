$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$sourceAppDir = Join-Path $root "dist\Java图形化编程"
if (-not (Test-Path -LiteralPath $sourceAppDir)) {
    throw "未找到打包应用目录：$sourceAppDir"
}

# Windows 上的 JDK 启动器按系统 ANSI 代码页转换命令行参数（JDK-8368853）。
# 英文 CI runner 的 CP1252 无法表示中文路径，因此测试从 ASCII 路径副本运行。
$verifyDir = Join-Path $root "build\verify-runtime"
if (Test-Path -LiteralPath $verifyDir) {
    Remove-Item -LiteralPath $verifyDir -Recurse -Force
}
Copy-Item -LiteralPath $sourceAppDir -Destination $verifyDir -Recurse -Force

$runtimeJava = Join-Path $verifyDir "runtime\bin\java.exe"
$appJar = Join-Path $verifyDir "app\JavaVisualProgramming.jar"
if (-not (Test-Path -LiteralPath $runtimeJava)) {
    throw "未找到打包运行时 Java：$runtimeJava"
}
if (-not (Test-Path -LiteralPath $appJar)) {
    throw "未找到打包应用 JAR：$appJar"
}
if (-not (Test-Path -LiteralPath (Join-Path $root "build\test-classes"))) {
    throw "未找到测试类目录 build\test-classes；请先运行 scripts\test.ps1。"
}

$tests = @(
    "BlockProductionSmoke",
    "BlockCodeSmoke",
    "BlockCodeToBlocksSmoke",
    "BlockFullRuntimeProbe"
)
foreach ($testClass in $tests) {
    Write-Host "== $testClass"
    & $runtimeJava -cp "$appJar;build\test-classes" "cn.javacn.editor.dev.$testClass"
    if ($LASTEXITCODE -ne 0) {
        throw "Packaged runtime test failed: $testClass"
    }
}
Write-Host "Packaged runtime verification passed."
