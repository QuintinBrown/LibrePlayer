package com.QuintinBrown.LibrePlayer.ui;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.QuintinBrown.LibrePlayer.library.AlbumMetadata;
import com.QuintinBrown.LibrePlayer.library.DatabaseManager;
import com.QuintinBrown.LibrePlayer.library.FailedAlbum;
import com.QuintinBrown.LibrePlayer.library.ImportManager;
import com.QuintinBrown.LibrePlayer.library.TrackMetadata;
import com.QuintinBrown.LibrePlayer.ui.event.UIEvent;
import com.QuintinBrown.LibrePlayer.ui.event.UIEventListener;
import com.QuintinBrown.LibrePlayer.ui.event.UIEventType;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;

public class LibraryController {

    private final ImportManager importManager;
    private final Window owner;
    private final DatabaseManager database;

    private final CopyOnWriteArrayList<UIEventListener> uiEventListeners = new CopyOnWriteArrayList<>();

    private static final Logger LOGGER = LoggerFactory.getLogger(LibraryController.class);
    
    public LibraryController(Window owner, DatabaseManager database) {
        this.database = database;
        this.importManager = new ImportManager(database);
        this.owner = owner;

        importManager.setProgressListener((stage, message, current, total) -> {
            double progress = total > 0 ? (double) current / total : -1;

            JsonObject eventData = new JsonObject();

            eventData.addProperty("operation", "import");
            eventData.addProperty("stage", stage);
            eventData.addProperty("message", message);
            eventData.addProperty("current", current);
            eventData.addProperty("total", total);
            eventData.addProperty("progress", progress);

            notifyUI(UIEventType.LIBRARY_PROGRESS, eventData);
        });
    }

    public void chooseMusicFolder() {
        LOGGER.info("Opening directory chooser");
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Select Music Folder");

        File selectedFolder = chooser.showDialog(owner);

        LOGGER.info("Directory chooser returned");

        if (selectedFolder == null) {
            LOGGER.info("No folder selected");

            JsonObject eventData = new JsonObject();

            eventData.addProperty("operation", "import");
            eventData.addProperty("stage", "cancelled");
            eventData.addProperty("message", "Import cancelled");
            eventData.addProperty("progress", -1.0);

            notifyUI(UIEventType.LIBRARY_PROGRESS, eventData);
            return;
        }

        LOGGER.info("Selected folder: " + selectedFolder);

        Path musicDirectory = selectedFolder.toPath();
        
        Task<List<FailedAlbum>> importTask = new Task<>() {
            @Override
            protected List<FailedAlbum> call() {
                return importManager.importLibrary(musicDirectory);
            }

            @Override
            protected void succeeded() {
                LOGGER.info("Music library import completed");

                List<FailedAlbum> failed = getValue();

                JsonObject successData = new JsonObject();

                successData.addProperty("operation", "import");
                successData.addProperty("stage", "completed");
                successData.addProperty("message", "Library import completed");
                successData.addProperty("progress", 1.0);

                notifyUI(UIEventType.LIBRARY_PROGRESS, successData);

                if (!failed.isEmpty()) {
                    JsonObject eventData = new JsonObject();
                    eventData.addProperty("operation", "import");
                    eventData.addProperty("count", failed.size());

                    JsonArray failures = new JsonArray();

                    for (FailedAlbum failure : failed) {
                        JsonObject failedAlbum = new JsonObject();

                        failedAlbum.addProperty(
                            "folder",
                            failure.folder().toAbsolutePath().toString()
                        );

                        failedAlbum.addProperty(
                            "reason",
                            failure.reason() != null ? failure.reason() : "Unknown error"
                        );

                        failures.add(failedAlbum);
                    }

                    eventData.add("failures", failures);

                    notifyUI(UIEventType.LIBRARY_IMPORT_FAILURES, eventData);
                }
            }

            @Override 
            protected void failed() {
                LOGGER.error("Music library import failed", getException());

                JsonObject eventData = new JsonObject();

                eventData.addProperty("operation", "import");
                eventData.addProperty("stage", "failed");
                eventData.addProperty("message", "Library import failed");
                eventData.addProperty("progress", -1.0);

                notifyUI(UIEventType.LIBRARY_PROGRESS, eventData);
            }
        };

        Thread thread = new Thread(importTask, "Library import thread");
        thread.setDaemon(true);
        thread.start();
    }

