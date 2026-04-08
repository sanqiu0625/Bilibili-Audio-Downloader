package com.bilidown.core.model;

public enum AudioQuality {
    LOW(30216, "普通音质 64kbps"),
    MEDIUM(30232, "高音质 132kbps"),
    HIGH(30280, "最高音质 192kbps");

    private final int code;
    private final String label;

    AudioQuality(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public int getCode() { return code; }
    public String getLabel() { return label; }

    @Override
    public String toString() { return label; }
}
