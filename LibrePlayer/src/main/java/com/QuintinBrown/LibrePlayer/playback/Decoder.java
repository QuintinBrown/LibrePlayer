package com.QuintinBrown.LibrePlayer.playback;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;

import javax.sound.sampled.AudioFormat;

import org.bytedeco.ffmpeg.avcodec.AVCodec;
import org.bytedeco.ffmpeg.avcodec.AVCodecContext;
import org.bytedeco.ffmpeg.avcodec.AVCodecParameters;
import org.bytedeco.ffmpeg.avcodec.AVPacket;
import org.bytedeco.ffmpeg.avformat.AVFormatContext;
import org.bytedeco.ffmpeg.avformat.AVStream;
import org.bytedeco.ffmpeg.avutil.AVChannelLayout;
import org.bytedeco.ffmpeg.avutil.AVDictionary;
import org.bytedeco.ffmpeg.avutil.AVFrame;
import org.bytedeco.ffmpeg.avutil.AVFrameSideData;
import org.bytedeco.ffmpeg.avutil.AVRational;
import org.bytedeco.ffmpeg.global.avcodec;
import org.bytedeco.ffmpeg.global.avformat;
import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.ffmpeg.global.swresample;
import org.bytedeco.ffmpeg.swresample.SwrContext;
import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.PointerPointer;

/**
 * Decodes the audio stream of a file into an interleaved signed 16-bit little-endian
 * PCM using FFmpeg (via JavaCPP).
 * 
 * <p>Output keeps the source sample rate and channels, only sample rate (to S16) is converted.
 * {@link #getOutputFormat()} to configure the audio line.
 * 
 * <p>Lifecycle: {@link #open(Path)} -> {@link #read(byte[])} (repeat, optionally: {@link #seek(Duration, int)}) -> {@link #close()}.
 * Calling {@link #open(Path)} on an already-open decoder closes the previous file.
 * 
 * <p>Some codecs add encoder delay and padding, FFmpeg reports these via {@code AV_FRAME_DATA_SKIP_SAMPLES} side data, this class
 * trims them so consecutive tracks play without gaps, see {@link #checkGaplessSideData()}.
 * 
 * <p>Threading: NOT thread-safe, all calls, including {@link #close()}, must come from the same thread or be synchronized.
 * 
 * <p>Resources: holds native memory. Always use try-with or call {@link #close()}.
 */

public class Decoder implements AutoCloseable {

    // File currently open
    private Path source;

    // Demuxer, reads container-level packets from the file
    private AVFormatContext formatContext;
    // Decoder instance for the selected audio stream
    private AVCodecContext codecContext;
    // Codec descriptor, owned by FFmpeg (static)
    private AVCodec codec;
    // Selected audio stream
    private AVStream audioStream;

    // Copy of the source channel layout, only held to be released in clean()
    private AVChannelLayout channelLayout;
    // Sample format produced by decoder before conversion to S16
    private int sampleFormat;

    // Reused packet, size() == 0 means "no packet pending"
    private AVPacket packet;
    // Reused frame holding most recently decoded audio
    private AVFrame frame;

    // Converts decoder output to interleaved S16
    private SwrContext swrContext;

    // Index of selected audio stream within the container
    private int audioStreamIndex;

    // Capacity in bytes of pcmBuffer and pcmCache
    private int pcmBufferSize;

    // Describes PCM produced by read(byte[])
    private AudioFormat outputFormat;

    private int outputSampleRate;
    private int outputChannels;
    private int outputSampleFormat;
    // Upper bound on number of samples per channel the resampler may produce. Sizes pcmBuffer. 8192 leaves headroom
    private static final int MAX_OUTPUT_SAMPLES = 8192;

    private boolean eof;
    // True when successful open(Path) and close()
    private boolean initialized;

    // Java side copy of the last converted frame, after gapless trimming
    private byte[] pcmCache;
    // Index of the next unread byte in pcmCache
    private int pcmCachePosition;
    // Index one past the last valid byte in pcmCache
    private int pcmCacheLength;

    // Presentation timestamp of the most recently decoded frame, in the audio stream's timebase or NO_PTS_VALUE if unknown
    private long currentPts = avutil.AV_NOPTS_VALUE;