    public String getAllAlbums() {
        LOGGER.info("Getting all albums");
        Map<Long, AlbumMetadata> albumMetadataList = database.getAllAlbums();
        LOGGER.info("Retrieved {} albums", albumMetadataList.size());
        JsonArray albums = new JsonArray();

        for (Map.Entry<Long, AlbumMetadata> albumData : albumMetadataList.entrySet()) {
            LOGGER.info("Processing album with ID: {}", albumData.getKey());
            JsonObject album = new JsonObject();
            album.addProperty("id", albumData.getKey());
            album.addProperty("title", albumData.getValue().getName());
            album.addProperty("releaseDate", albumData.getValue().getReleaseDate());
            JsonArray artists = new JsonArray();
            List<String> artistList = albumData.getValue().getAlbumArtists();
            if (artistList != null) {
                for (String artist : artistList) {
                    artists.add(artist != null ? artist : "Unknown Artist");
                }
            }
            album.add("artists", artists);

            Path coverPath = albumData.getValue().getCoverPath();
            album.addProperty("coverPath", coverPath != null ? coverPath.toAbsolutePath().toUri().toString() : null);

            Path thumbnail = albumData.getValue().getThumbnailPath();
            String thumbnailPath = thumbnail != null ? thumbnail.toAbsolutePath().toUri().toString() : null;
            album.addProperty("thumbnailPath", thumbnailPath);

            LOGGER.info("Getting track count for album with ID {}", albumData.getKey());
            album.addProperty("trackCount", database.getTrackCount(albumData.getKey()));
            album.addProperty("discCount", albumData.getValue().getDiscCount());
            album.addProperty("length", albumData.getValue().getLengthSeconds());
            JsonArray genres = new JsonArray();
            List<String> genreList = albumData.getValue().getGenres();
            if (genreList != null) {
                for (String genre : genreList) {
                    genres.add(genre != null ? genre : "");
                }
            }
            album.add("genres", genres);

            albums.add(album);

            LOGGER.info("Finished processing album {}", albumData.getKey());
        }

        LOGGER.info("Serializing {} albums to JSON", albums.size());

        return albums.toString();
    }

    public String getAlbumTracks(long albumID) {
        Map<Long, TrackMetadata> trackMetadataList = database.getTracksFromAlbum(albumID);
        JsonArray tracks = new JsonArray();
        

        for (Map.Entry<Long, TrackMetadata> trackData : trackMetadataList.entrySet()) {
            JsonObject track = new JsonObject();
            track.addProperty("id", trackData.getKey());
            track.addProperty("title", trackData.getValue().getTitle());

            JsonArray artists = new JsonArray();
            List<String> artistList = trackData.getValue().getArtists();
            if (artistList != null) {
                for (String artist : artistList) {
                    artists.add(artist != null ? artist : "Unknown Artist");
                }
            }
            track.addProperty("trackNumber", trackData.getValue().getTrackNumber());
            track.add("artists", artists);
            track.addProperty("duration", trackData.getValue().getLengthSeconds());
            track.addProperty("discNumber", trackData.getValue().getDiscNumber());
            JsonArray genres = new JsonArray();
            List<String> genreList = trackData.getValue().getGenres();
            if (genreList != null) {
                for (String genre : genreList) {
                    genres.add(genre != null ? genre : "");
                }
            }
            track.add("genres", genres);
            tracks.add(track);
        }

        return tracks.toString();
    }

