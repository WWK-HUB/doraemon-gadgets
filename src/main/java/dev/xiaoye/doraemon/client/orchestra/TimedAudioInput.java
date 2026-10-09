package dev.xiaoye.doraemon.client.orchestra;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** The HTTP body remains streaming; stalled reads and decoder initialization are bounded. */
final class TimedAudioInput extends FilterInputStream {
    private static final java.util.concurrent.ScheduledExecutorService WATCHDOG =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "doraemon-audio-timeouts"); thread.setDaemon(true); return thread;
            });
    private final long idleNanos, initializationNanos, created = System.nanoTime();
    private volatile long lastRead = created;
    private volatile boolean initialized, closed, expired;
    private final ScheduledFuture<?> watch;

    TimedAudioInput(InputStream input) { this(input, Duration.ofSeconds(20), Duration.ofSeconds(45)); }
    TimedAudioInput(InputStream input, Duration idle, Duration initialization) {
        super(input); idleNanos = idle.toNanos(); initializationNanos = initialization.toNanos();
        watch = WATCHDOG.scheduleAtFixedRate(this::checkDeadline, 25, 25, TimeUnit.MILLISECONDS);
    }
    private void checkDeadline() {
        long now = System.nanoTime();
        if (!closed && (now - lastRead >= idleNanos || !initialized && now - created >= initializationNanos)) {
            expired = true;
            try { close(); } catch (IOException ignored) {}
        }
    }
    void initialized() throws IOException { checkOpen(); initialized = true; }
    boolean timedOut() { return expired; }
    private void checkOpen() throws IOException {
        if (closed) throw new IOException(expired ? "Audio stream timed out" : "Audio stream cancelled");
    }
    @Override public int read() throws IOException {
        checkOpen(); int result = in.read(); checkOpen(); lastRead = System.nanoTime(); return result;
    }
    @Override public int read(byte[] bytes, int offset, int length) throws IOException {
        checkOpen(); int result = in.read(bytes, offset, length); checkOpen(); lastRead = System.nanoTime(); return result;
    }
    @Override public void close() throws IOException {
        if (closed) return;
        closed = true;
        if (watch != null) watch.cancel(false);
        super.close();
    }
}
