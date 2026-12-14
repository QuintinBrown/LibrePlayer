# Event Updates
| Event Type | data |
|--|--|
| "TRACK_CHANGED" | long trackID |
| "PLAYBACK_STATE_CHANGED" | "PlaybackState.PLAYING", "PlaybackState.PAUSED" |
| "QUEUE_CHANGED" | JSON array of track IDs |
| "QUEUE_INDEX_CHANGED" | long queue index |
| "VOLUME_CHANGED" | float volume between 0.0f and 1.0f |
| "SEEK" | Duration seekPosition.toMillis() / 1000.0 |
| "POSITION" | double playbackPositon.toMillis() / 1000.0f |
| "LIBRARY_PROGRESS" | Details below |
| "REPEAT_MODE_CHANGED" | repeatMode |
| "LIBRARY_IMPORT_FAILURES" | Details below |
| "SHUFFLE_MODE_CHANGED" | boolean shuffle |

## LIBRARY PROGRESS / IMPORT FAILURES
**These are both Asyncrhronous Events**

### Library Progress
{  
    &emsp;"operation": "import",  
    &emsp;"stage": "scanning",  
    &emsp;"message": "Scanning music files",  
    &emsp;"current": 1,  
    &emsp;"total": 100,  
    &emsp;"progress": 0.01  
}  

{  
    &emsp;"operation": "import",  
    &emsp;"stage": "completed",  
    &emsp;"message": "Library import completed",  
    &emsp;"progress": 1.0  
}  

### Library Import Failures
{  
    &emsp;"operation": "import",  
    &emsp;"count": 2,  
    &emsp;"failures": [  
        &emsp;&emsp;{  
            &emsp;&emsp;&emsp;"folder": "/music/album1",  
            &emsp;&emsp;&emsp;"reason": "Failed to extract metadata"  
        &emsp;&emsp;},  
        &emsp;&emsp;{  
            &emsp;&emsp;&emsp;"folder": "/music/album2",  
            &emsp;&emsp;&emsp;...  
        &emsp;&emsp;}  
    &emsp;]  
}  

**This is dispatched as failures occur**  
{  
    &emsp;"operation": "import",  
    &emsp;"stage": "failed",  
    &emsp;"message": "Library import failed",  
    &emsp;"progress": -1.0  
}  

**This represents an exception that causes the entire import to fail**  
{  
    &emsp;"operation": "import",  
    &emsp;"stage": "cancelled",  
    &emsp;"message": "Import cancelled",  
    &emsp;"progress": -1.0  
}  

# Player API
**All player functions can be accessed with player.\***  

## Functions
- void openFile()
    - Starts a file browser, then allows playback controls of the selected file
- void play()
    - Starts playback if a file is open; Should use togglePlayPause instead
- void pause()
    - Interrupts playback if a file is open; Should use togglePlayPause instead
- void togglePlayPause()
    - Either interrupts or starts playback if a file is already opened or currently playing
- void setVolume(float volume)
    - Accepts a float value between 0 and 1 (muted and full) then sets that as the playback volume
- boolean isPlaying()
    - returns a boolean value of true if the playback state is set to playing; false otherwise
- boolean isPaused()
    - returns a boolean value of true if the playback state is set to paused; false otherwise
- boolean isStopped()
    - returns a boolean value of true if the playback state is set to stopped; false otherwise
- void playTrack(String trackID)
    - Clears the current playback queue and opens the file associated with the ID passed to the function and starts playback
- void playNextTrack()
    - Opens the file associated with the next track in the playback queue and starts playback
- void playPreviousTrack()
    - Opens the file associated with the previous track in the playback queue and starts playback
- Long getCurrentTrackID()
    - Returns the value of the database ID of the currently playing track
- String getCurrentTrackMetadata()
    - Returns a JSON string of the metadata of the currently playing track; the specifics of the JSON found below
- String getPlaybackQueue()
    - Returns a JSON string of the metadata of all tracks in the playback queue; the specifics of the JSON found below
