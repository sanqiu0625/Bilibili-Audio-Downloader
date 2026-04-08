#!/usr/bin/env bash
# =============================================================
# build_windows_on_mac.sh — 在 Mac 上为 Windows 构建安装包
# 用法：bash build_windows_on_mac.sh
# 产物：dist/Bilibili音频下载器-Windows.zip
#       解压后双击 启动.bat 即可运行（需 Windows 系统已装 Java 11+）
# 前提：Mac 上已安装 Java 11+、Maven、curl、unzip
# =============================================================
set -e

APP_NAME="Bilibili音频下载器"
APP_VERSION="1.0.0"
JAR_NAME="bilibili-audio-downloader-${APP_VERSION}.jar"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
DIST_DIR="$SCRIPT_DIR/dist"
WIN_DIR="$DIST_DIR/${APP_NAME}-Windows"
FFMPEG_CACHE="$SCRIPT_DIR/ffmpeg-bin"
FFMPEG_WIN_EXE="$FFMPEG_CACHE/ffmpeg-win.exe"
JRE_CACHE="$SCRIPT_DIR/jre-cache"
JRE_WIN_BIN="$JRE_CACHE/win64/bin/javaw.exe"
ZIP_OUT="$DIST_DIR/${APP_NAME}-Windows.zip"

# ── 1. 构建 Fat JAR ──────────────────────────────────────────
echo "=== [1/5] 构建 Fat JAR ==="
cd "$SCRIPT_DIR"

# 若 macOS 打包已跑过且 JAR 备份存在则跳过重新编译
JAR_BACKUP="$DIST_DIR/app.jar"
if [ -f "$JAR_BACKUP" ]; then
    echo "    ✓ 使用已有备份 $JAR_BACKUP（跳过 Maven 构建）"
else
    mvn -q clean package -DskipTests
    JAR_PATH="$SCRIPT_DIR/target/$JAR_NAME"
    [ -f "$JAR_PATH" ] || { echo "❌ JAR 未找到: $JAR_PATH"; exit 1; }
    mkdir -p "$DIST_DIR"
    cp "$JAR_PATH" "$JAR_BACKUP"
    echo "    ✓ $JAR_PATH"
fi

# ── 2. 内置 Windows JRE（Adoptium Temurin 11，Win x64）─────────
echo "=== [2/5] 准备 Windows JRE ==="
mkdir -p "$JRE_CACHE"
if [ ! -f "$JRE_WIN_BIN" ]; then
    echo "    下载 Temurin JRE 11 (Windows x64) ..."
    JRE_ZIP="$JRE_CACHE/jre-win64.zip"
    ADOPTIUM_URL="https://api.adoptium.net/v3/binary/latest/11/ga/windows/x64/jre/hotspot/normal/eclipse"
    TUNA_DIR="https://mirrors.tuna.tsinghua.edu.cn/Adoptium/11/jre/x64/windows/"

    if ! curl -fL --progress-bar --connect-timeout 20 --max-time 600 \
            -o "$JRE_ZIP" "$ADOPTIUM_URL" 2>/dev/null; then
        echo "    官方源失败，切换清华大学镜像..."
        JRE_FILENAME=$(curl -s --connect-timeout 15 "$TUNA_DIR" 2>/dev/null | \
            grep -oE 'OpenJDK11U-jre_x64_windows_hotspot_[0-9._]+\.zip' | sort -V | tail -1)
        [ -z "$JRE_FILENAME" ] && JRE_FILENAME="OpenJDK11U-jre_x64_windows_hotspot_11.0.25_9.zip"
        echo "    文件：$JRE_FILENAME"
        curl -fL --progress-bar --connect-timeout 20 --max-time 600 \
            -o "$JRE_ZIP" "${TUNA_DIR}${JRE_FILENAME}"
    fi
    TMP_JRE="$JRE_CACHE/win_tmp"
    rm -rf "$TMP_JRE" && mkdir -p "$TMP_JRE"
    unzip -q "$JRE_ZIP" -d "$TMP_JRE"
    rm -f "$JRE_ZIP"
    # Adoptium Windows JRE zip 顶层目录即 jdk-11.x.y+z-jre/
    JRE_ROOT=$(find "$TMP_JRE" -maxdepth 1 -type d -name "jdk-*jre" | head -1)
    [ -n "$JRE_ROOT" ] || { echo "❌ JRE 解压结构异常"; exit 1; }
    rm -rf "$JRE_CACHE/win64"
    mv "$JRE_ROOT" "$JRE_CACHE/win64"
    rm -rf "$TMP_JRE"
    echo "    ✓ Windows JRE 下载完成"
else
    echo "    ✓ Windows JRE 已缓存，跳过下载"
fi

