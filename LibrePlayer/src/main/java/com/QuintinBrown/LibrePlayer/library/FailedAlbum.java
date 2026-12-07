package com.QuintinBrown.LibrePlayer.library;

import java.nio.file.Path;

public record FailedAlbum(Path folder, String reason){}