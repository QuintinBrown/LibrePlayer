package com.QuintinBrown.LibrePlayer.library;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.tag.Tag;
import org.jaudiotagger.tag.images.Artwork;

public class AlbumArtworkGenerator {
    public Path generate(Long albumID, AlbumExtractionMetadata album) {
        List<TrackMetadata> tracks = album.getTracks();

        if (tracks.isEmpty()) {
            return null;
        }

        Path outputDir = AppDirectories.coversDir();
        
        try {
            Files.createDirectories(outputDir);
            
            for (TrackMetadata track : tracks) {
                AudioFile file = AudioFileIO.read(track.getFilePath().toFile());

                Tag tag = file.getTag();

                if (tag == null) {
                    continue;
                }

                Artwork artwork = tag.getFirstArtwork();

                if (artwork == null) {
                    continue;
                }

                byte[] imageData = artwork.getBinaryData();

                if (imageData == null || imageData.length == 0) {
                    continue;
                }

                String extension = getExtension(artwork.getMimeType());

                Path outputPath = outputDir.resolve(albumID + extension);

                Files.write(outputPath, imageData);

                return outputPath;
            }

            return null;

        } catch (Exception e) {
            return null;
        }
    }

    public Path generateThumbnail(Path coverPath, Long albumID) {
        Path outputDir = AppDirectories.thumbnailsDir();

        if (coverPath == null || !Files.exists(coverPath)) {
            return null;
        }

        try {

            BufferedImage original = ImageIO.read(coverPath.toFile());

            if (original == null) {
                return null;
            }

            int cropSize = Math.min(original.getWidth(), original.getHeight());

            int x = (original.getWidth() - cropSize) / 2;
            int y = (original.getHeight() - cropSize) / 2;

            BufferedImage cropped = original.getSubimage(x, y, cropSize, cropSize);

            int thumbnailSize = 300;

            BufferedImage thumbnail = new BufferedImage(thumbnailSize, thumbnailSize, BufferedImage.TYPE_INT_RGB);

            Graphics2D graphics = thumbnail.createGraphics();

            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);

            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

            graphics.drawImage(cropped, 0, 0, thumbnailSize, thumbnailSize, null);

            graphics.dispose();

            Path thumbnailPath = outputDir.resolve(Long.toString(albumID) + ".jpg");

            ImageIO.write(thumbnail, "jpg", thumbnailPath.toFile());

            return thumbnailPath;

        } catch (IOException e) {

            return null;
        }
    }

    private String getExtension(String mimeType) {

        if (mimeType.toLowerCase().equals("image/png")) {
            return ".png";
        } else if (mimeType.toLowerCase().equals("image/webp")) {
            return ".webp";
        } else {
            return ".jpg";
        }
    }
}
