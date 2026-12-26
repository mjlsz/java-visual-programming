param(
    [string]$Jdk = "",
    [switch]$SkipPackage,
    [switch]$NoZip
)

# Java 图形化编程 / Java Visual Programming — Windows 构建脚本
# 用法示例：
#   powershell -ExecutionPolicy Bypass -File .\build.ps1 -Jdk "C:\Program Files\Java\jdk-25"
#   powershell -ExecutionPolicy Bypass -File .\build.ps1 -SkipPackage

$ErrorActionPreference = "Stop"
$root = $PSScriptRoot
$appName = "Java图形化编程"
# Windows 上的 JDK 启动器会按系统 ANSI 代码页转换命令行参数（JDK-8368853），
# 英文 CI 的 CP1252 无法表示中文参数。jpackage 阶段使用 ASCII 标识，
# 生成 app-image 后再把应用目录、启动器和 cfg 重命名为中文。
$jpackageName = "JavaVisualProgramming"
$jarName = "JavaVisualProgramming.jar"
$zipName = "JavaVisualProgramming-Windows-x64.zip"

function Find-Jdk([string]$candidate) {
    if (-not $candidate) {
        $candidate = $env:JAVA_HOME
    }
    if ($candidate -and (Test-Path (Join-Path $candidate "bin\javac.exe"))) {
        return $candidate
    }
    $candidateRoots = @(
        (Join-Path $env:ProgramFiles "Java"),
        "D:\Program Files\Java"
    ) | Where-Object { $_ -and (Test-Path $_) }
    foreach ($candidateRoot in $candidateRoots) {
        $found = Get-ChildItem $candidateRoot -Directory -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending |
            Where-Object { Test-Path (Join-Path $_.FullName "bin\javac.exe") } |
            Select-Object -First 1
        if ($found) {
            return $found.FullName
        }
    }
    throw "找不到 JDK。请用 -Jdk 指定带 javac.exe、jar.exe、jpackage.exe 的 JDK 目录。"
}

$Jdk = Find-Jdk $Jdk
$bin = Join-Path $Jdk "bin"
$javac = Join-Path $bin "javac.exe"
$jar = Join-Path $bin "jar.exe"
$jpackage = Join-Path $bin "jpackage.exe"
if (-not $SkipPackage -and -not (Test-Path $jpackage)) {
    throw "当前 JDK 不包含 jpackage.exe；如果只需要 JAR，可加 -SkipPackage。"
}

$env:CLASSPATH = ""
Set-Location $root

$buildDir = Join-Path $root "build"
$classes = Join-Path $buildDir "classes"
$inputDir = Join-Path $buildDir "jpackage-input"
$dist = Join-Path $root "dist"
$appDir = Join-Path $dist $appName
$packagedDir = Join-Path $dist $jpackageName
$jarPath = Join-Path $dist $jarName
$zipPath = Join-Path $dist $zipName
$versionFile = Join-Path $root "resources\version.properties"
if (-not (Test-Path $versionFile)) {
    throw "缺少版本文件：$versionFile"
}
$versionLine = Get-Content $versionFile -Encoding UTF8 | Where-Object { $_ -match '^\s*version\s*=' } | Select-Object -First 1
if (-not $versionLine) {
    throw "version.properties 中没有 version 项。"
}
$version = ($versionLine -split "=", 2)[1].Trim()
if ($version -notmatch '^[0-9]+(\.[0-9]+){0,2}$') {
    throw "版本号必须是 jpackage 支持的纯数字形式，例如 1.1.0；当前为：$version"
}
Write-Host "版本：$version"

