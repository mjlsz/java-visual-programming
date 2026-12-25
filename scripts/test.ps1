param(
    [string]$Jdk = "",
    [switch]$IncludeUi,
    [string[]]$Tests = @(),
    [switch]$Headless,
    [int]$TimeoutSeconds = 300
)

$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent
$buildScript = Join-Path $root "build.ps1"

function Test-Jdk([string]$candidate) {
    return $candidate -and (Test-Path (Join-Path $candidate "bin\javac.exe")) -and
        (Test-Path (Join-Path $candidate "bin\java.exe"))
}

function Find-Jdk([string]$candidate) {
    if (Test-Jdk $candidate) {
        return $candidate
    }
    if (Test-Jdk $env:JAVA_HOME) {
        return $env:JAVA_HOME
    }
    $programFiles = $env:ProgramFiles
    if ($programFiles) {
        $javaRoot = Join-Path $programFiles "Java"
        if (Test-Path $javaRoot) {
            $found = Get-ChildItem $javaRoot -Directory -ErrorAction SilentlyContinue |
                Sort-Object Name -Descending |
                Where-Object { Test-Jdk $_.FullName } |
                Select-Object -First 1
            if ($found) {
                return $found.FullName
            }
        }
    }
    throw "No JDK found. Pass -Jdk <path> or set JAVA_HOME."
}

function Quote-Argument([string]$value) {
    if ($value -notmatch '[\s"]') {
        return $value
    }
    # Windows paths/arguments used by this project cannot contain quotes.
    return '"' + $value + '"'
}

function Get-PropertyKeys([string]$path) {
    $keys = New-Object 'System.Collections.Generic.List[string]'
    foreach ($line in (Get-Content $path -Encoding UTF8)) {
        if ($line -match '^\s*([^#!\s][^=]*?)=(.*)$') {
            $keys.Add($Matches[1].Trim())
        }
    }
    return $keys
}

$Jdk = Find-Jdk $Jdk
Write-Host "Using JDK: $Jdk"

if ($Tests.Count -gt 0) {
    $expandedTests = @()
    foreach ($entry in $Tests) {
        foreach ($part in ($entry -split ",")) {
            $name = $part.Trim()
            if ($name) {
                $expandedTests += $name
            }
        }
    }
    $Tests = $expandedTests
}

Write-Host "== Building sources (JAR only) =="
& powershell.exe -NoProfile -ExecutionPolicy Bypass -File $buildScript -SkipPackage -Jdk $Jdk
if ($LASTEXITCODE -ne 0) {
    throw "Source build failed."
}

