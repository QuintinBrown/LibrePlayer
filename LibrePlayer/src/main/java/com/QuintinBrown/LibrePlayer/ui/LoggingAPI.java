package com.QuintinBrown.LibrePlayer.ui;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LoggingAPI {
    private final Logger LOGGER = LoggerFactory.getLogger(LoggingAPI.class);

    public void logError(String message) {
        LOGGER.error("Error from JavaScript: {}", message);
    }

    public void logWarn(String message) {
        LOGGER.warn("Warn from JavaScript: {}", message);
    }

    public void logInfo(String message) {
        LOGGER.info("Info from JavaScript: {}", message);
    }

    public void logDebug(String message) {
        LOGGER.info("Debug from JavaScript: {}", message);
    }
}
