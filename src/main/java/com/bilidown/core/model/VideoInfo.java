package com.bilidown.core.model;

import java.util.List;

public class VideoInfo {
    private String bvid;
    private long aid;
    private String title;
    private String author;
    private long authorMid;
    private String coverUrl;
    private int duration;
    private String description;
    private List<PageInfo> pages;

    public VideoInfo() {}

    public static class PageInfo {
        private long cid;
        private int part;
        private String partTitle;
        private int duration;

        public PageInfo() {}

        public long getCid() { return cid; }
        public void setCid(long cid) { this.cid = cid; }
        public int getPart() { return part; }
        public void setPart(int part) { this.part = part; }
        public String getPartTitle() { return partTitle; }
        public void setPartTitle(String partTitle) { this.partTitle = partTitle; }
        public int getDuration() { return duration; }
        public void setDuration(int duration) { this.duration = duration; }
    }

    public String getBvid() { return bvid; }
    public void setBvid(String bvid) { this.bvid = bvid; }
    public long getAid() { return aid; }
    public void setAid(long aid) { this.aid = aid; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }
    public long getAuthorMid() { return authorMid; }
    public void setAuthorMid(long authorMid) { this.authorMid = authorMid; }
    public String getCoverUrl() { return coverUrl; }
    public void setCoverUrl(String coverUrl) { this.coverUrl = coverUrl; }
    public int getDuration() { return duration; }
    public void setDuration(int duration) { this.duration = duration; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public List<PageInfo> getPages() { return pages; }
    public void setPages(List<PageInfo> pages) { this.pages = pages; }
}
