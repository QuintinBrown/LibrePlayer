package com.QuintinBrown.LibrePlayer.ui;

import java.io.File;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.QuintinBrown.LibrePlayer.library.AlbumMetadata;
import com.QuintinBrown.LibrePlayer.library.DatabaseManager;
import com.QuintinBrown.LibrePlayer.library.TrackMetadata;
import com.QuintinBrown.LibrePlayer.playback.PlaybackQueue;
import com.QuintinBrown.LibrePlayer.playback.PlaybackState;
import com.QuintinBrown.LibrePlayer.playback.Player;
import com.QuintinBrown.LibrePlayer.playback.RepeatMode;
import com.QuintinBrown.LibrePlayer.ui.event.UIEvent;
import com.QuintinBrown.LibrePlayer.ui.event.UIEventListener;
import com.QuintinBrown.LibrePlayer.ui.event.UIEventType;
import com.google.gson.JsonArray;

import javafx.stage.FileChooser;

public class Controller {

    private final Player PLAYER;
    private final DatabaseManager database = new DatabaseManager();
    private final PlaybackQueue playbackQueue;
    private final Logger logger = LoggerFactory.getLogger(Controller.class);
    private PlaybackListener playbackListener;
    private Long currentTrackID;

    private boolean shuffleEnabled = false;

    private RepeatMode repeatMode = RepeatMode.NONE;

    private final CopyOnWriteArrayList<UIEventListener> uiEventListeners = new CopyOnWriteArrayList<>();

