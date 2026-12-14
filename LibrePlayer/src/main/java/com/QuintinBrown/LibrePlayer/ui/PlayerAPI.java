package com.QuintinBrown.LibrePlayer.ui;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.QuintinBrown.LibrePlayer.playback.PlaybackState;
import com.QuintinBrown.LibrePlayer.playback.Player;
import com.QuintinBrown.LibrePlayer.playback.RepeatMode;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class PlayerAPI {

    private final Controller controller;
    private final Player player;
    private final LibraryController libraryController;

    private final Logger logger = LoggerFactory.getLogger(PlayerAPI.class);

    public PlayerAPI(Controller controller, LibraryController libraryController) {
        this.controller = controller;
        this.player = controller.getPlayer();
        this.libraryController = libraryController;
    }

    // Playback controls

    public void openFile() {
        logger.info("PlayerAPI: openFile called");
        controller.openFile();
    }

    public void play() {
        logger.info("PlayerAPI: play called");
        controller.play();
    }

    public void pause() {
        logger.info("PlayerAPI: pause called");
        controller.pause();
    }

    public void togglePlayPause() {
        logger.info("PlayerAPI: togglePlayPause called");
        controller.togglePlayPause();
    }

    public void setVolume(float volume) {
        logger.info("PlayerAPI: setVolume called");
        controller.setVolume(volume);
    }
    
    // Playback information

    public boolean isPlaying() {
        return player.getState() == PlaybackState.PLAYING;
    }

    public boolean isPaused() {
        return player.getState() == PlaybackState.PAUSED;
    }

    public boolean isStopped() {
        return player.getState() == PlaybackState.STOPPED;
    }

    public void playTrack(String trackID) {
        logger.info("playerAPI: playTrack called with ID {}", trackID);
        controller.playTrack(Long.parseLong(trackID));
    }

    public void playNextTrack() {
        logger.info("playerAPI: Playing next track");
        controller.playNextTrack();
    }

    public void playPreviousTrack() {
        logger.info("playerAPI: Playing previous track");
        controller.playPreviousTrack();
    }

    public String getCurrentTrackID() {
        Long id = controller.getCurrentTrackID();
        return String.valueOf(id);
    }

    public String getCurrentTrackMetadata() {

        Long trackID = controller.getCurrentTrackID();

        if (trackID == null) {
            logger.warn("No current track ID available");
            return null;
        }

        String metadata = libraryController.getTrackMetadata(trackID);
        logger.info("Current track metadata {}", metadata);

        return metadata;
    }

    public String getPlaybackQueue() {
        JsonArray queue = new JsonArray();

        for (Long trackID : controller.getPlaybackQueue()) {
            String metadata = libraryController.getTrackMetadata(trackID);

            if (metadata == null) {
                continue;
            }

            JsonObject track = JsonParser.parseString(metadata).getAsJsonObject();
            queue.add(track);
        }

        return queue.toString();
    }

    public void emptyQueue() {
        logger.info("playerAPI: emptyQueue called");
        controller.emptyQueue();
        logger.info("playerAPI: queue cleared");
    }

    public String getCurrentQueueIndex() {
        logger.debug("playerAPI: getCurrentQueueIndex called");
        long index = controller.getQueueIndex();
        logger.debug("playerAPI: Current queue index is: {}", index);
        return String.valueOf(index);
    }

    public void playQueuedTrack(int index) {
        logger.info("playerAPI: playQueuedTrack called");
        controller.playTrackAtQueue(index);
        logger.info("playerAPI: playing queued track at index {}", index);
    }

    public void playTrackNext(String trackID) {
        controller.playTrackNext(Long.parseLong(trackID));
    }

    public void addTrackToQueue(String trackID) {
        controller.addTrackToQueue(Long.parseLong(trackID));
    }

    public void playAlbumNext(String albumID) {
        controller.playAlbumNext(Long.parseLong(albumID));
    }

    public void addAlbumToQueue(String albumID) {
        controller.addAlbumToQueue(Long.parseLong(albumID));
    }

    public void seek(Double positionSeconds) {
        Duration seekTime = Duration.ofMillis((long) (positionSeconds * 1000));
        logger.info("playerAPI: seek called");
        controller.seek(seekTime);
        logger.info("playerAPI: skipped to: {} seconds", positionSeconds);
    }

    public void cycleRepeatMode() {
        controller.cycleRepeatMode();
    }

    public void setRepeatMode(int repeatMode) {
        controller.setRepeatMode(repeatMode);
    }

    public void toggleShuffle() {
        controller.toggleShuffle();
    }

    public RepeatMode getRepeatMode() {return controller.getRepeatMode();}

    public Duration getPosition() {return controller.getPosition();}
}
