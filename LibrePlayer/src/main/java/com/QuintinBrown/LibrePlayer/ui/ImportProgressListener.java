package com.QuintinBrown.LibrePlayer.ui;

public interface ImportProgressListener {
    void onProgress(String stage, String message, int current, int total);
}
