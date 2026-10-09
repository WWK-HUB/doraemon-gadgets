package dev.xiaoye.doraemon.client.orchestra;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.time.Duration;
import java.util.concurrent.*;

class TimedAudioInputTest {
    @Test void blockedReadIsClosedByIdleDeadline() throws Exception {
        BlockingInput raw = new BlockingInput();
        try (TimedAudioInput input = new TimedAudioInput(raw, Duration.ofMillis(80), Duration.ofSeconds(2))) {
            var reader = CompletableFuture.runAsync(() -> assertThrows(IOException.class, input::read));
            assertTrue(raw.closed.await(2, TimeUnit.SECONDS)); reader.get(2, TimeUnit.SECONDS);
        }
    }
    @Test void initializationHasATotalDeadlineEvenWhenBytesKeepArriving() throws Exception {
        InputStream raw = new InputStream() { @Override public int read() { return 1; } };
        try (TimedAudioInput input = new TimedAudioInput(raw, Duration.ofSeconds(2), Duration.ofMillis(80))) {
            long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            IOException failure = null;
            while (System.nanoTime() < until) { try { input.read(); } catch (IOException ex) { failure=ex; break; } }
            assertNotNull(failure, "Continuous input must not bypass the decoder initialization deadline");
        }
    }
    @Test void explicitCancellationClosesABlockedDecoderRead() throws Exception {
        BlockingInput raw = new BlockingInput(); TimedAudioInput input = new TimedAudioInput(raw, Duration.ofSeconds(3), Duration.ofSeconds(3));
        var reader = CompletableFuture.runAsync(() -> assertThrows(IOException.class, input::read));
        input.close(); assertTrue(raw.closed.await(1, TimeUnit.SECONDS)); reader.get(2,TimeUnit.SECONDS);
    }
    private static final class BlockingInput extends InputStream {
        final CountDownLatch closed = new CountDownLatch(1);
        @Override public int read() throws IOException {
            try { if (!closed.await(3,TimeUnit.SECONDS)) throw new IOException("test deadline"); }
            catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new IOException(ex); }
            throw new IOException("closed");
        }
        @Override public void close() { closed.countDown(); }
    }
}
