package com.bilidown.downloader;

import com.bilidown.core.config.AppConfig;
import com.bilidown.core.config.DatabaseService;
import com.bilidown.core.model.*;
import com.bilidown.ffmpeg.FFmpegService;
import com.bilidown.parser.BilibiliApiClient;
import com.bilidown.parser.PlaylistParser;
import com.bilidown.parser.VideoParser;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.List;
import java.util.concurrent.*;

@Service
public class DownloadManager {

    private static final Logger log = LoggerFactory.getLogger(DownloadManager.class);

    @Autowired private AppConfig appConfig;
    @Autowired private BilibiliApiClient apiClient;
    @Autowired private VideoParser videoParser;
    @Autowired private PlaylistParser playlistParser;
    @Autowired private FFmpegService ffmpegService;
    @Autowired private DatabaseService databaseService;

    private final ObservableList<DownloadTask> taskList = FXCollections.observableArrayList();
    private ExecutorService downloadExecutor;
    private ExecutorService parseExecutor;

    @PostConstruct
    public void init() {
        downloadExecutor = Executors.newFixedThreadPool(appConfig.getDownloadThreads());
        parseExecutor = Executors.newFixedThreadPool(2);
        databaseService.loadTasks().forEach(taskList::add);
    }

    @PreDestroy
    public void shutdown() {
        downloadExecutor.shutdownNow();
        parseExecutor.shutdownNow();
    }

    public ObservableList<DownloadTask> getTaskList() { return taskList; }

    /**
     * 直接通过已解析的 VideoInfo 提交任务（用于视频列表手动选择后批量入队）
     */
    public void submitVideoInfo(VideoInfo info, AudioQuality quality, AudioFormat format) {
        parseExecutor.submit(() -> {
            try {
                VideoInfo fullInfo = videoParser.parseVideoInfo(info.getBvid());
                List<VideoInfo.PageInfo> pages = fullInfo.getPages();
                if (pages != null && !pages.isEmpty()) {
                    addTask(fullInfo, pages.get(0), quality, format);
                }
            } catch (Exception e) {
                log.error("submitVideoInfo failed for {}: {}", info.getBvid(), e.getMessage(), e);
                showError("解析失败 [" + info.getTitle() + "]：" + e.getMessage());
            }
        });
    }

    /**
     * 解析URL并加入下载任务（异步）
     * 支持：单视频、多P视频、UP主空间、系列、合集
     */
    public void submitUrl(String url, AudioQuality quality, AudioFormat format) {
        parseExecutor.submit(() -> {
            try {
                String bvid = videoParser.extractBvid(url);
                if (bvid != null) {
                    // 单视频或多P
                    VideoInfo info = videoParser.parseVideoInfo(bvid);
                    List<VideoInfo.PageInfo> pages = info.getPages();
                    if (pages != null && pages.size() > 1) {
                        // 多P视频：解析所有分P
                        int targetPage = videoParser.extractPage(url);
                        if (targetPage > 1 && targetPage <= pages.size()) {
                            // 只下载指定分P
                            VideoInfo.PageInfo page = pages.get(targetPage - 1);
                            addTask(info, page, quality, format);
                        } else {
                            // 全部分P
                            for (VideoInfo.PageInfo page : pages) {
                                addTask(info, page, quality, format);
                            }
                        }
                    } else if (pages != null && !pages.isEmpty()) {
                        addTask(info, pages.get(0), quality, format);
                    }
                } else if (url.contains("space.bilibili.com")) {
                    // UP主空间
                    String mid = playlistParser.extractMid(url);
                    if (mid != null) {
                        String seasonId = playlistParser.extractSeasonId(url);
                        List<VideoInfo> videos;
                        if (seasonId != null) {
                            videos = playlistParser.parseSeasonVideos(mid, seasonId);
                        } else {
                            String seriesId = playlistParser.extractSeriesId(url);
                            if (seriesId != null) {
                                videos = playlistParser.parseSeriesVideos(seriesId);
                            } else {
                                videos = playlistParser.parseSpaceVideos(mid);
                            }
                        }
                        for (VideoInfo v : videos) {
                            VideoInfo fullInfo = videoParser.parseVideoInfo(v.getBvid());
                            if (fullInfo.getPages() != null && !fullInfo.getPages().isEmpty()) {
                                addTask(fullInfo, fullInfo.getPages().get(0), quality, format);
                            }
                        }
                    }
                } else {
                    log.warn("Unrecognized URL format: {}", url);
                    showError("无法识别的链接格式，请输入 Bilibili 视频或合集链接");
                }
            } catch (Exception e) {
                log.error("URL parsing failed: {}", e.getMessage(), e);
                showError("解析失败：" + e.getMessage());
            }
        });
    }

