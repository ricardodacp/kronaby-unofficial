package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class MessagePackTest {
    static byte[] hex(String packet) {
        return HexFormat.of().parseHex(packet.replace(" ", ""));
    }

    @Test
    public void mapDiscoveryPageUsesSignedInt32() {
        assertArrayEquals(hex("92 00 d2 00 00 00 02"), MessagePack.encodeDiscoveryPage(2));
    }

    @Test
    public void vibrationEncodesCommandIdAndUnsignedDurations() {
        assertArrayEquals(hex("81 51 93 cc 96 64 cd 01 2c"),
                MessagePack.encode(Map.of(81, List.of(150, 100, 300))));
    }

    @Test
    public void decodesNestedFieldsAndNormalizesIntegers() {
        assertEquals(Map.of(37L, true, 21L, List.of(List.of(-60L, 300L), "ação")),
                MessagePack.decode(hex("82 25 c3 15 92 92 d0 c4 cd 01 2c a6 61 c3 a7 c3 a3 6f")));
    }

    @Test
    public void rejectsDuplicateKeysAcrossDifferentIntegerFormats() {
        assertThrows(IllegalArgumentException.class,
                () -> MessagePack.decode(hex("82 01 c0 d2 00 00 00 01 c0")));
    }

    @Test
    public void rejectsTrailingBytesForOrdinaryPackets() {
        assertThrows(IllegalArgumentException.class, () -> MessagePack.decode(hex("81 25 c3 20")));
    }

    @Test
    public void canDecodeKnownMalformedCapabilitiesReply() {
        assertEquals(Map.of(37L, true), MessagePack.decodeFirst(hex("81 25 c3 20 01")));
    }

    @Test
    public void rejectsTruncatedAndMalformedUtf8() {
        assertThrows(IllegalArgumentException.class, () -> MessagePack.decode(hex("92 01")));
        assertThrows(IllegalArgumentException.class, () -> MessagePack.decode(hex("a1 ff")));
    }

    @Test
    public void rejectsOversizeValuesBeforeAllocatingCollections() {
        assertThrows(IllegalArgumentException.class, () -> MessagePack.decode(hex("dd 00 01 00 00")));
        assertThrows(IllegalArgumentException.class, () -> MessagePack.decode(new byte[513]));
    }
}