    private final ScheduledExecutorService positionScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "Playback Position Reporter");
        thread.setDaemon(true);
        return thread;
    });


    public Controller() {
        this.playbackQueue = new PlaybackQueue();
        this.PLAYER = new Player(database);

        PLAYER.setOnTrackFinished(this::playNextTrack);

        positionScheduler.scheduleAtFixedRate(this::reportPlaybackPosition, 0, 200, TimeUnit.MILLISECONDS);
    }

    public void openFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open Audio File");

        File file = chooser.showOpenDialog(null);

        if (file != null) {
            PLAYER.open(file.toPath());
        }
    }

    public void play() {
        PLAYER.play();
        notifyPlaybackState();
    }

    public void pause() {
        PLAYER.pause();
        notifyPlaybackState();
    }

    public void playTrack(long trackID) {
        playbackQueue.clearQueue();
        playbackQueue.addTrack(trackID);
        playbackQueue.setCurrentTrack(trackID);
        currentTrackID = trackID;

        PLAYER.open(trackID);
        PLAYER.play();

        notifyTrackChanged(trackID);
        notifyQueueChanged();
        notifyPlaybackState();
    }

    public void playNextTrack() {
        Long trackID = null;

        switch (repeatMode) {
            case RepeatMode.REPEAT_ONE -> {
                trackID = currentTrackID;
            }

            case RepeatMode.REPEAT_ALL -> {
                if (shuffleEnabled) {
                    trackID = playbackQueue.randomNext();
                } else {
                    trackID = playbackQueue.next();
                

                    // If we've reached the end, return to the beginning
                    if (trackID == null) {
                        List<Long> queue = playbackQueue.getQueue();

                        if (!queue.isEmpty()) {
                            playbackQueue.setCurrentTrack(queue.get(0));
                            trackID = queue.get(0);
                        }
                    }
                }
            }

            case RepeatMode.NONE -> {
                trackID = shuffleEnabled
                        ? playbackQueue.randomNext()
                        : playbackQueue.next();
            }
        }

        if (trackID == null) {
            currentTrackID = null;
            PLAYER.stop();

            notifyUI(UIEventType.TRACK_CHANGED, null);
            notifyQueueChanged();
            notifyPlaybackState();

            return;
        }

        currentTrackID = trackID;

        PLAYER.open(trackID);
        PLAYER.play();

        notifyTrackChanged(trackID);
        notifyQueueIndexChanged();
        notifyPlaybackState();
    }

    public void playPreviousTrack() {

        Long trackID = playbackQueue.previous();

        if (trackID == null) {
            return;
        }

        currentTrackID = trackID;

        PLAYER.open(trackID);
        PLAYER.play();

        notifyTrackChanged(trackID);
        notifyQueueIndexChanged();
        notifyPlaybackState();
    }

    public void playAlbum(long albumID) {
        logger.info("Controller: playAlbum called with album ID {}", albumID);
        AlbumMetadata album = database.getAlbum(albumID);

        if (album == null || album.getTracks().isEmpty()) {
            logger.info("Album not found, id: ", albumID);
            return;
        }

        logger.info("Album with name {} found", album.getName());
        logger.info("Track count: {}", album.getTracks().size());
        logger.info("Track IDs: {}", album.getTracks());

        playbackQueue.setQueue(album.getTracks());

        playbackQueue.skipToIndex(0);

        Long trackID = playbackQueue.getCurrentTrack();

        currentTrackID = trackID;

        PLAYER.open(trackID);
        PLAYER.play();

        notifyTrackChanged(trackID);
        notifyQueueChanged();
        notifyPlaybackState();
    }

    public void togglePlayPause() {
        if (PLAYER.getState() == PlaybackState.PLAYING) {
            PLAYER.pause();
        } else {
            PLAYER.play();
        }

        notifyPlaybackState();
    }

    private void notifyTrackChanged(long trackID) {

        notifyUI(UIEventType.TRACK_CHANGED, trackID);

        if (playbackListener != null) {
            playbackListener.onTrackChanged(trackID);
        }

    }

    private void notifyPlaybackState() {

        PlaybackState state = PLAYER.getState();

        notifyUI(UIEventType.PLAYBACK_STATE_CHANGED, state);

        if (playbackListener != null) {
            playbackListener.onPlaybackStateChanged(
                state == PlaybackState.PLAYING,
                state == PlaybackState.PAUSED
            );

        }

    }

    public AlbumMetadata getAlbumForTrack(long trackID) {
        return database.getAlbumFromTrack(trackID);
    }

    public long getQueueIndex() {
        return playbackQueue.getCurrentIndex();
    }

    public void shutdown() {
        positionScheduler.shutdownNow();
        PLAYER.close();
    } 

    public void setPlaybackListener(PlaybackListener playbackListener) {
        this.playbackListener = playbackListener;
    }

    public TrackMetadata getTrackMetadata(long trackID) {
        return database.getTrack(trackID);
    }

    public void emptyQueue() {
        playbackQueue.clearQueue();
        PLAYER.stop();
        currentTrackID = null;

        notifyQueueChanged();
        notifyPlaybackState();
    }

    public Player getPlayer() {
        return PLAYER;
    }

    public void playTrackAtQueue(int index) {
        playbackQueue.skipToIndex(index);

        currentTrackID = playbackQueue.getCurrentTrack();
        
        PLAYER.open(playbackQueue.getCurrentTrack());
        PLAYER.play();

        notifyTrackChanged(playbackQueue.getCurrentTrack());
        notifyQueueIndexChanged();
        notifyPlaybackState();
    }

    public void addUIEventListener(UIEventListener listener) {
        uiEventListeners.add(listener);
    }

    public void removeUIEventListener(UIEventListener listener) {
        uiEventListeners.remove(listener);
    }

    private void notifyUI(UIEventType type, Object data) {
        UIEvent event = new UIEvent(type, data);

        for (UIEventListener listener : uiEventListeners) {
            try {
                listener.onUIEvent(event);
            } catch (Exception e) {
                logger.error("Failed to notify UI listener for: {}", type, e);
            }
        }
    }

    private void notifyQueueChanged() {
        notifyUI(UIEventType.QUEUE_CHANGED, getPlaybackQueueJS());

        notifyUI(UIEventType.QUEUE_INDEX_CHANGED, getQueueIndex());
    }

    private void notifyQueueIndexChanged() {
        notifyUI(UIEventType.QUEUE_INDEX_CHANGED, getQueueIndex());
    }

    public void seek(Duration position) {
        PLAYER.seek(position);
        notifyUI(UIEventType.SEEK, position.toMillis() / 1000.0);
    }

    public void reportPlaybackPosition() {

        if (PLAYER.getState() != PlaybackState.PLAYING) {
            return;
        }

        try {
            double position = PLAYER.getPosition().toMillis() / 1000.0;

            notifyUI(UIEventType.POSITION, position);
        } catch (Exception e) {
            logger.error("Failed to report plaback position", e);
        }
    }

    public void setVolume(float volume) {
        PLAYER.setVolume(volume);
        notifyUI(UIEventType.VOLUME_CHANGED, volume);
        logger.info("Set volume to: {}", volume);
    }

    public void playTrackNext(long trackID) {
        playbackQueue.insertNext(trackID);
        notifyQueueChanged();
        notifyPlaybackState();
    }

    public void addTrackToQueue(long trackID) {
        playbackQueue.addTrack(trackID);
        notifyQueueChanged();
        notifyPlaybackState();
    }

    public void playAlbumNext(long albumID) {
        AlbumMetadata album = database.getAlbum(albumID);
        List<Long> tracks = album.getTracks();
        int currentIndex = playbackQueue.getCurrentIndex();
        int counter = currentIndex + 1;

        for (Long trackID : tracks) {
            playbackQueue.insertTrackAt(trackID, counter);
            counter++;
        }

        notifyQueueChanged();
        notifyPlaybackState();
    }

    public void addAlbumToQueue(long albumID) {
        AlbumMetadata album = database.getAlbum(albumID);
        List<Long> tracks = album.getTracks();

        playbackQueue.addTracks(tracks);

        notifyQueueChanged();
        notifyPlaybackState();
    }

    public void cycleRepeatMode() {
        repeatMode = switch (repeatMode) {
            case NONE -> RepeatMode.REPEAT_ALL;
            case REPEAT_ALL -> RepeatMode.REPEAT_ONE;
            case REPEAT_ONE -> RepeatMode.NONE;
        };

        notifyUI(UIEventType.REPEAT_MODE_CHANGED, repeatMode);
    }

    public void setRepeatMode(int mode) {
        repeatMode = switch (mode) {
            case 1 -> RepeatMode.REPEAT_ONE;
            case 2 -> RepeatMode.REPEAT_ALL;
            default -> RepeatMode.NONE;
        };

        notifyUI(UIEventType.REPEAT_MODE_CHANGED, repeatMode);
    }

    public void toggleShuffle() {
        shuffleEnabled = !shuffleEnabled;

        notifyUI(UIEventType.SHUFFLE_MODE_CHANGED, shuffleEnabled);
    }

    public RepeatMode getRepeatMode(){return repeatMode;}

    public boolean isShuffleEnabled(){return shuffleEnabled;}

    public Duration getPosition(){return PLAYER.getPosition();}

    public List<Long> getPlaybackQueue(){return playbackQueue.getQueue();}

    private String getPlaybackQueueJS() {
        JsonArray ids = new JsonArray();
        for (Long id : playbackQueue.getQueue()) {
            ids.add(id);
        }

        return ids.toString();
    }

    public Long getCurrentTrackID(){return currentTrackID;}

    public DatabaseManager getDatabase() {return database;}
}
