package com.bilidown.core.model;

public enum TaskStatus {
    PENDING("等待中"),
    PARSING("解析中"),
    DOWNLOADING("下载中"),
    CONVERTING("转换中"),
    PAUSED("已暂停"),
    COMPLETED("已完成"),
    FAILED("失败");

    private final String label;

    TaskStatus(String label) { this.label = label; }

    public String getLabel() { return label; }

    @Override
    public String toString() { return label; }
}
