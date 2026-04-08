package com.bilidown.core.model;

public enum AudioFormat {
    MP3("mp3", "audio/mpeg"),
    M4A("m4a", "audio/mp4"),
    AAC("aac", "audio/aac");

    private final String extension;
    private final String mimeType;

    AudioFormat(String extension, String mimeType) {
        this.extension = extension;
        this.mimeType = mimeType;
    }

    public String getExtension() { return extension; }
    public String getMimeType() { return mimeType; }

    @Override
    public String toString() { return extension.toUpperCase(); }
}
