#!/usr/bin/env bash
# ============================================================
# build_app.sh — 构建 Bilibili音频下载器.app（内置FFmpeg）
# 用法：bash build_app.sh
# 产物：dist/Bilibili音频下载器.app  可直接拖入 /Applications
# 前提：已安装 Java 11+（无需 jpackage）
# ============================================================
set -e

APP_NAME="Bilibili音频下载器"
APP_VERSION="1.0.0"
JAR_NAME="bilibili-audio-downloader-${APP_VERSION}.jar"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
DIST_DIR="$SCRIPT_DIR/dist"
FFMPEG_CACHE="$SCRIPT_DIR/ffmpeg-bin"
FFMPEG_BIN="$FFMPEG_CACHE/ffmpeg"
JRE_CACHE="$SCRIPT_DIR/jre-cache"
JRE_MAC_BIN="$JRE_CACHE/mac-aarch64/bin/java"

# ── 1. 构建 Fat JAR ──────────────────────────────────────────
echo "=== [1/4] 构建 Fat JAR ==="
cd "$SCRIPT_DIR"
mvn -q clean package -DskipTests
JAR_PATH="$SCRIPT_DIR/target/$JAR_NAME"
[ -f "$JAR_PATH" ] || { echo "❌ JAR 未找到: $JAR_PATH"; exit 1; }
mkdir -p "$DIST_DIR"
JAR_BACKUP="$DIST_DIR/app.jar"
cp "$JAR_PATH" "$JAR_BACKUP"
echo "    ✓ $JAR_PATH (已备份至 $JAR_BACKUP)"

# ── 2. 内置 JRE（Adoptium Temurin 11，macOS aarch64）────────
echo "=== [2/5] 准备 macOS JRE ==="
mkdir -p "$JRE_CACHE"
if [ ! -x "$JRE_MAC_BIN" ]; then
    echo "    下载 Temurin JRE 11 (macOS aarch64) ..."
    JRE_TGZ="$JRE_CACHE/jre-mac-aarch64.tar.gz"
    ADOPTIUM_URL="https://api.adoptium.net/v3/binary/latest/11/ga/mac/aarch64/jre/hotspot/normal/eclipse"
    TUNA_DIR="https://mirrors.tuna.tsinghua.edu.cn/Adoptium/11/jre/aarch64/mac/"

    if ! curl -fL --progress-bar --connect-timeout 20 --max-time 600 \
            -o "$JRE_TGZ" "$ADOPTIUM_URL" 2>/dev/null; then
        echo "    官方源失败，切换清华大学镜像..."
        JRE_FILENAME=$(curl -s --connect-timeout 15 "$TUNA_DIR" 2>/dev/null | \
            grep -oE 'OpenJDK11U-jre_aarch64_mac_hotspot_[0-9._]+\.tar\.gz' | sort -V | tail -1)
        [ -z "$JRE_FILENAME" ] && JRE_FILENAME="OpenJDK11U-jre_aarch64_mac_hotspot_11.0.25_9.tar.gz"
        echo "    文件：$JRE_FILENAME"
        curl -fL --progress-bar --connect-timeout 20 --max-time 600 \
            -o "$JRE_TGZ" "${TUNA_DIR}${JRE_FILENAME}"
    fi
    TMP_JRE="$JRE_CACHE/mac_tmp"
    rm -rf "$TMP_JRE" && mkdir -p "$TMP_JRE"
    tar -xzf "$JRE_TGZ" -C "$TMP_JRE"
    rm -f "$JRE_TGZ"
    # 结构1: tmp/jdk-11.x-jre/Contents/Home/  (macOS bundle 格式)
    # 结构2: tmp/jdk-11.x-jre/bin/java        (扁平格式)
    HOME_DIR=$(find "$TMP_JRE" -maxdepth 4 -name "Home" -type d | head -1)
    if [ -n "$HOME_DIR" ]; then
        JRE_ROOT=$(dirname "$(dirname "$HOME_DIR")")
    else
        JRE_ROOT=$(find "$TMP_JRE" -maxdepth 2 -name "bin" -type d | head -1 | xargs dirname)
    fi
    [ -n "$JRE_ROOT" ] || { echo "❌ JRE 解压结构异常"; ls -R "$TMP_JRE"; exit 1; }
    rm -rf "$JRE_CACHE/mac-aarch64"
    mv "$JRE_ROOT" "$JRE_CACHE/mac-aarch64"
    rm -rf "$TMP_JRE"
    # 规范化：确保 mac-aarch64/bin/java 可用（Contents/Home 结构时创建软链接）
    if [ ! -f "$JRE_CACHE/mac-aarch64/bin/java" ] && \
       [ -f "$JRE_CACHE/mac-aarch64/Contents/Home/bin/java" ]; then
        ln -s "Contents/Home/bin" "$JRE_CACHE/mac-aarch64/bin"
    fi
    echo "    ✓ JRE 下载完成"
