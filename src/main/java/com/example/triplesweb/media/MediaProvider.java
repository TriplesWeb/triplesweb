package com.example.triplesweb.media;

public enum MediaProvider {
    YOUTUBE("YouTube"),
    TIKTOK("TikTok"),
    INSTAGRAM("Instagram 릴스");

    private final String label;

    MediaProvider(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