- void emptyQueue()
    - Empties the playback queue and stops playback of the currently playing track
- long getCurrentQueueIndex()
    - Returns the value of the current track's index in the playback queue
- void playQueuedTrack(int index)
    - Opens and starts playback of the track in the playback queue at the index passed to the function
- void playTrackNext(String trackID)
    - Inserts track with the database ID passed to the function after the currently playing track in the playback queue
- void addTrackToQueue(String trackID)
    - Inserts track with the database ID passed to the function at the end of the playback queue
- void playAlbumNext(String albumID)
    - Inserts all tracks from the album with the database ID passed to the function, in order they appear, after the currently playing track in the playback queue
- void addAlbumToQueue(String albumID)
    - Inserts all tracks from the album with the database ID passed to the function, in order they appear, at the end of the playback queue
- void seek(Double positionSeconds)
    - Seeks in the currently playing track to the position, in seconds, passed to the function
- void cycleRepeatMode()
    - Cycles through available repeat modes, repeat off > repeat all > repeat one > repeat off
- void setRepeatMode(int repeatMode)
    - Sets the repeat mode to the specified integer; 1 -> repeat 1, 2 -> repeat all, any other, repeat off
- void toggleShuffle()
    - Toggles the shuffle mode, currently between off or on
- Duration getPosition()
    - Returns the elapsed time as a duration object of the current tracks playback 
- RepeatMode getRepeatMode()
    - Returns the current repeat mode, RepeatMode.NONE/REPEAT_ALL/REPEAT_ONE

## JSON Returns
### getCurrentTrackMetadata
{  
    &emsp;"id": 1,  
    &emsp;"title": "Title",  
    &emsp;"artists": ["Artist 1", "Artist 2"],  
    &emsp;"album": "Album Title",  
    &emsp;"releaseDate": "YYYY-MM-DD",  
    &emsp;"discNumber": 1,  
    &emsp;"artworkPath": "file:///art/covers/1.jpg",  
    &emsp;"thumbnailPath": "file:///art/thumbnails/1.jpg",  
    &emsp;"duration": 120,  
    &emsp;"genres": ["Genre 1", "Genre 2"]  
}  

### getPlaybackQueue
[  
    &emsp;{  
        &emsp;&emsp;"id": 1,  
        &emsp;&emsp;"title": "Title",  
        &emsp;&emsp;"artists": ["Artist 1", "Artist 2"],  
        &emsp;&emsp;"album": "Album Title",  
        &emsp;&emsp;"releaseDate": "YYYY-MM-DD",  
        &emsp;&emsp;"discNumber": 1,  
        &emsp;&emsp;"artworkPath": "file:///art/covers/1.jpg",  
        &emsp;&emsp;"thumbnailPath": "file:///art/thumbnails/1.jpg",  
        &emsp;&emsp;"duration": 120,  
        &emsp;&emsp;"genres": ["Genre 1", "Genre 2"]  
    &emsp;},  
    &emsp;{  
        &emsp;&emsp;"id": 2,  
        &emsp;&emsp;...  
    &emsp;}  
]  

# Library API
**All library functions can be accessed with library.\***

## Functions
- void importMusic()
    - Starts a folder choosing dialog then starts the database scan of the selected folder
- String getAlbums()
    - Returns a JSON string of album metadata for all albums in the database; specifics of the JSON below
- String getAlbumTracks(String albumID)
    - Returns a JSON string of the track metadata for all tracks associated with the album of the specified database ID; specifics of the JSON below
- void playAlbum(String albumID)
    - Clears playback queue then adds all tracks of the album with the associated database ID to the playback queue, in order they appear, opens and starts playback of the first track
- void reconnectDB()
    - Attempts to reconnect to the sqlite database; there is little to no reason to use this outside of debugging
- String getAllGenres()
    - Returns a JSON string of all genres that are currently in the database; specifics of the JSON below
- void insertGenre(String name)
    - Inserts a genre of the specified name into the database; does not check for repeat names
- void setSongGenre(String songID, String genreID)
    - Adds the genre of the specified database ID to the song of the specified database ID