$classes = Join-Path $root "build\classes"
$testClasses = Join-Path $root "build\test-classes"
$testSources = Get-ChildItem (Join-Path $root "test-src") -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
if (Test-Path $testClasses) {
    Remove-Item $testClasses -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $testClasses | Out-Null
$javac = Join-Path $Jdk "bin\javac.exe"
Write-Host "== Compiling tests =="
& $javac --release 17 -encoding UTF-8 -Xlint:none -cp $classes -d $testClasses $testSources
if ($LASTEXITCODE -ne 0) {
    throw "Test compilation failed."
}

Write-Host "== Checking i18n key parity =="
$zhPath = Join-Path $root "resources\i18n\messages_zh.properties"
$enPath = Join-Path $root "resources\i18n\messages_en.properties"
$zhKeys = @(Get-PropertyKeys $zhPath | Sort-Object -Unique)
$enKeys = @(Get-PropertyKeys $enPath | Sort-Object -Unique)
$differences = @(Compare-Object $zhKeys $enKeys -CaseSensitive)
if ($differences.Count -gt 0) {
    $differences | Format-Table -AutoSize | Out-String | Write-Host
    throw "i18n key mismatch between Chinese and English resources."
}
Write-Host "i18n keys: zh=$($zhKeys.Count), en=$($enKeys.Count)"

$headlessTests = @(
    "BlockCodeSmoke",
    "BlockCodeToBlocksSmoke",
    "BlockJavaCommandsSmoke",
    "BlockManualSourceSmoke",
    "BlockFullRuntimeProbe",
    "BlockProductionSmoke",
    "BlockRunnerLifecycleSmoke"
)

$uiTests = @(
    "BlockUiSmoke",
    "BlockInteractionProbe",
    "BlockNestedReorderProbe",
    "BlockDropdownProbe",
    "BlockRunSaveProbe",
    "BlockBilingualProbe",
    "BlockEnglishColdProbe",
    "BlockCloseProbe",
    "BlockDirtyCloseProbe",
    "BlockDoubleClickProbe",
    "BlockManualCodeProbe",
    "BlockPaletteSmoke",
    "BlockCodeToBlocksProbe",
    "BlockAuthorProbe",
    "BlockDiagnosticsProbe"
)

if ($Tests.Count -gt 0) {
    $selected = @()
    foreach ($name in $Tests) {
        $selected += [pscustomobject]@{ Name = $name; Headless = [bool]$Headless }
    }
} else {
    $selected = @()
    foreach ($name in $headlessTests) {
        $selected += [pscustomobject]@{ Name = $name; Headless = $true }
    }
    if ($IncludeUi) {
        foreach ($name in $uiTests) {
            $selected += [pscustomobject]@{ Name = $name; Headless = $false }
        }
    }
}

$java = Join-Path $Jdk "bin\java.exe"
$classpath = $classes + ";" + $testClasses
$runRoot = Join-Path $root "build\test-runs"
New-Item -ItemType Directory -Force -Path $runRoot | Out-Null

function Invoke-Test {
    param([string]$name, [bool]$headless)
    $runDir = Join-Path $runRoot ($name + "-" + [guid]::NewGuid().ToString("N").Substring(0, 8))
    $appData = Join-Path $runDir "appdata"
    $localAppData = Join-Path $runDir "localappdata"
    $homeDir = Join-Path $runDir "home"
    $settingsDir = Join-Path $runDir "settings"
    $logDir = Join-Path $runDir "logs"
    $tempDir = Join-Path $runDir "temp"
    New-Item -ItemType Directory -Force -Path $appData, $localAppData, $homeDir, $settingsDir, $logDir, $tempDir | Out-Null

    $arguments = New-Object 'System.Collections.Generic.List[string]'
    $arguments.Add("-Duser.home=$homeDir")
    $arguments.Add("-Djavacn.settingsDir=$settingsDir")
    $arguments.Add("-Djavacn.localAppDataDir=$localAppData")
    $arguments.Add("-Djavacn.logDir=$logDir")
    $arguments.Add("-Dfile.encoding=UTF-8")
    $arguments.Add("-Dstdout.encoding=UTF-8")
    $arguments.Add("-Dstderr.encoding=UTF-8")
    if ($headless) {
        $arguments.Add("-Djava.awt.headless=true")
    }
    $arguments.Add("-cp")
    $arguments.Add($classpath)
    $arguments.Add("cn.javacn.editor.dev.$name")

    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $java
    $psi.Arguments = ($arguments | ForEach-Object { Quote-Argument $_ }) -join " "
    $psi.WorkingDirectory = $root
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.StandardOutputEncoding = [System.Text.Encoding]::UTF8
    $psi.StandardErrorEncoding = [System.Text.Encoding]::UTF8
    $psi.EnvironmentVariables["APPDATA"] = $appData
    $psi.EnvironmentVariables["LOCALAPPDATA"] = $localAppData
    $psi.EnvironmentVariables["USERPROFILE"] = $homeDir
    $psi.EnvironmentVariables["TEMP"] = $tempDir
    $psi.EnvironmentVariables["TMP"] = $tempDir

    $process = New-Object System.Diagnostics.Process
    $process.StartInfo = $psi
    $stopwatch = [System.Diagnostics.Stopwatch]::StartNew()
    $timedOut = $false
    $started = $false
    try {
        $started = $process.Start()
        $stdoutTask = $process.StandardOutput.ReadToEndAsync()
        $stderrTask = $process.StandardError.ReadToEndAsync()
        if (-not $process.WaitForExit($TimeoutSeconds * 1000)) {
            $timedOut = $true
            if ($env:OS -eq "Windows_NT") {
                & taskkill.exe /PID $process.Id /T /F 2>$null | Out-Null
            } else {
                $process.Kill()
            }
            $process.WaitForExit(5000) | Out-Null
        }
        $stopwatch.Stop()
        $stdout = ""
        $stderr = ""
        if ($stdoutTask.Wait(5000)) {
            $stdout = $stdoutTask.Result
        }
        if ($stderrTask.Wait(5000)) {
            $stderr = $stderrTask.Result
        }
        $exitCode = if ($timedOut) { -1 } else { $process.ExitCode }
    } catch {
        $stopwatch.Stop()
        $stderr = $_.Exception.ToString()
        $stdout = ""
        $exitCode = -1
    } finally {
        if ($process) {
            $process.Dispose()
        }
    }

    $ok = ($started -and -not $timedOut -and $exitCode -eq 0)
    if ($ok) {
        Write-Host ("[PASS] {0} ({1:N1}s)" -f $name, $stopwatch.Elapsed.TotalSeconds)
        Remove-Item $runDir -Recurse -Force -ErrorAction SilentlyContinue
    } else {
        Write-Host ("[FAIL] {0} (exit={1}, timeout={2}, {3:N1}s)" -f $name, $exitCode, $timedOut, $stopwatch.Elapsed.TotalSeconds)
        Write-Host "Run data: $runDir"
        if ($stderr.Trim().Length -gt 0) {
            Write-Host "--- stderr (last 40 lines) ---"
            ($stderr -split "`r?`n" | Select-Object -Last 40) | ForEach-Object { Write-Host $_ }
        }
        if ($stdout.Trim().Length -gt 0) {
            Write-Host "--- stdout (last 40 lines) ---"
            ($stdout -split "`r?`n" | Select-Object -Last 40) | ForEach-Object { Write-Host $_ }
        }
    }
    return $ok
}

$failures = @()
Write-Host "== Running $($selected.Count) test(s) =="
foreach ($test in $selected) {
    if (-not (Invoke-Test $test.Name $test.Headless)) {
        $failures += $test.Name
    }
}

Write-Host ""
if ($failures.Count -gt 0) {
    throw ("Tests failed: " + ($failures -join ", "))
}
Write-Host "All selected tests passed."
