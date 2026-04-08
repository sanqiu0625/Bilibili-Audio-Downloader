# Bilibili 音频下载器

一个基于 Java 11 + Spring Boot + JavaFX 的 Bilibili 视频音频提取工具。

## 功能特性

- ✅ 单视频音频提取（BV号解析）
- ✅ 合集/系列/UP主空间批量下载
- ✅ 多P视频支持（全部或指定分P）
- ✅ 音质选择（64/132/192 kbps）
- ✅ 格式支持（MP3 / M4A / AAC）
- ✅ 多线程下载 + 断点续传
- ✅ 任务管理（暂停/继续/删除/重试）
- ✅ FFmpeg 自动音频转换
- ✅ Cookie 登录支持（获取更高音质）
- ✅ ID3 标签写入

## 环境要求

| 依赖 | 版本 |
|------|------|
| Java | 11+ |
| Maven | 3.6+ |
| FFmpeg | 任意版本（需在 PATH 中） |

## 安装 FFmpeg（macOS）

```bash
brew install ffmpeg
```

## 构建运行

```bash
# 进入项目目录
cd bilibili-audio-downloader

# 构建
mvn clean package -DskipTests

# 运行
java --module-path "$(find ~/.m2 -name 'javafx-controls-11*.jar' | head -1 | xargs dirname)" \
     --add-modules javafx.controls,javafx.fxml \
     -jar target/bilibili-audio-downloader-1.0.0.jar
```

### 更简单的运行方式（推荐）

```bash
mvn spring-boot:run
```

> **注意**：Spring Boot 运行 JavaFX 应用时，需确保 OpenJFX 已在 Maven 本地仓库中。

## 使用方法

### 1. 解析下载

- 在「解析下载」Tab 粘贴 Bilibili 链接
- 点击「解析」查看视频信息
- 选择音质和格式后点击「加入下载」

### 支持的链接格式

```
# 单视频
https://www.bilibili.com/video/BVxxxxxxxxxx

# 多P视频（指定分P）
https://www.bilibili.com/video/BVxxxxxxxxxx?p=3

# UP主空间（全部视频）
https://space.bilibili.com/123456789

# UP主合集
https://space.bilibili.com/123456789/channel/collectiondetail?sid=12345

# UP主系列
https://space.bilibili.com/123456789/channel/series?sid=12345
```

### 2. 任务管理

在「任务管理」Tab 查看所有下载任务，支持：
- 暂停 / 继续
- 删除任务
- 失败重试
- 清除已完成

### 3. 设置

在「设置」Tab 配置：
- 下载目录
- 默认音质/格式
- 下载线程数（1-8）
- FFmpeg 路径
- Bilibili Cookie（可选，用于高音质）

## 获取 Cookie（可选）

登录 Bilibili 后，浏览器按 F12 → Network → 任意 bilibili.com 请求 → Request Headers → 复制 `Cookie` 字段内容，粘贴到设置页面。

## 项目结构

```
src/main/java/com/bilidown/
├── BiliDownApplication.java          # 主入口
├── core/
│   ├── model/                        # 数据模型
│   │   ├── VideoInfo.java
│   │   ├── AudioStream.java
│   │   ├── DownloadTask.java
│   │   ├── TaskStatus.java
│   │   ├── AudioQuality.java
│   │   └── AudioFormat.java
│   └── config/AppConfig.java         # 应用配置
├── parser/
│   ├── BilibiliApiClient.java        # HTTP客户端 + WBI签名
│   ├── VideoParser.java              # 单视频解析
│   └── PlaylistParser.java           # 合集/系列解析
├── downloader/
│   ├── DownloadManager.java          # 任务队列管理
│   └── DownloadWorker.java           # 多线程下载工作者
├── ffmpeg/
│   └── FFmpegService.java            # 音频格式转换
└── ui/
    ├── JavaFxApplication.java        # JavaFX入口
    ├── StageInitializer.java         # 窗口初始化
    └── controller/
        ├── MainController.java       # 解析下载页
        ├── TaskController.java       # 任务管理页
        └── SettingsController.java   # 设置页
```

## 技术说明

### Bilibili API
- 视频信息：`/x/web-interface/view?bvid={bvid}`
- 音频流（DASH）：`/x/player/wbi/playurl?bvid={bvid}&cid={cid}&fnval=16`
- WBI 签名：自动计算 `w_rid` 和 `wts` 参数

### 音质代码
| 音质 | 代码 | 码率 |
|------|------|------|
| 普通音质 | 30216 | 64 kbps |
| 高音质 | 30232 | 132 kbps |
| 最高音质 | 30280 | 192 kbps |

### 下载流程
```
URL → 解析BV号 → 获取视频信息(cid) → 获取DASH音频流 → 多线程分片下载 → FFmpeg转换格式
```
