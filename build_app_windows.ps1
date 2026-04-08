# =============================================================
# build_app_windows.ps1 — 构建 Bilibili音频下载器 Windows 版
# 用法：在项目根目录执行  .\build_app_windows.ps1
# 产物：dist\Bilibili音频下载器\  双击其中的 启动.bat 即可运行
# 前提：已安装 Java 11+、Maven（可在 PATH 中找到 java / mvn）
# =============================================================
$ErrorActionPreference = "Stop"

$APP_NAME    = "Bilibili音频下载器"
$APP_VERSION = "1.0.0"
$JAR_NAME    = "bilibili-audio-downloader-$APP_VERSION.jar"
$SCRIPT_DIR  = $PSScriptRoot
$DIST_DIR    = "$SCRIPT_DIR\dist\$APP_NAME"
$FFMPEG_CACHE = "$SCRIPT_DIR\ffmpeg-bin"
$FFMPEG_CACHE_EXE = "$FFMPEG_CACHE\ffmpeg.exe"

# ── 1. 构建 Fat JAR ──────────────────────────────────────────
Write-Host "=== [1/3] 构建 Fat JAR ===" -ForegroundColor Cyan
Set-Location $SCRIPT_DIR
& mvn -q clean package -DskipTests
if ($LASTEXITCODE -ne 0) { throw "Maven 构建失败" }

$JAR_PATH = "$SCRIPT_DIR\target\$JAR_NAME"
if (-not (Test-Path $JAR_PATH)) { throw "JAR 未找到: $JAR_PATH" }
New-Item -ItemType Directory -Force -Path $DIST_DIR | Out-Null
Copy-Item $JAR_PATH "$DIST_DIR\app.jar" -Force
Write-Host "    ✓ JAR 已复制到 $DIST_DIR\app.jar"

# ── 2. 准备 FFmpeg（Windows x64）────────────────────────────
Write-Host "=== [2/3] 准备 FFmpeg ===" -ForegroundColor Cyan
New-Item -ItemType Directory -Force -Path $FFMPEG_CACHE | Out-Null

if (-not (Test-Path $FFMPEG_CACHE_EXE)) {
    Write-Host "    下载 FFmpeg (Windows x64) ..."
    $ZIP_PATH = "$FFMPEG_CACHE\ffmpeg.zip"
    # BtbN GPL essentials build（无需 DLL，静态链接，体积最小）
    $FFMPEG_URL = "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/ffmpeg-master-latest-win64-gpl.zip"
    try {
        # 优先用 BITS（后台传输，有进度）
        Start-BitsTransfer -Source $FFMPEG_URL -Destination $ZIP_PATH
    } catch {
        # 降级到 WebClient
        Write-Host "    BITS 不可用，改用 WebClient..."
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
        (New-Object Net.WebClient).DownloadFile($FFMPEG_URL, $ZIP_PATH)
    }
    Write-Host "    解压中..."
    Expand-Archive -Path $ZIP_PATH -DestinationPath $FFMPEG_CACHE -Force
    Remove-Item $ZIP_PATH -Force
    # 在解压目录中找 ffmpeg.exe，复制到缓存根
    $found = Get-ChildItem $FFMPEG_CACHE -Recurse -Filter "ffmpeg.exe" | Select-Object -First 1
    if (-not $found) { throw "解压后未找到 ffmpeg.exe" }
    Copy-Item $found.FullName $FFMPEG_CACHE_EXE -Force
    Write-Host "    ✓ FFmpeg 下载完成"
} else {
    Write-Host "    ✓ FFmpeg 已缓存，跳过下载"
}

Copy-Item $FFMPEG_CACHE_EXE "$DIST_DIR\ffmpeg.exe" -Force

# ── 3. 创建启动脚本 ───────────────────────────────────────────
Write-Host "=== [3/3] 创建启动脚本 ===" -ForegroundColor Cyan

$LAUNCHER = "$DIST_DIR\启动.bat"
# 使用 javaw（无控制台黑窗口）
$BAT_CONTENT = @'
@echo off
setlocal enabledelayedexpansion
set "DIR=%~dp0"
set "JAR=%DIR%app.jar"
set "FFMPEG=%DIR%ffmpeg.exe"

:: 按常见路径查找 Java 11/17/21
set "JAVA=javaw"
for %%J in (
    "%ProgramFiles%\Eclipse Adoptium\jdk-21*\bin\javaw.exe"
    "%ProgramFiles%\Eclipse Adoptium\jdk-17*\bin\javaw.exe"
    "%ProgramFiles%\Eclipse Adoptium\jdk-11*\bin\javaw.exe"
    "%ProgramFiles%\Microsoft\jdk-21*\bin\javaw.exe"
    "%ProgramFiles%\Microsoft\jdk-17*\bin\javaw.exe"
    "%ProgramFiles%\Microsoft\jdk-11*\bin\javaw.exe"
    "%ProgramFiles%\Java\jdk-21*\bin\javaw.exe"
    "%ProgramFiles%\Java\jdk-17*\bin\javaw.exe"
    "%ProgramFiles%\Java\jdk-11*\bin\javaw.exe"
    "%ProgramFiles(x86)%\Java\jdk-11*\bin\javaw.exe"
) do (
    if exist "%%~J" ( set "JAVA=%%~J" & goto :found )
)
:found

start "" "%JAVA%" ^
  --add-opens java.base/java.lang=ALL-UNNAMED ^
  -Dfile.encoding=UTF-8 ^
  -Dbilidown.ffmpeg.bundled="%FFMPEG%" ^
  -jar "%JAR%"
'@
# 用 UTF-8 BOM 写入，确保中文路径正常
$UTF8BOM = New-Object System.Text.UTF8Encoding $true
[IO.File]::WriteAllText($LAUNCHER, $BAT_CONTENT, $UTF8BOM)

Write-Host ""
Write-Host "✅ 构建成功！" -ForegroundColor Green
Write-Host "   应用位置：$DIST_DIR"
Write-Host ""
Write-Host "使用方式："
Write-Host "  将 '$APP_NAME' 文件夹复制到任意位置，双击 '启动.bat' 运行"
Write-Host ""
Write-Host "注意：需要系统已安装 Java 11 或以上版本"
Write-Host "  下载地址：https://adoptium.net/"
