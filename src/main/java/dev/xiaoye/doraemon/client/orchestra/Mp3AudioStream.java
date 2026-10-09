package dev.xiaoye.doraemon.client.orchestra;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import net.minecraft.client.sounds.AudioStream;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

/** Decodes one MP3 frame at a time into the PCM chunks requested by Minecraft's sound engine. */
public final class Mp3AudioStream implements AudioStream {
    private final Bitstream bitstream;
    private final Decoder decoder = new Decoder();
    private final AudioFormat format;
    private byte[] frame = new byte[0];
    private int cursor;
    private volatile boolean ended;
    public static final class InvalidAudioException extends IOException {
        InvalidAudioException(String message, Throwable cause) { super(message, cause); }
    }
    public boolean ended() { return ended; }

    public Mp3AudioStream(InputStream input) throws IOException {
        bitstream = new Bitstream(input);
        try {
            if (!nextFrame()) throw new InvalidAudioException("音频没有可解码的 MP3 帧", null);
            // OpenAL spatializes mono buffers; stereo music bypasses positional attenuation.
            format = new AudioFormat(decoder.getOutputFrequency(), 16, 1, true, false);
        } catch (Exception e) {
            try { bitstream.close(); } catch (Exception ignored) {}
            throw e instanceof IOException io ? io : new InvalidAudioException("MP3 解码失败", e);
        }
    }
    private boolean nextFrame() throws IOException {
        if (ended) return false;
        try {
            Header header = bitstream.readFrame();
            if (header == null) { ended = true; return false; }
            SampleBuffer samples = (SampleBuffer) decoder.decodeFrame(header, bitstream);
            short[] pcm = samples.getBuffer();
            int length = samples.getBufferLength();
            int channels = samples.getChannelCount();
            frame = new byte[length / channels * 2];
            for (int i = 0, out = 0; i < length; i += channels, out += 2) {
                int sum = 0;
                for (int channel = 0; channel < channels; channel++) sum += pcm[i + channel];
                int mono = sum / channels;
                frame[out] = (byte) mono; frame[out + 1] = (byte) (mono >>> 8);
            }
            cursor = 0; bitstream.closeFrame(); return true;
        } catch (Exception e) {
            Throwable cause = e;
            while (cause.getCause() != null) cause = cause.getCause();
            if (cause instanceof IOException io) throw io;
            throw new InvalidAudioException("MP3 音频流解码失败", e);
        }
    }
    public void skipSeconds(double seconds) throws IOException {
        long bytes = Math.max(0, (long) (seconds * format.getFrameRate()) * format.getFrameSize());
        while (bytes > 0) {
            if (cursor >= frame.length && !nextFrame()) return;
            int skipped = (int) Math.min(bytes, frame.length - cursor);
            cursor += skipped; bytes -= skipped;
        }
    }
    @Override public AudioFormat getFormat() { return format; }
    @Override public ByteBuffer read(int bytes) throws IOException {
        ByteBuffer result = ByteBuffer.allocateDirect(bytes);
        while (result.hasRemaining()) {
            if (cursor >= frame.length && !nextFrame()) break;
            int count = Math.min(result.remaining(), frame.length - cursor);
            result.put(frame, cursor, count); cursor += count;
        }
        result.flip(); return result;
    }
    @Override public void close() throws IOException {
        try { bitstream.close(); } catch (Exception e) { throw new IOException(e); }
    }
}