- void setAlbumGenre(String albumID, String genreID)
    - Adds the genre of the specified database ID to the album of the specified database ID
- void deleteGenre(String ID)
    - Deletes the genre of the specified ID from the database
- void removeGenreFromSong(String genreID, String songID)
    - Does not delete the genre but removes the association between the genre at the specified ID with the song at the specified ID
- void removeGenreFromAlbum(String genreID, String albumID)
    - Does not delete the genre but removes the association between the genre at the specified ID with the album at the specified ID
- String getGenreFromSong(String SongID)
    - Returns a JSON string of all genres that are associated with the song at the specified database ID
- String getGenreFromAlbum(String albumID)
    - Returns a JSON string of all genres that are associated with the album at the specified database ID

## JSON Returns
### getAlbums
[  
    &emsp;{  
        &emsp;&emsp;"id": 1,  
        &emsp;&emsp;"title": "Album 1",  
        &emsp;&emsp;"releaseDate": "YYYY-MM-DD",  
        &emsp;&emsp;"artists": ["Artist 1", "Artist 2"],  
        &emsp;&emsp;"coverPath": "file:///art/covers/1.jpg",  
        &emsp;&emsp;"thumbnailPath": "file:///art/thumbnails/1.jpg",  
        &emsp;&emsp;"trackCount": 10,  
        &emsp;&emsp;"discCount": 2,  
        &emsp;&emsp;"length": 1200,  
        &emsp;&emsp;"genres": ["Genre 1", "Genre 2"]  
    &emsp;},  
    &emsp;{  
        &emsp;&emsp;"id": 2,  
        &emsp;&emsp;...  
    &emsp;}  
]  

### getAlbumTracks
[  
    &emsp;{  
        &emsp;&emsp;"id": 1,  
        &emsp;&emsp;"title": "Title",  
        &emsp;&emsp;"trackNumber": 1,  
        &emsp;&emsp;"artists": ["Artist 1", "Artist 2"],  
        &emsp;&emsp;"duration": 120,  
        &emsp;&emsp;"discNumber": 1,  
        &emsp;&emsp;"genres": ["Genre 1", "Genre 2"]  
    &emsp;},  
    &emsp;{  
        &emsp;&emsp;"id": 2,  
        &emsp;&emsp;...  
    &emsp;}  
]

### getAllGenres
[  
    &emsp;{  
        &emsp;&emsp;"id": 1,  
        &emsp;&emsp;"name": "First Genre"  
    &emsp;},  
    &emsp;{  
        &emsp;&emsp;"id": 2,  
        &emsp;&emsp;"name": "Second Genre"  
    &emsp;}  
]  

### getGenreFromSong
[  
    &emsp;{  
        &emsp;&emsp;"id": 1,  
        &emsp;&emsp;"name": "First Genre"  
    &emsp;},  
    &emsp;{  
        &emsp;&emsp;"id": 2,  
        &emsp;&emsp;"name": "Second Genre"  
    &emsp;}  
]  

### getGenreFromAlbum
[  
    &emsp;{  
        &emsp;&emsp;"id": 1,  
        &emsp;&emsp;"name": "First Genre" 
    &emsp;},  
    &emsp;{  
        &emsp;&emsp;"id": 2,  
        &emsp;&emsp;"name": "Second Genre"  
    &emsp;}  
]  

# Theme API
**All theme functions can be accessed with theme.\***  

## Functions
- String getAvailableThemes()
    - Returns a JSON array as string of the names of the themes in the theme directory, names are determined by the folder title
- String getCurrentTheme()
    - Returns the name of the current themes directory (theme name) as a String
- void setTheme(String name)
    - Changes the theme to the theme of the selected name and reloading the front end

# Logging API
**All logging functions can be accessed with logger.\*, the messages are then added to the LibrePlayer.log with the prefix "Error/Warn/.. from JavaScript: message**  

## Functions
- void logError(String message)
- void logWarn(String message)
- void logInfo(String message)
- void logDebug(String message)