New-Item -ItemType Directory -Force -Path $buildDir, $dist, $inputDir | Out-Null
if (Test-Path $classes) {
    Remove-Item $classes -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $classes | Out-Null

Write-Host "== 编译 Java 源码 =="
$sources = Get-ChildItem (Join-Path $root "src") -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
$sourceArray = @($sources)
& $javac --release 17 -encoding UTF-8 -Xlint:none -d $classes $sourceArray 2>&1 | ForEach-Object { "$_" }
if ($LASTEXITCODE -ne 0) {
    throw "javac 编译失败。"
}
Copy-Item (Join-Path $root "resources\*") $classes -Recurse -Force

Write-Host "== 生成 JAR =="
$manifestPath = Join-Path $buildDir "MANIFEST.MF"
$manifest = @(
    "Manifest-Version: 1.0",
    "Main-Class: cn.javacn.editor.Main",
    "Implementation-Title: Java Visual Programming",
    "Implementation-Version: $version",
    "Implementation-Vendor: 小雨",
    "Implementation-URL: https://github.com/mjlsz/java-visual-programming",
    ""
) -join "`r`n"
[System.IO.File]::WriteAllText($manifestPath, $manifest, (New-Object System.Text.UTF8Encoding($false)))
& $jar --create --file $jarPath --manifest $manifestPath -C $classes . 2>&1 | ForEach-Object { "$_" }
if ($LASTEXITCODE -ne 0) {
    throw "jar 打包失败。"
}

if ($SkipPackage) {
    Write-Host "跳过 jpackage。JAR 位于：$jarPath"
    exit 0
}

Write-Host "== jpackage 生成 Windows 应用 =="
if (Test-Path $appDir) {
    Remove-Item $appDir -Recurse -Force
}
if (Test-Path $packagedDir) {
    Remove-Item $packagedDir -Recurse -Force
}
Get-ChildItem $inputDir -Force -ErrorAction SilentlyContinue | Remove-Item -Recurse -Force
Copy-Item $jarPath (Join-Path $inputDir $jarName) -Force

Write-Host "== 收集 JDK 模块 =="
# JDK 24+ 的 Temurin JDK 不再提供 jmods；从运行时镜像链接时不能包含 jdk.jlink，
# 而 jdk.jpackage 依赖 jdk.jlink。两者只在打包阶段使用，不需要进入应用运行时。
$moduleNames = & (Join-Path $bin "java.exe") --list-modules | ForEach-Object {
    ($_ -split "@")[0].Trim()
} | Where-Object {
    $_ -and -not $_.StartsWith("jdk.incubator.") -and $_ -ne "jdk.jlink" -and $_ -ne "jdk.jpackage"
}
$moduleList = $moduleNames -join ","
Write-Host "模块数量：$($moduleNames.Count)（排除实验性 incubator、jdk.jlink 与 jdk.jpackage 打包工具模块）"

$jpackageArgs = @(
    "--type", "app-image",
    "--name", $jpackageName,
    "--app-version", $version,
    "--vendor", "Xiaoyu",
    "--copyright", "Copyright (C) 2026 Xiaoyu",
    "--description", "Java Visual Programming by Xiaoyu (QQ 1472477891)",
    "--input", $inputDir,
    "--main-jar", $jarName,
    "--main-class", "cn.javacn.editor.Main",
    "--dest", $dist,
    "--icon", (Join-Path $root "assets\app.ico"),
    "--add-modules", $moduleList,
    "--java-options", "-Dfile.encoding=UTF-8",
    "--java-options", "-Dawt.useSystemAAFontSettings=on",
    "--java-options", "-Dswing.aatext=true"
)
$jpackageOutput = & $jpackage @jpackageArgs 2>&1 | ForEach-Object { "$_" }
$jpackageOutput | ForEach-Object { Write-Host $_ }
if ($LASTEXITCODE -ne 0) {
    $detail = ($jpackageOutput | Select-Object -Last 8) -join " | "
    if (-not $detail) {
        $detail = "jpackage exited with code $LASTEXITCODE"
    }
    $detail = $detail.Replace("%", "%25").Replace("`r", "").Replace("`n", "%0A")
    if ($detail.Length -gt 800) {
        $detail = $detail.Substring(0, 800)
    }
    Write-Host "::error title=jpackage failed::$detail"
    Write-Host "jpackage 失败。若是在受限沙箱/远程令牌会话中看到“目标目录不可写”，请在普通 Windows 桌面会话重试。"
    throw "jpackage 打包失败。"
}

# 恢复中文目录名、启动器和 cfg 名；jpackage 阶段只能传入 ASCII 标识。
if (-not (Test-Path -LiteralPath $packagedDir)) {
    throw "jpackage 未生成预期目录：$packagedDir"
}
if (Test-Path -LiteralPath $appDir) {
    Remove-Item -LiteralPath $appDir -Recurse -Force
}
Rename-Item -LiteralPath $packagedDir -NewName $appName

$packagedExe = Join-Path $appDir ($jpackageName + ".exe")
if (-not (Test-Path -LiteralPath $packagedExe)) {
    throw "jpackage 未生成预期启动器：$packagedExe"
}
Rename-Item -LiteralPath $packagedExe -NewName ($appName + ".exe")

$packagedCfg = Join-Path $appDir ("app\" + $jpackageName + ".cfg")
if (-not (Test-Path -LiteralPath $packagedCfg)) {
    throw "jpackage 未生成预期配置文件：$packagedCfg"
}
Rename-Item -LiteralPath $packagedCfg -NewName ($appName + ".cfg")

$jpackageXml = Join-Path $appDir "app\.jpackage.xml"
if (Test-Path -LiteralPath $jpackageXml) {
    $xml = Get-Content -LiteralPath $jpackageXml -Raw -Encoding UTF8
    $oldLauncherTag = "<main-launcher>$jpackageName</main-launcher>"
    $newLauncherTag = "<main-launcher>$appName</main-launcher>"
    if ($xml.Contains($oldLauncherTag)) {
        $xml = $xml.Replace($oldLauncherTag, $newLauncherTag)
        [System.IO.File]::WriteAllText($jpackageXml, $xml, (New-Object System.Text.UTF8Encoding($false)))
    }
}
Write-Host "应用目录已重命名为：$appDir"

# jpackage 的 app-image 默认不保留 java.exe / javaw.exe，而运行时启动生成程序需要 javaw.exe。
$runtimeBin = Join-Path $appDir "runtime\bin"
Copy-Item (Join-Path $bin "java.exe") (Join-Path $runtimeBin "java.exe") -Force
Copy-Item (Join-Path $bin "javaw.exe") (Join-Path $runtimeBin "javaw.exe") -Force

Write-Host "== 复制文档与示例 =="
Copy-Item (Join-Path $root "README.md") (Join-Path $appDir "README.md") -Force
Copy-Item (Join-Path $root "AUTHORS.md") (Join-Path $appDir "AUTHORS.md") -Force
Copy-Item (Join-Path $root "LICENSE") (Join-Path $appDir "LICENSE") -Force
Copy-Item (Join-Path $root "LICENSE-JDK.txt") (Join-Path $appDir "LICENSE-JDK.txt") -Force
if (Test-Path (Join-Path $root "examples")) {
    Copy-Item (Join-Path $root "examples") (Join-Path $appDir "examples") -Recurse -Force
}
if (Test-Path (Join-Path $root "screenshots")) {
    Copy-Item (Join-Path $root "screenshots") (Join-Path $appDir "screenshots") -Recurse -Force
}
foreach ($extraDoc in @("SECURITY.md", "CONTRIBUTING.md", "CHANGELOG.md")) {
    $extraPath = Join-Path $root $extraDoc
    if (Test-Path $extraPath) {
        Copy-Item $extraPath (Join-Path $appDir $extraDoc) -Force
    }
}
if (Test-Path (Join-Path $root "docs")) {
    Copy-Item (Join-Path $root "docs") (Join-Path $appDir "docs") -Recurse -Force
}

if (-not $NoZip) {
    Write-Host "== 生成发布压缩包 =="
    if (Test-Path $zipPath) {
        Remove-Item $zipPath -Force
    }
    Compress-Archive -Path $appDir -DestinationPath $zipPath -CompressionLevel Optimal
    Write-Host "压缩包：$zipPath"
    $hashLines = @()
    foreach ($published in @($jarPath, $zipPath)) {
        if (Test-Path $published) {
            $hash = (Get-FileHash $published -Algorithm SHA256).Hash
            $hashLines += "$hash *$([System.IO.Path]::GetFileName($published))"
        }
    }
    $hashLines | Set-Content (Join-Path $dist "SHA256SUMS.txt") -Encoding ascii
}

Write-Host ""
Write-Host "构建完成。"
Write-Host "应用目录：$appDir"
Write-Host "可执行文件：$(Join-Path $appDir ($appName + '.exe'))"