    // Samples still to be dropped from the START of the output.
    // Accumulates across frames because the encoder delay can be larger than a single frame, each converted frame consumes what it can
    private long pendingSkipSamples = 0;
    // Samples dropped from the front of most recently converted frame
    private int lastTrimSkipSamples = 0;
    // Samples dropped from the end of the most recently converted frame
    private int lastTrimDiscardSamples = 0;
    // Sampples to be dropped from the END of the current frame, this is per-frame and overwritten every time a frame is decoded
    private long pendingFrameDiscard = 0;

    // Native output buffer for swr_convert
    private BytePointer pcmBuffer;

    /**
     * Converts an FFmpeg error code to a readable message
     * @param errorCode negative FFmpg error code
     * @return human-readable description
     */
    private String getErrorString(int errorCode) {
        BytePointer buffer = new BytePointer(1024);
        
        avutil.av_strerror(errorCode, buffer, 1024);

        return buffer.getString();
    }

    /**
     * Throws if an FFmpeg call returned an error
     * @param error return value of an FFmpeg function (negative means error)
     * @throws RuntimeException with FFmpeg's description of the error
     */
    private void checkError(int error) {
        if (error < 0) {
            throw new RuntimeException(getErrorString(error));
        }
    }

    /**
     * Opens the container, probes stream info and selects the best audio stream
     * 
     * @throws RuntimeException if the file cannot be opened/probed or has no audio stream
     */
    private void initializeFormatContext() {
        this.formatContext = avformat.avformat_alloc_context();

        if (formatContext == null) {
            throw new RuntimeException("Failed allocating AVFormatContext");
        }

        int error = avformat.avformat_open_input(
            formatContext,
            source.toAbsolutePath().toString(),
            null,
            null
        );

        checkError(error);

        // Reads some packets to fill in codec parameters, durations, etc.
        error = avformat.avformat_find_stream_info(formatContext, (PointerPointer<?>) null);

        checkError(error);

        // Lets FFmpeg choose the "best" audio stream and picks the default track in multitrack files
        this.audioStreamIndex = avformat.av_find_best_stream(formatContext, avutil.AVMEDIA_TYPE_AUDIO, -1, -1, (PointerPointer<?>) null, 0);
        
        if (audioStreamIndex < 0) {
            throw new RuntimeException("No playable audio stream");
        }

        this.audioStream = formatContext.streams(audioStreamIndex);

    }

    /**
     * Finds and opens a decoder for the selected stream
     * 
     * @throws RuntimeException if no decoder exists for the codec or it fails to open
     */
    private void initializeCodec() {
        AVCodecParameters codecParameters = audioStream.codecpar();

        this.codec = avcodec.avcodec_find_decoder(codecParameters.codec_id());

        if (codec == null) {
            throw new RuntimeException("Unsupported codec: " + codecParameters.codec_id());
        }

        this.codecContext = avcodec.avcodec_alloc_context3(codec);

        if (codecContext == null) {
            throw new RuntimeException("Failed to allocate AVCodecContext");
        }

        // Copy stream parameters (sample rate, channels, etc.) into the decoder context before opening it
        checkError(avcodec.avcodec_parameters_to_context(codecContext, codecParameters));

        checkError(avcodec.avcodec_open2(codecContext, codec, (AVDictionary) null));

        this.channelLayout = new AVChannelLayout();
        avutil.av_channel_layout_copy(channelLayout, codecContext.ch_layout());
        this.sampleFormat = codecContext.sample_fmt();
    }