else
    echo "    ✓ macOS JRE 已缓存，跳过下载"
fi

# ── 3. 下载 FFmpeg ────────────────────────────────────────────
echo "=== [3/5] 准备 FFmpeg ==="
mkdir -p "$FFMPEG_CACHE"
if [ ! -f "$FFMPEG_BIN" ]; then
  echo "    下载 FFmpeg (macOS universal) from evermeet.cx ..."
  TMP_ZIP="$FFMPEG_CACHE/ffmpeg.zip"
  curl -fL -o "$TMP_ZIP" "https://evermeet.cx/ffmpeg/getrelease/zip"
  unzip -o "$TMP_ZIP" -d "$FFMPEG_CACHE"
  rm -f "$TMP_ZIP"
  chmod +x "$FFMPEG_BIN"
  echo "    ✓ FFmpeg 下载完成"
else
  echo "    ✓ FFmpeg 已缓存，跳过下载"
fi

# ── 4. 组装 .app 目录结构 ─────────────────────────────────────
echo "=== [4/5] 组装 .app 包 ==="
APP_BUNDLE="$DIST_DIR/${APP_NAME}.app"
CONTENTS="$APP_BUNDLE/Contents"
MACOS_DIR="$CONTENTS/MacOS"
RES_DIR="$CONTENTS/Resources"

rm -rf "$APP_BUNDLE"
mkdir -p "$MACOS_DIR" "$RES_DIR"

# 复制 JAR、FFmpeg、JRE 到 Resources
cp "$JAR_BACKUP" "$RES_DIR/app.jar"
cp "$FFMPEG_BIN" "$RES_DIR/ffmpeg"
chmod +x "$RES_DIR/ffmpeg"
cp -R "$JRE_CACHE/mac-aarch64" "$RES_DIR/jre"

# 创建启动脚本（Contents/MacOS/BiliDown）
LAUNCHER="$MACOS_DIR/BiliDown"
cat > "$LAUNCHER" <<'LAUNCHER_EOF'
#!/usr/bin/env bash
DIR="$(cd "$(dirname "$0")" && pwd)"
JAR="$DIR/../Resources/app.jar"
FFMPEG="$DIR/../Resources/ffmpeg"
BUNDLED_JAVA="$DIR/../Resources/jre/bin/java"

# 优先使用内置 JRE
if [ -x "$BUNDLED_JAVA" ]; then
    JAVA="$BUNDLED_JAVA"
else
    for c in \
        "$(/usr/libexec/java_home -v 11 2>/dev/null)/bin/java" \
        "$(/usr/libexec/java_home -v 17 2>/dev/null)/bin/java" \
        "$(/usr/libexec/java_home 2>/dev/null)/bin/java" \
        "/usr/bin/java"; do
      [ -x "$c" ] && JAVA="$c" && break
    done
    JAVA="${JAVA:-java}"
fi

exec "$JAVA" \
  --add-opens java.base/java.lang=ALL-UNNAMED \
  -Dfile.encoding=UTF-8 \
  -Dbilidown.ffmpeg.bundled="$FFMPEG" \
  -jar "$JAR"
LAUNCHER_EOF
chmod +x "$LAUNCHER"

# 创建 Info.plist
cat > "$CONTENTS/Info.plist" <<'PLIST_EOF'
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN"
  "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>CFBundleIdentifier</key>
    <string>com.bilidown.app</string>
    <key>CFBundleName</key>
    <string>Bilibili音频下载器</string>
    <key>CFBundleDisplayName</key>
    <string>Bilibili音频下载器</string>
    <key>CFBundleVersion</key>
    <string>1.0.0</string>
    <key>CFBundleExecutable</key>
    <string>BiliDown</string>
    <key>CFBundlePackageType</key>
    <string>APPL</string>
    <key>NSHighResolutionCapable</key>
    <true/>
    <key>LSMinimumSystemVersion</key>
    <string>11.0</string>
    <key>NSAppleEventsUsageDescription</key>
    <string>用于下载 Bilibili 音频</string>
</dict>
</plist>
PLIST_EOF

# ── 5. 移除 Gatekeeper 隔离属性 ──────────────────────────────
echo "=== [5/5] 移除隔离属性（Gatekeeper）==="
xattr -cr "$APP_BUNDLE" 2>/dev/null || true

echo ""
echo "✅ 构建成功！"
echo "   应用位置：$APP_BUNDLE"
echo ""
echo "安装方式："
echo "  将 '${APP_NAME}.app' 拖入 /Applications 文件夹，双击启动"
echo ""
echo "注意：需要系统已安装 Java 11 或以上版本"
echo "  检查：java -version"
echo "  安装：brew install --cask temurin@11"