    private void addTask(VideoInfo info, VideoInfo.PageInfo page, AudioQuality quality, AudioFormat format) {
        String title = info.getPages() != null && info.getPages().size() > 1
                ? info.getTitle() + " - " + page.getPartTitle()
                : info.getTitle();
        DownloadTask task = new DownloadTask(info.getBvid(), page.getCid(), title, info.getAuthor());
        task.setAudioQuality(quality);
        task.setAudioFormat(format);
        task.setCoverUrl(info.getCoverUrl());
        task.setStatus(TaskStatus.PENDING);
        Platform.runLater(() -> {
            task.statusProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal == TaskStatus.COMPLETED || newVal == TaskStatus.FAILED) {
                    databaseService.upsertTask(task);
                }
            });
            taskList.add(task);
        });
        startTask(task);
    }

    /**
     * 启动任务（解析音频流 → 下载）
     */
    private void startTask(DownloadTask task) {
        downloadExecutor.submit(() -> {
            try {
                if (task.isCancelRequested()) return;
                Platform.runLater(() -> task.setStatus(TaskStatus.PARSING));
                List<AudioStream> streams = videoParser.parseAudioStreams(task.getBvid(), task.getCid());
                AudioStream best = videoParser.selectBestStream(streams, task.getAudioQuality());
                if (best == null) {
                    Platform.runLater(() -> {
                        task.setStatus(TaskStatus.FAILED);
                        task.setErrorMessage("未找到可用音频流");
                    });
                    return;
                }
                task.setAudioStream(best);
                new DownloadWorker(task, appConfig, apiClient, ffmpegService).run();
            } catch (Exception e) {
                log.error("Task failed: {}", e.getMessage(), e);
                Platform.runLater(() -> {
                    task.setStatus(TaskStatus.FAILED);
                    task.setErrorMessage(e.getMessage());
                });
            }
        });
    }

    public void pauseTask(DownloadTask task) {
        if (task.getStatus() == TaskStatus.DOWNLOADING) {
            task.requestPause();
        }
    }

    public void resumeTask(DownloadTask task) {
        if (task.getStatus() == TaskStatus.PAUSED) {
            task.requestResume();
            task.setStatus(TaskStatus.DOWNLOADING);
        }
    }

    public void cancelTask(DownloadTask task) {
        task.requestCancel();
        Platform.runLater(() -> {
            task.setStatus(TaskStatus.FAILED);
            task.setErrorMessage("已取消");
        });
    }

    public void retryTask(DownloadTask task) {
        task.requestResume();
        task.setDownloadedBytes(0);
        task.setTotalBytes(0);
        Platform.runLater(() -> {
            task.setStatus(TaskStatus.PENDING);
            task.setProgress(0);
            task.setSpeed("--");
            task.setErrorMessage(null);
        });
        startTask(task);
    }

    public void removeTask(DownloadTask task) {
        task.requestCancel();
        Platform.runLater(() -> {
            taskList.remove(task);
            databaseService.deleteTask(task.getId());
        });
    }

    public void updateThreadCount(int threads) {
        downloadExecutor.shutdown();
        downloadExecutor = Executors.newFixedThreadPool(threads);
    }

    private void showError(String msg) {
        log.error(msg);
    }
}