    /**
     * Configures the resampler to convert decoder output to interleaved S16 while keeping the source sample rate and channel layout,
     * and builds the matching {@link AudioFormat}
     * 
     * @throws RuntimeException if the resampler cannot be allocated or initialized
     */
    private void initializeResampler() {
        AVChannelLayout outputLayout = new AVChannelLayout();

        checkError(avutil.av_channel_layout_copy(outputLayout, codecContext.ch_layout()));

        this.swrContext = swresample.swr_alloc();

        if (swrContext == null) {
            throw new RuntimeException("Failed to allocate SwrContext");
        }

        checkError(
            swresample.swr_alloc_set_opts2(
                swrContext,

                // Output
                outputLayout,
                avutil.AV_SAMPLE_FMT_S16,
                codecContext.sample_rate(),

                // Input
                codecContext.ch_layout(),
                codecContext.sample_fmt(),
                codecContext.sample_rate(),

                0,
                null
            )
        );

        checkError(swresample.swr_init(swrContext));

        this.outputSampleFormat = avutil.AV_SAMPLE_FMT_S16;
        this.outputSampleRate = codecContext.sample_rate();
        this.outputChannels = outputLayout.nb_channels();

        // 16-bit, signed, little-endian, interleaved
        this.outputFormat = new AudioFormat(outputSampleRate, 16, outputChannels, true, false);

        outputLayout.close();
    }

    /**
     * Decodes the next audio frame into {@link #frame}
     * 
     * <p>FFmpeg's decode API is a send/receive pair:
     * <ul>
     *  <li>{@code avcodec_receive_frame} returns a frame if one is ready, {@code EAGAIN} if the decoder needs more input
     *      or {@code EOF} once it has been fully drained.</li>
     *  <li>{@code avcodec_send_packet} feeds compressed data, it returns {@code EAGAIN} if the decoder's input queue is full
     *      (the packet must be resent after receiving the frame).</li>
     * </ul>
     * 
     * <p>Flow: try to receive, if the decoder wants input, read packets from the demuxer (skipping non-audio streams) and send them.
     * At the end of file a {@code null} packet is sent once to put the decoder into draining mode, after which remaining buffered frames
     * are received until {@code AVERROR_EOF}.
     * @return {@code true} if {@link #frame} holds a frame (and {@link #currentPts} was updated), {@code false} once the stream is fully drained
     * (sets {@link #eof})
     * @throws RuntimeException on any FFmpeg error other than EAGAIN/EOF
     */
    private boolean decodeNextFrame() {
        while (true) {

            avutil.av_frame_unref(frame);

            // try to pull queued frame
            int result = avcodec.avcodec_receive_frame(codecContext, frame);

            if (result == 0) {
                currentPts = frame.best_effort_timestamp();
                return true;
            }

            if (result == avutil.AVERROR_EOF) {
                eof = true;
                return false;
            }

            // EAGAIN means "give more input", anything else is fatal
            if (result != avutil.AVERROR_EAGAIN()) {
                checkError(result);
            }

            // Feed the decoder until it accepts a packet or EOF
            while (true) {
                // size() == 0 means no packet is pending, so read a new one. Non-empty packet here was rejected by EAGAIN and must be resent/
                if (packet.size() == 0) {
                    int readResult = avformat.av_read_frame(formatContext, packet);

                    if (readResult == avutil.AVERROR_EOF) {
                        // A null packet signals end of stream and starts draining
                        checkError(avcodec.avcodec_send_packet(codecContext, null));
                        break;
                    }

                    checkError(readResult);

                    // Ignore packets from other streams (video, sutitles, etc.)
                    if (packet.stream_index() != audioStreamIndex) {
                        avcodec.av_packet_unref(packet);
                        continue;
                    }
                }

                int sendResult = avcodec.avcodec_send_packet(codecContext, packet);

                if (sendResult == 0) {
                    // Accepted: release the packet's data and resets size to 0
                    avcodec.av_packet_unref(packet);
                    break;
                }

                if (sendResult == avutil.AVERROR_EAGAIN()) {
                    // Decoder is full, keep the packet and go receive frames
                    break;
                }

                avcodec.av_packet_unref(packet);
                checkError(sendResult);
            }
        }
    }