    public String getTrackMetadata(long trackID) {

        TrackMetadata track = database.getTrack(trackID);

        if (track == null) {
            return null;
        }

        AlbumMetadata album = database.getAlbumFromTrack(trackID);

        JsonObject metadata = new JsonObject();

        metadata.addProperty("id", trackID);
        metadata.addProperty("title", track.getTitle());
        JsonArray artists = new JsonArray();
        List<String> artistList = track.getArtists();
        if (artistList != null) {
            for (String artist : artistList) {
                artists.add(artist != null ? artist : "Unknown Artist");
            }
        }
        metadata.add("artists", artists);

        metadata.addProperty("album", album.getName() != null ? album.getName() : "Unknown Album");

        metadata.addProperty("releaseDate",album.getReleaseDate() != null ? album.getReleaseDate() : "");

        metadata.addProperty("discNumber", track.getDiscNumber());

        Path coverPath = album.getCoverPath();
        String artworkPath = coverPath != null ? coverPath.toAbsolutePath().toUri().toString() : null;

        Path thumbnail = album.getThumbnailPath();
        String thumbnailPath = thumbnail != null ? thumbnail.toAbsolutePath().toUri().toString() : null;

        metadata.addProperty("artworkPath", artworkPath);
        metadata.addProperty("thumbnailPath", thumbnailPath);

        metadata.addProperty("duration", track.getLengthSeconds());

        JsonArray genres = new JsonArray();
        List<String> genreList = track.getGenres();
        if (genreList != null) {
            for (String genre : genreList) {
                genres.add(genre != null ? genre : "");
            }
        }
        metadata.add("genres", genres);

        return metadata.toString();
    }

    public void reconnectDB() {
        database.openConnection();
    }

    private void notifyUI(UIEventType type, JsonObject data) {
        Runnable dispatch = () -> {
            UIEvent event = new UIEvent(type, data);

            for (UIEventListener listener : uiEventListeners) {
                try {
                    listener.onUIEvent(event);
                } catch (Exception e) {
                    LOGGER.error("Failed to notify UI listener for: {}", type, e);
                }
            }
        };

        if (Platform.isFxApplicationThread()) {
            dispatch.run(); 
        } else {
            Platform.runLater(dispatch);
        }
    }

    public String getAllGenres() {
        Map<Long, String> genreList = database.getAllGenres();

        JsonArray genres = new JsonArray();
        
        for (Long id : genreList.keySet()) {
            JsonObject genre = new JsonObject();
            genre.addProperty("id", id);
            genre.addProperty("name", genreList.get(id));
            genres.add(genre);
        }

        return genres.toString();
    }

    public void insertGenre(String name) {
        database.insertGenre(name);
    }

    public void setSongGenre(Long songID, Long genreID) {
        LOGGER.info("Setting song genre with id: {} to song {}", songID, genreID);
        database.setSongGenre(songID, genreID);
    }

    public void setAlbumGenre(Long albumID, Long genreID) {
        LOGGER.info("Setting album genre with id: {} to album {}", albumID, genreID);
        database.setAlbumGenre(albumID, genreID);
    }

    public void deleteGenre(Long genreID) {
        database.deleteGenre(genreID);
    }

    public void removeGenreFromSong(Long genreID, Long songID) {
        database.removeGenreFromSong(genreID, songID);
    }

    public void removeGenreFromAlbum(Long genreID, Long albumID) {
        database.removeGenreFromAlbum(genreID, albumID);
    }

    public void addUIEventListener(UIEventListener listener) {
        uiEventListeners.addIfAbsent(listener);
    }

    public void removeUIEventListener(UIEventListener listener) {
        uiEventListeners.remove(listener);
    }

    public String getGenreFromSong(Long songID) {
        Map<Long, String> songGenres = database.getGenreFromSong(songID);

        JsonArray genres = new JsonArray();

        for (Long id : songGenres.keySet()) {
            JsonObject genre = new JsonObject();
            genre.addProperty("id", id);
            genre.addProperty("name", songGenres.get(id));
            genres.add(genre);
        }

        return genres.toString();
    }

    public String getGenreFromAlbum(Long albumID) {
        Map<Long, String> albumGenres = database.getGenreFromAlbum(albumID);

        JsonArray genres = new JsonArray();

        for (Long id : albumGenres.keySet()) {
            JsonObject genre = new JsonObject();
            genre.addProperty("id", id);
            genre.addProperty("name", albumGenres.get(id));
            genres.add(genre);
        }

        return genres.toString();
    }
}
