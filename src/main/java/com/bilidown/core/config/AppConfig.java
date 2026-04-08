package com.bilidown.core.config;

import com.bilidown.core.model.AudioFormat;
import com.bilidown.core.model.AudioQuality;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import javax.annotation.PostConstruct;
import java.io.File;

@Configuration
public class AppConfig {

    @Value("${bilidown.download.path:${user.home}/BiliDownloads}")
    private String downloadPath;

    @Value("${bilidown.download.threads:3}")
    private int downloadThreads;

    @Value("${bilidown.download.retry:3}")
    private int maxRetry;

    @Value("${bilidown.audio.quality:HIGH}")
    private String audioQuality;

    @Value("${bilidown.audio.format:MP3}")
    private String audioFormat;

    @Value("${bilidown.ffmpeg.path:ffmpeg}")
    private String ffmpegPath;

    @Value("${bilidown.cookie:}")
    private String cookie;

    @Autowired
    private DatabaseService databaseService;

    @PostConstruct
    public void loadPersisted() {
        String path = databaseService.getSetting("download.path", null);
        if (path != null) downloadPath = path;
        String threads = databaseService.getSetting("download.threads", null);
        if (threads != null) { try { downloadThreads = Integer.parseInt(threads); } catch (Exception ignored) {} }
        String retry = databaseService.getSetting("download.retry", null);
        if (retry != null) { try { maxRetry = Integer.parseInt(retry); } catch (Exception ignored) {} }
        String quality = databaseService.getSetting("audio.quality", null);
        if (quality != null) audioQuality = quality;
        String format = databaseService.getSetting("audio.format", null);
        if (format != null) audioFormat = format;
        String ffmpeg = databaseService.getSetting("ffmpeg.path", null);
        if (ffmpeg != null) ffmpegPath = ffmpeg;
        String c = databaseService.getSetting("cookie", null);
        if (c != null) cookie = c;
    }

    public void saveAll() {
        databaseService.setSetting("download.path",    downloadPath);
        databaseService.setSetting("download.threads", String.valueOf(downloadThreads));
        databaseService.setSetting("download.retry",   String.valueOf(maxRetry));
        databaseService.setSetting("audio.quality",    audioQuality);
        databaseService.setSetting("audio.format",     audioFormat);
        databaseService.setSetting("ffmpeg.path",      ffmpegPath);
        databaseService.setSetting("cookie",           cookie != null ? cookie : "");
    }

    public String getDownloadPath() { return downloadPath; }
    public void setDownloadPath(String downloadPath) {
        this.downloadPath = downloadPath;
        new File(downloadPath).mkdirs();
    }

    public int getDownloadThreads() { return downloadThreads; }
    public void setDownloadThreads(int downloadThreads) { this.downloadThreads = downloadThreads; }

    public int getMaxRetry() { return maxRetry; }
    public void setMaxRetry(int maxRetry) { this.maxRetry = maxRetry; }

    public AudioQuality getAudioQuality() {
        try { return AudioQuality.valueOf(audioQuality); } catch (Exception e) { return AudioQuality.HIGH; }
    }
    public void setAudioQuality(AudioQuality q) { this.audioQuality = q.name(); }

    public AudioFormat getAudioFormat() {
        try { return AudioFormat.valueOf(audioFormat); } catch (Exception e) { return AudioFormat.MP3; }
    }
    public void setAudioFormat(AudioFormat f) { this.audioFormat = f.name(); }

    public String getFfmpegPath() { return ffmpegPath; }
    public void setFfmpegPath(String ffmpegPath) { this.ffmpegPath = ffmpegPath; }

    public String getCookie() { return cookie; }
    public void setCookie(String cookie) { this.cookie = cookie; }
}
