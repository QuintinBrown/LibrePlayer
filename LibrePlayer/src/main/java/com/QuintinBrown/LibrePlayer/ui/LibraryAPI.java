package com.QuintinBrown.LibrePlayer.ui;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LibraryAPI {
    private final LibraryController libraryController;

    private final Logger logger = LoggerFactory.getLogger(LibraryAPI.class);
    private final Controller controller;

    public LibraryAPI(LibraryController libraryController, Controller controller) {
        this.libraryController = libraryController;
        logger.info("LibraryAPI initialized");
        this.controller = controller;
    }

    public void importMusic() {
        logger.info("LibraryAPI: chooseMusicFolder called");
        libraryController.chooseMusicFolder();
    }

    public String getAlbums() {
        logger.info("Library API: getAlbums called");

        try {
            String result = libraryController.getAllAlbums();
            logger.info("Library API: getAlbums returned successfully");
            return result;
        } catch (Exception e) {
            logger.error("Library API: getAlbums failed", e);
            throw e;
        }
    }

    public String getAlbumTracks(String albumID) {
        logger.info("Library API: getAlbumTracks called");
        return libraryController.getAlbumTracks(Long.parseLong(albumID));
    }

    public void playAlbum(String albumID) {
        logger.info("LibraryAPI: playAlbum called with ID {}", albumID);
        controller.playAlbum(Long.parseLong(albumID));
    }

    public void reconnectDB() {
        logger.info("LibraryController: Attempting to connect to database");
        libraryController.reconnectDB();
        logger.info("LibraryController: Database connected");
    }

    public String getAllGenres() {
        return libraryController.getAllGenres();
    }

    public void insertGenre(String name) {
        libraryController.insertGenre(name);
    }

    public void setSongGenre(String songID, String genreID) {
        logger.info("LibraryAPI: setSongGenre called");
        libraryController.setSongGenre(Long.parseLong(songID), Long.parseLong(genreID));
        logger.info("LibraryAPI: setSongGenre returned");
    }

    public void setAlbumGenre(String albumID, String genreID) {
        logger.info("LibraryAPI: setAlbumGenre called");
        libraryController.setAlbumGenre(Long.parseLong(albumID), Long.parseLong(genreID));
        logger.info("LibraryAPI: setAlbumGenre returned");
    }

    public void deleteGenre(String id) {
        libraryController.deleteGenre(Long.parseLong(id));
    }

    public void removeGenreFromSong(String genreID, String songID) {
        libraryController.removeGenreFromSong(Long.parseLong(genreID), Long.parseLong(songID));
    }

    public void removeGenreFromAlbum(String genreID, String albumID) {
        libraryController.removeGenreFromAlbum(Long.parseLong(genreID), Long.parseLong(albumID));
    }

    public String getGenreFromSong(String songID) {
        return libraryController.getGenreFromSong(Long.parseLong(songID));
    }

    public String getGenreFromAlbum(String albumID) {
        return libraryController.getGenreFromAlbum(Long.parseLong(albumID));
    }
}
