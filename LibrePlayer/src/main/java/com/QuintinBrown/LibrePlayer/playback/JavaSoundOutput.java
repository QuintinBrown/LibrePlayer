package com.QuintinBrown.LibrePlayer.playback;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class JavaSoundOutput implements AudioOutput {
    private static final Logger LOGGER = LoggerFactory.getLogger(JavaSoundOutput.class);

    private SourceDataLine line;
    private boolean paused;
    private float volume = 1.0f;

    @Override
    public void open(AudioFormat format) {

        try {
            // Release the previous audio line
            if (line != null) {
                line.stop();
                line.flush();
                line.close();
                line = null;
            }
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
            line = (SourceDataLine) AudioSystem.getLine(info);

            line.open(format);
            applyVolume();
            LOGGER.info("Dataline opened");

        } catch (LineUnavailableException e) {
            throw new RuntimeException("Failed to open audio device " + e);
        }
    }

    @Override
    public void start() {
        if (line == null) {
            throw new IllegalStateException("Output not opened");
        }

        line.start();
        paused = false;
    }

    @Override
    public void write(byte[] data, int offset, int length) {
        if (line == null) {
            throw new IllegalStateException("Output not opened");
        }

        if (!paused) {
            line.write(data, offset, length);
        }
    }

    @Override
    public void pause() {
        if (line != null) {
            line.stop();
            paused = true;
        }
        LOGGER.info("Playback Paused");
    }

    @Override
    public void resume() {
        if (line != null) {
            line.start();
            paused = false;
        }

        LOGGER.info("Playback resumed");
    }

    @Override
    public void flush() {
        if (line != null) {
            line.flush();
        }

        LOGGER.info("Line flushed");
    }

    @Override
    public boolean isOpen() {
        return line != null && line.isOpen();
    }

    @Override
    public synchronized void close() {
        if (line != null) {
            try {
                line.stop();
                line.flush();
                line.close();

                LOGGER.info("Line closed");
            } finally {
                line = null;
                paused = false;
            }
        }
    }

    @Override
    public void stop() {
        if (line != null) {
            line.stop();
            line.flush();
        }
    }

    @Override 
    public void setVolume(float volume) {
        this.volume = Math.max(0.0f, Math.min(1.0f, volume));

        applyVolume();
    }

    private void applyVolume() {

        if (line == null || !line.isOpen()) {
            return;
        }

        if (!line.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            LOGGER.warn("MASTER_GAIN control is not supported");
            return;
        }

        FloatControl gainControl = (FloatControl) line.getControl(FloatControl.Type.MASTER_GAIN);

        float dB;

        if (volume <= 0.0001f) {
            dB = gainControl.getMinimum();
        } else {
            dB = (float) (20.0 * Math.log10(volume));
        }

        dB = Math.max(gainControl.getMinimum(), Math.min(gainControl.getMaximum(), dB));

        gainControl.setValue(dB);
    }
}