    /**
     * Resamples the current {@link #frame} to S16 into {@code output} and records how many samples should be trimmed from start
     * and end for gapless playback.
     * 
     * <p>The returned byte count converts the ENTIRE converted frame, the trimming is applied to the caller using {@link #lastTrimSkipSamples}
     * and {@link #lastTrimDiscardSamples}.
     * 
     * @param output native buffer with capacity for at least {@link MAX_OUTPUT_SAMPLES} samples per channel
     * @return number of bytes written to {@code output}
     * @throws RuntimeException if the frame would exceed the buffer capacity or the resampler fails
     */
    private int convertFrametoPCM(BytePointer output) {
        checkGaplessSideData();

        // Worst case output size for this input, including samples the resampler buffered internally
        int maxPossibleSamples = swresample.swr_get_out_samples(swrContext, frame.nb_samples());

        if (maxPossibleSamples < 0) {
            throw new RuntimeException("Failed to compute output sample count: " + getErrorString(maxPossibleSamples));
        }

        if (maxPossibleSamples > MAX_OUTPUT_SAMPLES) {
            throw new RuntimeException(
                "PCM buffer too small, need capacity for: " + maxPossibleSamples + "only have: " + MAX_OUTPUT_SAMPLES
            );
        }

        // swr_convert takes an array of plane pointers, S16 is interleaved so there is exactly one plane
        PointerPointer<BytePointer> outputPointer = new PointerPointer<>(1);
        outputPointer.put(0, output);

        int outputSamples = swresample.swr_convert(
            swrContext,
            outputPointer,
            MAX_OUTPUT_SAMPLES,
            frame.data(),
            frame.nb_samples()
        );

        if (outputSamples < 0) {
            outputPointer.close();
            throw new RuntimeException("Failed to resample: " + getErrorString(outputSamples));
        }

        // Start trim: consume as much of the outstanding skip as this frame can provide (encoder delay may span several frames)
        int skip = (int) Math.min(pendingSkipSamples, outputSamples);
        pendingSkipSamples -= skip;

        // End trim: applies to the tail of whatever remains post-skip
        int remaining = outputSamples - skip;
        int discard = (int) Math.min(pendingFrameDiscard, remaining);

        lastTrimSkipSamples = skip;
        lastTrimDiscardSamples = discard;

        int bytesPerSample = avutil.av_get_bytes_per_sample(avutil.AV_SAMPLE_FMT_S16);

        outputPointer.close();

        return outputSamples * outputChannels * bytesPerSample;
    }

    /**
     * Resets decoder and resampler state after a seek so no stale data from the old position leaks into the output.
     * Clears {@link #eof} which allows seeking backwards after reaching the end
     */
    private void flushDecoder() {
        if (codecContext != null) {
            // Drops all buffered frames/packets inside the decoder
            avcodec.avcodec_flush_buffers(codecContext);
        }

        if (swrContext != null) {
            // Discards any samples buffered inside the resampler
            swresample.swr_close(swrContext);
            checkError(swresample.swr_init(swrContext));
        }

        this.eof = false;
    }

    /**
     * Releases every native resource and resets state. Safe to call multiple times and on a partially initialized decoder
     * (used for cleanup when {@link #open(Path)} fails midway)
     */
    private void clean() {
        if (frame != null) {
            avutil.av_frame_unref(frame);
            avutil.av_frame_free(frame);
            frame = null;
        }

        if (packet != null) {
            avcodec.av_packet_unref(packet);
            avcodec.av_packet_free(packet);
            packet = null;
        }

        if (swrContext != null) {
            swresample.swr_free(swrContext);
            swrContext = null;
        }

        if (codecContext != null) {
            avcodec.avcodec_free_context(codecContext);
            codecContext = null;
        }

        if (formatContext != null) {
            avformat.avformat_close_input(formatContext);
            formatContext = null;
        }

        if (pcmBuffer != null) {
            pcmBuffer.close();
            pcmBuffer = null;
        }

        if (channelLayout != null) {
            avutil.av_channel_layout_uninit(channelLayout);
            channelLayout.close();
            channelLayout = null;
        }

        // audioStream and codec are owned by formatContext / FFmpeg itself, so they are only dereferenced, not freed.
        audioStream = null;
        codec = null;

        initialized = false;
        eof = false;
    }

