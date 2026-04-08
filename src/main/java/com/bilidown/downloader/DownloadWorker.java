package com.bilidown.downloader;

import com.bilidown.core.config.AppConfig;
import com.bilidown.core.model.AudioStream;
import com.bilidown.core.model.DownloadTask;
import com.bilidown.core.model.TaskStatus;
import com.bilidown.ffmpeg.FFmpegService;
import com.bilidown.parser.BilibiliApiClient;
import javafx.application.Platform;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.util.concurrent.TimeUnit;

public class DownloadWorker implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(DownloadWorker.class);
    private static final int CHUNK_SIZE = 1024 * 256; // 256KB chunks

    private final DownloadTask task;
    private final AppConfig appConfig;
    private final BilibiliApiClient apiClient;
    private final FFmpegService ffmpegService;

    public DownloadWorker(DownloadTask task, AppConfig appConfig,
                          BilibiliApiClient apiClient, FFmpegService ffmpegService) {
        this.task = task;
        this.appConfig = appConfig;
        this.apiClient = apiClient;
        this.ffmpegService = ffmpegService;
    }

    @Override
    public void run() {
        int maxRetry = appConfig.getMaxRetry();
        for (int attempt = 1; attempt <= maxRetry; attempt++) {
            try {
                executeDownload();
                return;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                updateStatus(TaskStatus.FAILED, "下载被中断");
                return;
            } catch (Exception e) {
                log.error("Download attempt {}/{} failed for {}: {}", attempt, maxRetry, task.getBvid(), e.getMessage());
                if (attempt == maxRetry) {
                    updateStatus(TaskStatus.FAILED, e.getMessage());
                } else {
                    try { Thread.sleep(2000L * attempt); } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
        }
    }

    private void executeDownload() throws Exception {
        if (task.isCancelRequested()) return;

        AudioStream stream = task.getAudioStream();
        if (stream == null) throw new IllegalStateException("音频流未解析");

        String downloadDir = appConfig.getDownloadPath();
        new File(downloadDir).mkdirs();

        String safeTitle = sanitizeFileName(task.getTitle());
        String tmpFile = downloadDir + File.separator + safeTitle + ".tmp";
        String outputFile = downloadDir + File.separator + safeTitle + "." + task.getAudioFormat().getExtension();
        task.setOutputPath(outputFile);

        // 支持断点续传：检查已下载的临时文件大小
        File tmp = new File(tmpFile);
        long resumeFrom = tmp.exists() ? tmp.length() : 0;

        updateStatus(TaskStatus.DOWNLOADING, null);
        downloadWithResume(stream, tmp, resumeFrom);

        if (task.isCancelRequested()) {
            updateStatus(TaskStatus.FAILED, "已取消");
            return;
        }

        // FFmpeg 转换
        updateStatus(TaskStatus.CONVERTING, null);
        ffmpegService.convert(tmpFile, outputFile, task.getAudioFormat());

        // 删除临时文件
        tmp.delete();
        setProgress(1.0);
        updateStatus(TaskStatus.COMPLETED, null);
        log.info("Task completed: {}", outputFile);
    }

    private void downloadWithResume(AudioStream stream, File tmpFile, long resumeFrom) throws Exception {
        String url = stream.getBestUrl();
        OkHttpClient client = apiClient.getHttpClient().newBuilder()
                .readTimeout(60, TimeUnit.SECONDS)
                .build();

        Request.Builder requestBuilder = apiClient.buildRequest(url);
        if (resumeFrom > 0) {
            requestBuilder.header("Range", "bytes=" + resumeFrom + "-");
            task.setDownloadedBytes(resumeFrom);
        }

        try (Response response = client.newCall(requestBuilder.build()).execute()) {
            if (!response.isSuccessful() && response.code() != 206) {
                throw new IOException("HTTP " + response.code());
            }
            long contentLength = response.body() != null ? response.body().contentLength() : -1;
            long totalBytes = resumeFrom + (contentLength > 0 ? contentLength : 0);
            task.setTotalBytes(totalBytes);

            try (InputStream is = response.body().byteStream();
                 FileOutputStream fos = new FileOutputStream(tmpFile, resumeFrom > 0)) {

                byte[] buffer = new byte[CHUNK_SIZE];
                long downloaded = resumeFrom;
                long speedStart = System.currentTimeMillis();
                long speedBytes = 0;
                int read;

                while ((read = is.read(buffer)) != -1) {
                    if (task.isCancelRequested()) return;

                    // 暂停支持
                    while (task.isPauseRequested() && !task.isCancelRequested()) {
                        updateStatus(TaskStatus.PAUSED, null);
                        Thread.sleep(500);
                    }
                    if (task.isCancelRequested()) return;
                    if (task.getStatus() == TaskStatus.PAUSED) {
                        updateStatus(TaskStatus.DOWNLOADING, null);
                    }

                    fos.write(buffer, 0, read);
                    downloaded += read;
                    speedBytes += read;
                    task.setDownloadedBytes(downloaded);

                    // 更新进度和速度（每500ms）
                    long now = System.currentTimeMillis();
                    long elapsed = now - speedStart;
                    if (elapsed >= 500) {
                        double speed = speedBytes * 1000.0 / elapsed;
                        final String speedStr = formatSpeed(speed);
                        final double progress = totalBytes > 0 ? (double) downloaded / totalBytes : 0;
                        Platform.runLater(() -> {
                            task.setProgress(progress);
                            task.setSpeed(speedStr);
                        });
                        speedBytes = 0;
                        speedStart = now;
                    }
                }
                fos.flush();
            }
        }
    }

    private void updateStatus(TaskStatus status, String errorMsg) {
        Platform.runLater(() -> {
            task.setStatus(status);
            if (errorMsg != null) task.setErrorMessage(errorMsg);
            if (status == TaskStatus.COMPLETED || status == TaskStatus.FAILED || status == TaskStatus.PAUSED) {
                task.setSpeed("--");
            }
        });
    }

    private void setProgress(double v) {
        Platform.runLater(() -> task.setProgress(v));
    }

    private String formatSpeed(double bytesPerSec) {
        if (bytesPerSec < 1024) return String.format("%.0f B/s", bytesPerSec);
        if (bytesPerSec < 1024 * 1024) return String.format("%.1f KB/s", bytesPerSec / 1024);
        return String.format("%.1f MB/s", bytesPerSec / (1024 * 1024));
    }

    private String sanitizeFileName(String name) {
        if (name == null) return "unknown";
        return name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
    }
}
