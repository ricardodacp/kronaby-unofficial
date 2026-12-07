package io.github.ricardodacp.kronabyunofficial;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** MessagePack values used by the watch's GATT characteristics. */
final class MessagePack {
    private static final int MAX_BYTES = 512;
    private static final int MAX_DEPTH = 24;

    private MessagePack() {}

    static byte[] encodeDiscoveryPage(int page) {
        return new byte[] { (byte) 0x92, 0, (byte) 0xd2,
                (byte) (page >>> 24), (byte) (page >>> 16), (byte) (page >>> 8), (byte) page };
    }

    static byte[] encode(Object value) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        write(output, value, 0);
        return output.toByteArray();
    }

    static Object decode(byte[] packet) {
        Reader reader = new Reader(packet);
        Object value = reader.value(0);
        if (reader.input.hasRemaining()) {
            throw new IllegalArgumentException("Trailing MessagePack data");
        }
        return value;
    }

    static Object decodeFirst(byte[] packet) {
        return new Reader(packet).value(0);
    }

    private static void write(ByteArrayOutputStream output, Object value, int depth) {
        checkDepth(depth);
        if (value == null) {
            output.write(0xc0);
        } else if (value instanceof Boolean flag) {
            output.write(flag ? 0xc3 : 0xc2);
        } else if (value instanceof Byte || value instanceof Short
                || value instanceof Integer || value instanceof Long) {
            writeInteger(output, ((Number) value).longValue());
        } else if (value instanceof String string) {
            byte[] bytes = string.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > MAX_BYTES - output.size()) {
                throw new IllegalArgumentException("MessagePack string too large");
            }
            if (bytes.length < 32) {
                output.write(0xa0 | bytes.length);
            } else if (bytes.length < 256) {
                writeSized(output, 0xd9, bytes.length, 1);
            } else {
                writeSized(output, 0xda, bytes.length, 2);
            }
            output.write(bytes, 0, bytes.length);
        } else if (value instanceof List<?> list) {
            writeCollectionHeader(output, list.size(), 0x90, 0xdc);
            for (Object element : list) {
                write(output, element, depth + 1);
            }
        } else if (value instanceof Map<?, ?> map) {
            writeCollectionHeader(output, map.size(), 0x80, 0xde);
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                Object key = entry.getKey();
                if (!(key instanceof Number) && !(key instanceof String)) {
                    throw new IllegalArgumentException("Unsupported MessagePack map key");
                }
                write(output, key, depth + 1);
                write(output, entry.getValue(), depth + 1);
            }
        } else {
            throw new IllegalArgumentException("Unsupported MessagePack value");
        }
        if (output.size() > MAX_BYTES) {
            throw new IllegalArgumentException("MessagePack packet too large");
        }
    }

    private static void writeCollectionHeader(ByteArrayOutputStream output, int size,
                                              int fixed, int wide) {
        if (size > MAX_BYTES - output.size()) {
            throw new IllegalArgumentException("MessagePack collection too large");
        }
        if (size < 16) {
            output.write(fixed | size);
        } else {
            writeSized(output, wide, size, 2);
        }
    }

    private static void writeInteger(ByteArrayOutputStream output, long value) {
        if (value >= -32 && value <= 127) {
            output.write((int) value);
        } else if (value >= 0) {
            if (value <= 0xffL) {
                writeSized(output, 0xcc, value, 1);
            } else if (value <= 0xffffL) {
                writeSized(output, 0xcd, value, 2);
            } else if (value <= 0xffffffffL) {
                writeSized(output, 0xce, value, 4);
            } else {
                writeSized(output, 0xcf, value, 8);
            }
        } else if (value >= Byte.MIN_VALUE) {
            writeSized(output, 0xd0, value, 1);
        } else if (value >= Short.MIN_VALUE) {
            writeSized(output, 0xd1, value, 2);
        } else if (value >= Integer.MIN_VALUE) {
            writeSized(output, 0xd2, value, 4);
        } else {
            writeSized(output, 0xd3, value, 8);
        }
    }

    private static void writeSized(ByteArrayOutputStream output, int marker, long value, int bytes) {
        output.write(marker);
        for (int shift = (bytes - 1) * 8; shift >= 0; shift -= 8) {
            output.write((int) (value >>> shift));
        }
    }

    private static void checkDepth(int depth) {
        if (depth > MAX_DEPTH) {
            throw new IllegalArgumentException("MessagePack value nested too deeply");
        }
    }

    private static final class Reader {
        private final ByteBuffer input;

        Reader(byte[] packet) {
            if (packet == null || packet.length == 0 || packet.length > MAX_BYTES) {
                throw new IllegalArgumentException("Invalid MessagePack packet size");
            }
            input = ByteBuffer.wrap(packet);
        }

        Object value(int depth) {
            checkDepth(depth);
            int marker = (int) number(1, false);
            if (marker < 0x80) return (long) marker;
            if (marker >= 0xe0) return (long) (byte) marker;
            if (marker < 0x90) return map(marker & 0x0f, depth);
            if (marker < 0xa0) return array(marker & 0x0f, depth);
            if (marker < 0xc0) return string(marker & 0x1f);
            return switch (marker) {
                case 0xc0 -> null;
                case 0xc2 -> false;
                case 0xc3 -> true;
                // Status replies (build info, diagnostics) may carry raw bytes or floats.
                case 0xc4 -> bytes(number(1, false));
                case 0xc5 -> bytes(number(2, false));
                case 0xc6 -> bytes(number(4, false));
                case 0xca -> {
                    requireBytes(4);
                    yield (double) input.getFloat();
                }
                case 0xcb -> {
                    requireBytes(8);
                    yield input.getDouble();
                }
                case 0xcc, 0xcd -> number(marker - 0xcb, false);
                case 0xce -> number(4, false);
                case 0xcf -> number(8, false);
                case 0xd0, 0xd1 -> number(marker - 0xcf, true);
                case 0xd2 -> number(4, true);
                case 0xd3 -> number(8, true);
                case 0xd9 -> string(number(1, false));
                case 0xda -> string(number(2, false));
                case 0xdb -> string(number(4, false));
                case 0xdc -> array(number(2, false), depth);
                case 0xdd -> array(number(4, false), depth);
                case 0xde -> map(number(2, false), depth);
                case 0xdf -> map(number(4, false), depth);
                default -> throw new IllegalArgumentException("Unsupported MessagePack marker");
            };
        }

        private long number(int bytes, boolean signed) {
            requireBytes(bytes);
            return switch (bytes) {
                case 1 -> signed ? input.get() : Byte.toUnsignedInt(input.get());
                case 2 -> signed ? input.getShort() : Short.toUnsignedInt(input.getShort());
                case 4 -> signed ? input.getInt() : Integer.toUnsignedLong(input.getInt());
                case 8 -> {
                    long value = input.getLong();
                    if (!signed && value < 0) {
                        throw new IllegalArgumentException("MessagePack uint64 exceeds Java long");
                    }
                    yield value;
                }
                default -> throw new IllegalArgumentException("Invalid MessagePack integer size");
            };
        }

        private String string(long length) {
            requireBytes(length);
            ByteBuffer bytes = input.slice();
            bytes.limit((int) length);
            input.position(input.position() + (int) length);
            try {
                return StandardCharsets.UTF_8.newDecoder().decode(bytes).toString();
            } catch (CharacterCodingException e) {
                throw new IllegalArgumentException("Invalid MessagePack UTF-8", e);
            }
        }

        private byte[] bytes(long length) {
            requireBytes(length);
            byte[] bytes = new byte[(int) length];
            input.get(bytes);
            return bytes;
        }

        private List<Object> array(long count, int depth) {
            requireBytes(count);
            List<Object> result = new ArrayList<>((int) count);
            for (int i = 0; i < count; i++) {
                result.add(value(depth + 1));
            }
            return result;
        }

        private Map<Object, Object> map(long count, int depth) {
            requireBytes(count * 2);
            Map<Object, Object> result = new LinkedHashMap<>();
            for (int i = 0; i < count; i++) {
                Object key = value(depth + 1);
                if (!(key instanceof Long) && !(key instanceof String)) {
                    throw new IllegalArgumentException("Invalid MessagePack map key");
                }
                if (result.containsKey(key)) {
                    throw new IllegalArgumentException("Duplicate MessagePack map key");
                }
                result.put(key, value(depth + 1));
            }
            return result;
        }

        private void requireBytes(long count) {
            if (count < 0 || count > input.remaining()) {
                throw new IllegalArgumentException("Truncated MessagePack data");
            }
        }
    }
}
