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
    "operation": "import",
    "stage": "scanning",
    "message": "Scanning music files",
    "current": 1,
    "total": 100,
    "progress": 0.01
}

{
    "operation": "import",
    "stage": "completed",
    "message": "Library import completed",
    "progress": 1.0
}

### Library Import Failures
{
    "operation": "import",
    "count": 2,
    "failures": [
        {
            "folder": "/music/album1",
            "reason": "Failed to extract metadata"
        },
        {
            "folder": "/music/album2",
            ...
        }
    ]
}

**This is dispatched as failures occur**
{
    "operation": "import",
    "stage": "failed",
    "message": "Library import failed",
    "progress": -1.0
}

**This represents an exception that causes the entire import to fail**
{
    "operation": "import",
    "stage": "cancelled",
    "message": "Import cancelled",
    "progress": -1.0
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
    "id": 1,
    "title": "Title",
    "artists": ["Artist 1", "Artist 2"],
    "album": "Album Title",
    "releaseDate": "YYYY-MM-DD",
    "discNumber": 1,
    "artworkPath": "file:///art/covers/1.jpg",
    "thumbnailPath": "file:///art/thumbnails/1.jpg",
    "duration": 120,
    "genres": ["Genre 1", "Genre 2"]
}

### getPlaybackQueue
[
    {
        "id": 1,
        "title": "Title",
        "artists": ["Artist 1", "Artist 2"],
        "album": "Album Title",
        "releaseDate": "YYYY-MM-DD",
        "discNumber": 1,
        "artworkPath": "file:///art/covers/1.jpg",
        "thumbnailPath": "file:///art/thumbnails/1.jpg",
        "duration": 120,
        "genres": ["Genre 1", "Genre 2"]
    },
    {
        "id": 2,
        ...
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
    {
        "id": 1,
        "title": "Album 1",
        "releaseDate": "YYYY-MM-DD",
        "artists": ["Artist 1", "Artist 2"],
        "coverPath": "file:///art/covers/1.jpg",
        "thumbnailPath": "file:///art/thumbnails/1.jpg",
        "trackCount": 10,
        "discCount": 2,
        "length": 1200,
        "genres": ["Genre 1", "Genre 2"]
    },
    {
        "id": 2,
        ...
    }
]

### getAlbumTracks
[
    {
        "id": 1,
        "title": "Title",
        "trackNumber": 1,
        "artists": ["Artist 1", "Artist 2"],
        "duration": 120,
        "discNumber": 1,
        "genres": ["Genre 1", "Genre 2"]
    },
    {
        "id": 2,
        ...
    }
]

### getAllGenres
[
    {
        "id": 1,
        "name": "First Genre"
    },
    {
        "id": 2,
        "name": "Second Genre"
    }
]

### getGenreFromSong
[
    {
        "id": 1,
        "name": "First Genre"
    },
    {
        "id": 2,
        "name": "Second Genre"
    }
]

### getGenreFromAlbum
[
    {
        "id": 1,
        "name": "First Genre"
    },
    {
        "id": 2,
        "name": "Second Genre"
    }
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
