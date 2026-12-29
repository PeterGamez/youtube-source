package dev.lavalink.youtube.sabr;

import com.sedmelluq.discord.lavaplayer.tools.io.HttpClientTools;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpInterface;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpInterfaceManager;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;

public class SabrStreamBufferTest {

    private static MediaHeader header(int sequenceNumber, long startRange, boolean isInit, long startMs, long durationMs) {
        MediaHeader h = new MediaHeader();
        h.itag = 251;
        h.isInitSeg = isInit;
        h.sequenceNumber = sequenceNumber;
        h.startRange = startRange;
        h.startMs = startMs;
        h.durationMs = durationMs;
        return h;
    }

    @Test
    public void sequentialReadsSparseSeekAndClose() throws Exception {
        HttpInterfaceManager manager = HttpClientTools.createCookielessThreadLocalManager();
        try (HttpInterface httpInterface = manager.getInterface();
             SabrStream stream = new SabrStream(
                 httpInterface,
                 new URI("https://example.com/videoplayback"),
                 new byte[]{1},
                 null,
                 new SabrClientInfo(1, "2.0", null, null),
                 new FormatId(251, 0, null),
                 false,
                 200L,
                 60_000L
             )) {
            stream.storeSegment(header(0, 0, true, 0, 0), "abcd".getBytes(StandardCharsets.US_ASCII));
            stream.storeSegment(header(1, 4, false, 0, 1000), "ef".getBytes(StandardCharsets.US_ASCII));
            stream.storeSegment(header(2, 6, false, 1000, 1000), "ghijk".getBytes(StandardCharsets.US_ASCII));
            // Sparse segment placed at a higher file offset (simulates after a seek).
            stream.storeSegment(header(10, 100, false, 30_000, 1000), "XYZ".getBytes(StandardCharsets.US_ASCII));

            Assertions.assertTrue(stream.hasByte(0));
            Assertions.assertTrue(stream.hasByte(10));
            Assertions.assertFalse(stream.hasByte(11));
            Assertions.assertTrue(stream.hasByte(100));
            Assertions.assertTrue(stream.hasByte(102));
            Assertions.assertFalse(stream.hasByte(103));

            // Sequential reads across init + media chunk boundaries.
            byte[] sequential = new byte[11];
            int total = 0;
            while (total < sequential.length) {
                int n = stream.read(sequential, total, Math.min(3, sequential.length - total));
                Assertions.assertTrue(n > 0);
                total += n;
            }
            Assertions.assertEquals("abcdefghijk", new String(sequential, StandardCharsets.US_ASCII));

            // Sparse seek forward (bypassing SeekableInputStream.skip for gaps under MAX_SKIP_DISTANCE) and read.
            stream.seekHard(100);
            byte[] sparse = new byte[3];
            Assertions.assertEquals(3, stream.read(sparse, 0, 3));
            Assertions.assertEquals("XYZ", new String(sparse, StandardCharsets.US_ASCII));

            // Backwards seek to offset 0.
            stream.seekHard(0);
            Assertions.assertEquals('a', (char) stream.read());

            // close() releases stored chunks.
            stream.close();
            Assertions.assertFalse(stream.hasByte(0));
            Assertions.assertFalse(stream.hasByte(100));
        } finally {
            manager.close();
        }
    }
}
