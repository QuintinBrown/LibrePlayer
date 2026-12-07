package com.QuintinBrown.LibrePlayer.library;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.QuintinBrown.LibrePlayer.ui.ImportProgressListener;

public class ImportManager {
    private final FileScanner scanner;
    private final MetadataExtractor extractor;
    private final DatabaseManager database;
    private final AlbumArtworkGenerator generator;

    private ImportProgressListener progressListener;

    private static final Logger LOGGER = LoggerFactory.getLogger(ImportManager.class);

    public ImportManager(DatabaseManager database) {
        this.scanner = new FileScanner();
        this.extractor = new MetadataExtractor();
        this.database = database;
        this.generator = new AlbumArtworkGenerator();
    }

    private void importAlbum(AlbumFolder folder) {
        LOGGER.info("Importing album from " + folder.getFolder());

        AlbumExtractionMetadata album = extractor.extractAlbum(folder);

        database.beginTransaction();

        try {
            long albumID = database.insertAlbum(album);

            Path coverPath = album.getCoverPath();

            if (coverPath == null || !Files.exists(coverPath)) {
                try {
                    coverPath = generator.generate(albumID, album);

                    if (coverPath != null) {
                        album.setArtworkPath(coverPath);
                        database.updateAlbumArtwork(albumID, coverPath);
                    }
                } catch (Exception e) {
                    LOGGER.warn("Failed generating artwork for: {}", album.getName(), e);
                }
            }

            Path thumbnailPath = album.getThumbnailPath();

            if (thumbnailPath == null || !Files.exists(thumbnailPath)) {
                if (coverPath != null && Files.exists(coverPath)) {
                    try {
                        thumbnailPath = generator.generateThumbnail(coverPath, albumID);

                        if (thumbnailPath != null) {
                            album.setThumbnailPath(thumbnailPath);
                            database.updateAlbumThumbnail(albumID, thumbnailPath);
                        }
                    } catch (Exception e) {
                        LOGGER.warn("Failed to generate thumbnail for album: {}", album.getName(), e);
                    }
                }    
                
            }

            for (TrackMetadata track : album.getTracks()) {
                long trackID = database.insertTrack(albumID, track);
            }

            database.commit();
            LOGGER.info("Imported album " + album.getName());

        } catch (Exception e) {
            LOGGER.error("Rolling back album " + album.getName(), e);

            database.rollback();

            throw e;
        }
    }

    public List<FailedAlbum> importLibrary(Path rootFolder) {
        LOGGER.info("Starting library import from {}", rootFolder);

        reportProgress("scan", "Scanning music folders...", 0, 0);

        List<AlbumFolder> folders = scanner.scan(rootFolder);

        int totalAlbums = folders.size();
        int completedAlbums = 0;
        int failedAlbums = 0;
        List<FailedAlbum> failed = new ArrayList<>();

        LOGGER.info("Found {} albums", totalAlbums);

        reportProgress("import", "Found " + totalAlbums + " albums. Starting import...", 0, totalAlbums);

        for (AlbumFolder folder : folders) {
            try {
                importAlbum(folder);
                completedAlbums++;
            } catch (Exception e) {
                failedAlbums++;
                failed.add(new FailedAlbum(folder.getFolder(), e.getMessage()));
                LOGGER.error("Failed importing album: {}", folder.getFolder(), e);
            }

            reportProgress("import", "Processing albums: " + completedAlbums + " completed, " + failedAlbums + " failed, "
                + (completedAlbums + failedAlbums) + " / " + totalAlbums, completedAlbums + failedAlbums, totalAlbums);
        }

        reportProgress("completed", "Import finished. " + completedAlbums + " albums imported, " + failedAlbums + " failed.", totalAlbums, totalAlbums);

        LOGGER.info("Library import finished. Successful: {}, Failed: {}", completedAlbums, failedAlbums);
        
        return failed;
    }

    private void reportProgress(String stage, String message, int current, int total) {
        if (progressListener != null) {
            progressListener.onProgress(stage, message, current, total);
        }
    }

    public void setProgressListener(ImportProgressListener listener){this.progressListener = listener;}
}