    /**
     * Reads the {@code AV_FRAME_DATA_SKIP_SAMPLES} side data of the current frame and updates the gapless trimming state.
     * 
     * <pre>
     * bytes 0-3 uint32 samples to skip at the START of the frame
     * bytes 4-7 uint32 samples to discard at the END of the frame
     * byte   8  uint8 reason for the start skip
     * byte   9  uint8 reason for the end discard
     * </pre>
     * Only the two counts are used here. Start skips are accumulated into {@link #pendingSkipSamples} (since encoder delay can exceed one frame)
     * the end discard replaces {@link #pendingFrameDiscard} on every frame (0 when frame carries no side data).
     */
    private void checkGaplessSideData() {
        AVFrameSideData sd = avutil.av_frame_get_side_data(frame, avutil.AV_FRAME_DATA_SKIP_SAMPLES);

        long frameDiscard = 0;

        if (sd != null && !sd.isNull()) {
            BytePointer data = sd.data();
            // Mask to treat the 32-bit values as unsigned
            long skip = data.getInt(0) & 0xFFFFFFFFL;
            frameDiscard = data.getInt(4) & 0xFFFFFFFFL;

            if (skip > 0) {
                pendingSkipSamples += skip;
            }
        }

        this.pendingFrameDiscard = frameDiscard;
    }
    
    /**
     * Opens a media file and prepares to decode its best audio stream. If this decoder is already open, the previous file is closed first.
     * On failure all partially allocated resources are released and the decoder is left closed
     * @param file path to the media file, must exist
     * @throws NullPointerException if {@code file} is {@code null}
     * @throws RuntimeException if the file does not exist, has no audio stream, uses an unsupported codec, or any FFmpeg call fails
     */
    public void open(Path file) {
        if (initialized) {
            close();
        }

        Objects.requireNonNull(file, "file");

        if (!Files.exists(file)) {
            throw new RuntimeException("File does not exist: " + file);
        }

        this.source = file;

        try {
            initializeFormatContext();
            initializeCodec();
            initializeResampler();

            int bytesPerSample = avutil.av_get_bytes_per_sample(outputSampleFormat);

            // Room for one worst-case frame of interleaved S16 samples
            pcmBufferSize = MAX_OUTPUT_SAMPLES * outputChannels * bytesPerSample;

            pcmBuffer = new BytePointer(pcmBufferSize);

            if (pcmBuffer == null) {
                throw new RuntimeException("Failed to allocate PCM buffer");
            }

            pcmCache = new byte[pcmBufferSize];
            pcmCachePosition = 0;
            pcmCacheLength = 0;

            packet = avcodec.av_packet_alloc();

            if (packet == null) {
                throw new RuntimeException("Failed to allocate AVPacket");
            }

            frame = avutil.av_frame_alloc();

            if (frame == null) {
                throw new RuntimeException("Failed to allocate AVFrame");
            }

            eof = false;
            initialized = true;

        } catch (Exception e) {
            clean();
            throw e;
        }
    }

    /**
     * Fills {@code buffer} with PCM bytes, decoding as many frames as needed. Leftover bytes from the last decoded frame are kept
     * and returned by the next call, so any buffer size works.
     * 
     * <p>The buffer is filled completely unless the end of the stream is reached in which case a short count is returned. The next call
     * then returns {@code -1}. Callers writing to an audio line should only write the returned number of bytes, and should align buffer sizes
     * to the frame size ({@code channels * 2} bytes) to avoid splitting a sample frame.
     * 
     * @param buffer destination array
     * @return number of bytes written, or {@code -1} if the stream is already exhausted and nothing written
     * @throws RuntimeException if FFmpeg reports a decode or resample error
     */
    public int read(byte[] buffer) {
        int totalCopied = 0;

        while (totalCopied < buffer.length) {
            // Cache drained: decode and convert the next frame.
            if (pcmCachePosition >= pcmCacheLength) {
                // EOF
                if (!decodeNextFrame()) {
                    if (totalCopied == 0) {
                        return -1;
                    }

                    break;
                }

                // Convert into the native buffer, then copy it to the Java cache
                int bytes = convertFrametoPCM(pcmBuffer);
                pcmBuffer.position(0);
                pcmBuffer.get(pcmCache, 0, bytes);

                int bytesPerSample = avutil.av_get_bytes_per_sample(avutil.AV_SAMPLE_FMT_S16);
                int frameStride = outputChannels * bytesPerSample;

                // Apply gapless trim: start reading after the skipped samples and stop before the discarded tail
                pcmCachePosition = lastTrimSkipSamples * frameStride;
                pcmCacheLength = bytes - (lastTrimDiscardSamples * frameStride);
            }

            int available = pcmCacheLength - pcmCachePosition;

            int wanted = buffer.length - totalCopied;

            int copy = Math.min(available, wanted);

            System.arraycopy(pcmCache, pcmCachePosition, buffer, totalCopied, copy);

            pcmCachePosition += copy;
            totalCopied += copy;
        }

        return totalCopied;
    }

