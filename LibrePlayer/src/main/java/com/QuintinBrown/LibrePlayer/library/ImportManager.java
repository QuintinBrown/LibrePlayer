package com.QuintinBrown.LibrePlayer.library;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ImportManager {
    private final FileScanner scanner;
    private final MetadataExtractor extractor;
    private final DatabaseManager database;
    private final AlbumArtworkGenerator generator;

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

    public void importLibrary(Path rootFolder) {
        LOGGER.info("Starting library import from " + rootFolder);

        List<AlbumFolder> folders = scanner.scan(rootFolder);

        LOGGER.info("Found " + folders.size() + " albums");

        for (AlbumFolder folder : folders) {
            try {
                importAlbum(folder);
            } catch (Exception e) {
                LOGGER.error("Failed importing album " + folder.getFolder() + " " + e);
            }
        }

        LOGGER.info("Library import finished");
    }
}
