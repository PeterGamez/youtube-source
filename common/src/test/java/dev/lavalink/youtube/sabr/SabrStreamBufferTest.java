package dev.lavalink.youtube.sabr;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

public class SabrStreamBufferTest {

    @Test
    public void sequentialReadsBackwardsSeeksCrossChunkCopyAndClear() {
        SabrStream.ChunkedByteBuffer buffer = new SabrStream.ChunkedByteBuffer();
        buffer.append("abcd".getBytes(StandardCharsets.US_ASCII));
        buffer.append(new byte[0]);
        buffer.append("ef".getBytes(StandardCharsets.US_ASCII));
        buffer.append("ghijk".getBytes(StandardCharsets.US_ASCII));

        Assertions.assertEquals(11L, buffer.length());

        // Sequential single-byte reads across chunk boundaries.
        StringBuilder sb = new StringBuilder();
        for (long i = 0; i < buffer.length(); i++) {
            sb.append((char) buffer.get(i));
        }
        Assertions.assertEquals("abcdefghijk", sb.toString());

        // Cross-chunk copy after backwards seek.
        byte[] slice = new byte[6];
        buffer.copyTo(2, slice, 0, 6);
        Assertions.assertEquals("cdefgh", new String(slice, StandardCharsets.US_ASCII));

        // Copy starting from earlier chunk than cached cursor.
        byte[] head = new byte[5];
        buffer.copyTo(0, head, 0, 5);
        Assertions.assertEquals("abcde", new String(head, StandardCharsets.US_ASCII));

        // Single-byte read at the end after copyTo.
        Assertions.assertEquals('k', (char) buffer.get(10));

        // Clear resets length and cached cursor.
        buffer.clear();
        Assertions.assertEquals(0L, buffer.length());
        buffer.append("xy".getBytes(StandardCharsets.US_ASCII));
        Assertions.assertEquals('x', (char) buffer.get(0));
        Assertions.assertEquals('y', (char) buffer.get(1));
    }
}