    /**
     * Seeks to the given position and discards all buffered audio so the next {@link #read(byte[])} returns data from the new position.
     * 
     * <p>Seeking is container-dependent: with {@code avformat.AV_SEEK_BACKWARD} FFmpeg lands on the nearest keyframe at or before the target
     * which may be slightly earlier than requested. Also clears the end-of-stream state, so it can be used to restart or rewind after playback.
     * 
     * @param position target time from the start of the stream
     * @param flags FFmoeg seek flags (e.g. {@code AVSEEK_FLAG_BACKWARD})
     * @return the requested target converted to the stream's time base (not the position FFmpeg landed on)
     * @throws NullPointerException if {@code position} is {@code null}
     * @throws RuntimeException if the seek fails
     */
    public long seek(Duration position, int flags) {
        Objects.requireNonNull(position, "position");

        // Converts milliseconds -> stream time base ticks
        long timestamp = avutil.av_rescale_q(position.toMillis(), avutil.av_make_q(1, 1000), audioStream.time_base());

        checkError(
            avformat.av_seek_frame(formatContext, audioStreamIndex, timestamp, flags)
        );

        flushDecoder();

        // Drop any packet/frame left over from before seek
        avcodec.av_packet_unref(packet);
        avutil.av_frame_unref(frame);

        // Empty the PCM cache so old audio is not played after the seek
        pcmCachePosition = 0;
        pcmCacheLength = 0;

        return timestamp;
    }

    public AudioFormat getOutputFormat(){return outputFormat;}

    public boolean isFinished() {
        return eof && pcmCachePosition >= pcmCacheLength;
    }

    public int getOutputSampleRate(){return outputSampleRate;}

    public int getOutputChannels(){return outputChannels;}

    public long getTotalSamples(){
        if (audioStream == null) {
            return 0;
        }

        AVRational timeBase = audioStream.time_base();

        long duration = audioStream.duration();

        if (duration == avutil.AV_NOPTS_VALUE) {
            return 0;
        }

        double seconds = duration * avutil.av_q2d(timeBase);

        return (long) (seconds * outputSampleRate);
    }

    public Duration getDuration(){
        if (audioStream == null) {
            return Duration.ZERO;
        }

        long duration = audioStream.duration();

        if (duration == avutil.AV_NOPTS_VALUE) {
            return Duration.ZERO;
        }

        double seconds = duration * avutil.av_q2d(audioStream.time_base());

        return Duration.ofMillis((long) (seconds * 1000));
    }

    public Duration getCurrentTime(){
        if (currentPts == avutil.AV_NOPTS_VALUE || audioStream == null) {
            return Duration.ZERO;
        }

        double seconds = currentPts * avutil.av_q2d(audioStream.time_base());

        return Duration.ofMillis((long) (seconds * 1000));
    }

    public String getCodecName(){if (codec == null){return null;} return codec.name().getString();}

    public long getBitrate(){if (codecContext == null){return 0;} return codecContext.bit_rate();}

    public Path getSource() {
        return source;
    }

    public boolean isInitialized() {
        return initialized;
    }

    public boolean isEOF() {
        return eof;
    }

    public int getAudioStreamIndex() {
        return audioStreamIndex;
    }

    public String getSampleFormatName() {
        return avutil.av_get_sample_fmt_name(sampleFormat).getString();
    }

    public int getBitDepth() {
        return avutil.av_get_bytes_per_sample(outputSampleFormat) * 8;
    }

    @Override
    public void close() {
        clean();
    }
}
