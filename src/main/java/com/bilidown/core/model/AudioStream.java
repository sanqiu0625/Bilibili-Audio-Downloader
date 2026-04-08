package com.bilidown.core.model;

import java.util.List;

public class AudioStream {
    private int id;
    private String baseUrl;
    private List<String> backupUrls;
    private long bandwidth;
    private long size;
    private String mimeType;
    private String codecs;
    private AudioQuality quality;

    public AudioStream() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public List<String> getBackupUrls() { return backupUrls; }
    public void setBackupUrls(List<String> backupUrls) { this.backupUrls = backupUrls; }
    public long getBandwidth() { return bandwidth; }
    public void setBandwidth(long bandwidth) { this.bandwidth = bandwidth; }
    public long getSize() { return size; }
    public void setSize(long size) { this.size = size; }
    public String getMimeType() { return mimeType; }
    public void setMimeType(String mimeType) { this.mimeType = mimeType; }
    public String getCodecs() { return codecs; }
    public void setCodecs(String codecs) { this.codecs = codecs; }
    public AudioQuality getQuality() { return quality; }
    public void setQuality(AudioQuality quality) { this.quality = quality; }

    public String getBestUrl() {
        if (baseUrl != null && !baseUrl.isEmpty()) return baseUrl;
        if (backupUrls != null && !backupUrls.isEmpty()) return backupUrls.get(0);
        return null;
    }
}