# ── 3. 准备 FFmpeg（Windows x64）────────────────────────
echo "=== [3/5] 准备 Windows FFmpeg ==="
mkdir -p "$FFMPEG_CACHE"

if [ ! -f "$FFMPEG_WIN_EXE" ]; then
    echo "    下载 FFmpeg (Windows x64) from GitHub BtbN builds ..."
    WIN_ZIP="$FFMPEG_CACHE/ffmpeg-win.zip"
    curl -fL --progress-bar \
        -o "$WIN_ZIP" \
        "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/ffmpeg-master-latest-win64-gpl.zip"

    echo "    解压中..."
    TMP_UNZIP="$FFMPEG_CACHE/win_tmp"
    rm -rf "$TMP_UNZIP"
    unzip -q "$WIN_ZIP" -d "$TMP_UNZIP"
    rm -f "$WIN_ZIP"

    # 在解压目录中找 ffmpeg.exe
    FOUND=$(find "$TMP_UNZIP" -name "ffmpeg.exe" | head -1)
    [ -n "$FOUND" ] || { echo "❌ 解压后未找到 ffmpeg.exe"; exit 1; }
    cp "$FOUND" "$FFMPEG_WIN_EXE"
    rm -rf "$TMP_UNZIP"
    echo "    ✓ ffmpeg.exe 已缓存"
else
    echo "    ✓ Windows FFmpeg 已缓存，跳过下载"
fi

# ── 4. 组装 Windows 发行目录 ──────────────────────────────
echo "=== [4/5] 组装 Windows 发行目录 ==="
rm -rf "$WIN_DIR"
mkdir -p "$WIN_DIR"

cp "$JAR_BACKUP"      "$WIN_DIR/app.jar"
cp "$FFMPEG_WIN_EXE"  "$WIN_DIR/ffmpeg.exe"
cp -R "$JRE_CACHE/win64" "$WIN_DIR/jre"

# 创建 启动.bat（优先内置 JRE，不弹黑色控制台）
cat > "$WIN_DIR/启动.bat" << 'BAT_EOF'
@echo off
setlocal enabledelayedexpansion
set "DIR=%~dp0"
set "JAR=%DIR%app.jar"
set "FFMPEG=%DIR%ffmpeg.exe"

:: 优先使用内置 JRE
set "JAVA=%DIR%jre\bin\javaw.exe"
if not exist "%JAVA%" (
    :: 降级：按常见安装路径查找系统 Java
    set "JAVA=javaw"
    for %%J in (
        "%ProgramFiles%\Eclipse Adoptium\jdk-21*\bin\javaw.exe"
        "%ProgramFiles%\Eclipse Adoptium\jdk-17*\bin\javaw.exe"
        "%ProgramFiles%\Eclipse Adoptium\jdk-11*\bin\javaw.exe"
        "%ProgramFiles%\Microsoft\jdk-21*\bin\javaw.exe"
        "%ProgramFiles%\Microsoft\jdk-17*\bin\javaw.exe"
        "%ProgramFiles%\Microsoft\jdk-11*\bin\javaw.exe"
        "%ProgramFiles%\Java\jdk-17*\bin\javaw.exe"
        "%ProgramFiles%\Java\jdk-11*\bin\javaw.exe"
    ) do (
        if exist "%%~J" ( set "JAVA=%%~J" & goto :found )
    )
    :found
)

start "" "%JAVA%" ^
  --add-opens java.base/java.lang=ALL-UNNAMED ^
  -Dfile.encoding=UTF-8 ^
  -Dbilidown.ffmpeg.bundled="%FFMPEG%" ^
  -jar "%JAR%"
BAT_EOF

# 创建简要说明
cat > "$WIN_DIR/说明.txt" << 'README_EOF'
Bilibili 音频下载器 - Windows 版

【启动方法】
  双击 "启动.bat" 即可运行（无需安装 Java）

【文件说明】
  app.jar       — 程序主体（跨平台 JAR）
  ffmpeg.exe    — 音频转换工具（内置）
  jre/          — Java 11 运行环境（内置，无需另装）
  启动.bat      — Windows 启动脚本
README_EOF

echo "    ✓ 目录结构："
ls -1 "$WIN_DIR"

# ── 5. 打 ZIP ─────────────────────────────────────────────────
echo "=== [5/5] 打包为 ZIP ==="
rm -f "$ZIP_OUT"
(cd "$DIST_DIR" && zip -qr "${APP_NAME}-Windows.zip" "${APP_NAME}-Windows/")
echo "    ✓ $ZIP_OUT"

echo ""
echo "✅ Windows 包构建成功！"
echo ""
echo "分发方式："
echo "  将 '${APP_NAME}-Windows.zip' 发给 Windows 用户"
echo "  解压后双击 '启动.bat' 即可运行（无需安装 Java）"
