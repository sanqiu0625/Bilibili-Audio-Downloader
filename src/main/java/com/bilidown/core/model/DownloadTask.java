package com.bilidown.core.model;

import javafx.beans.property.*;

import java.util.UUID;

public class DownloadTask {
    private final String id;
    private final StringProperty title = new SimpleStringProperty();
    private final StringProperty author = new SimpleStringProperty();
    private final StringProperty bvid = new SimpleStringProperty();
    private long cid;
    private final ObjectProperty<TaskStatus> status = new SimpleObjectProperty<>(TaskStatus.PENDING);
    private final DoubleProperty progress = new SimpleDoubleProperty(0);
    private final StringProperty speed = new SimpleStringProperty("--");
    private final StringProperty errorMessage = new SimpleStringProperty();
    private AudioFormat audioFormat;
    private AudioQuality audioQuality;
    private String outputPath;
    private String coverUrl;
    private AudioStream audioStream;
    private volatile boolean cancelRequested = false;
    private volatile boolean pauseRequested = false;
    private long downloadedBytes = 0;
    private long totalBytes = 0;

    public DownloadTask(String bvid, long cid, String title, String author) {
        this.id = UUID.randomUUID().toString();
        this.bvid.set(bvid);
        this.cid = cid;
        this.title.set(title);
        this.author.set(author);
    }

    public DownloadTask(String id, String bvid, long cid, String title, String author) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.bvid.set(bvid);
        this.cid = cid;
        this.title.set(title);
        this.author.set(author);
    }

    public String getId() { return id; }

    public StringProperty titleProperty() { return title; }
    public String getTitle() { return title.get(); }
    public void setTitle(String v) { title.set(v); }

    public StringProperty authorProperty() { return author; }
    public String getAuthor() { return author.get(); }
    public void setAuthor(String v) { author.set(v); }

    public StringProperty bvidProperty() { return bvid; }
    public String getBvid() { return bvid.get(); }
    public void setBvid(String v) { bvid.set(v); }

    public long getCid() { return cid; }
    public void setCid(long cid) { this.cid = cid; }

    public ObjectProperty<TaskStatus> statusProperty() { return status; }
    public TaskStatus getStatus() { return status.get(); }
    public void setStatus(TaskStatus v) { status.set(v); }

    public DoubleProperty progressProperty() { return progress; }
    public double getProgress() { return progress.get(); }
    public void setProgress(double v) { progress.set(v); }

    public StringProperty speedProperty() { return speed; }
    public String getSpeed() { return speed.get(); }
    public void setSpeed(String v) { speed.set(v); }

    public StringProperty errorMessageProperty() { return errorMessage; }
    public String getErrorMessage() { return errorMessage.get(); }
    public void setErrorMessage(String v) { errorMessage.set(v); }

    public AudioFormat getAudioFormat() { return audioFormat; }
    public void setAudioFormat(AudioFormat audioFormat) { this.audioFormat = audioFormat; }

    public AudioQuality getAudioQuality() { return audioQuality; }
    public void setAudioQuality(AudioQuality audioQuality) { this.audioQuality = audioQuality; }

    public String getOutputPath() { return outputPath; }
    public void setOutputPath(String outputPath) { this.outputPath = outputPath; }

    public String getCoverUrl() { return coverUrl; }
    public void setCoverUrl(String coverUrl) { this.coverUrl = coverUrl; }

    public AudioStream getAudioStream() { return audioStream; }
    public void setAudioStream(AudioStream audioStream) { this.audioStream = audioStream; }

    public boolean isCancelRequested() { return cancelRequested; }
    public void requestCancel() { this.cancelRequested = true; this.pauseRequested = false; }

    public boolean isPauseRequested() { return pauseRequested; }
    public void requestPause() { this.pauseRequested = true; }
    public void requestResume() { this.pauseRequested = false; }

    public long getDownloadedBytes() { return downloadedBytes; }
    public void setDownloadedBytes(long downloadedBytes) { this.downloadedBytes = downloadedBytes; }

    public long getTotalBytes() { return totalBytes; }
    public void setTotalBytes(long totalBytes) { this.totalBytes = totalBytes; }
}
