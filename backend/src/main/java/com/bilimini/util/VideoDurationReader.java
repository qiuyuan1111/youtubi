package com.bilimini.util;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Set;

/**
 * 只解析 MP4/M4V/MOV 容器中的 moov/mvhd，避免为读取时长引入额外依赖。
 */
public final class VideoDurationReader {
    private static final Set<String> SUPPORTED_EXTENSIONS = Set.of("mp4", "m4v", "mov");

    private VideoDurationReader() {
    }

    public static int readSeconds(Path path, String extension) {
        if (path == null || extension == null || !SUPPORTED_EXTENSIONS.contains(extension)) {
            return 0;
        }
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "r")) {
            long length = file.length();
            long position = 0;
            while (position + 8 <= length) {
                file.seek(position);
                long size = file.readInt() & 0xFFFFFFFFL;
                String type = readType(file);
                long headerSize = 8;
                if (size == 1) {
                    size = file.readLong();
                    headerSize = 16;
                } else if (size == 0) {
                    size = length - position;
                }
                if (size < headerSize) {
                    break;
                }
                if ("moov".equals(type)) {
                    Integer seconds = readMoov(file, position + headerSize, position + size);
                    if (seconds != null) {
                        return seconds;
                    }
                }
                position += size;
            }
        } catch (IOException | RuntimeException ignored) {
            return 0;
        }
        return 0;
    }

    private static Integer readMoov(RandomAccessFile file, long start, long end) throws IOException {
        long position = start;
        while (position + 8 <= end) {
            file.seek(position);
            long size = file.readInt() & 0xFFFFFFFFL;
            String type = readType(file);
            long headerSize = 8;
            if (size == 1) {
                size = file.readLong();
                headerSize = 16;
            } else if (size == 0) {
                size = end - position;
            }
            if (size < headerSize) {
                break;
            }
            if ("mvhd".equals(type)) {
                int version = file.readUnsignedByte();
                file.skipBytes(3);
                long timescale;
                long duration;
                if (version == 1) {
                    file.skipBytes(16);
                    timescale = file.readInt() & 0xFFFFFFFFL;
                    duration = file.readLong();
                } else {
                    file.skipBytes(8);
                    timescale = file.readInt() & 0xFFFFFFFFL;
                    duration = file.readInt() & 0xFFFFFFFFL;
                }
                if (timescale > 0 && duration > 0) {
                    return (int) Math.min(duration / timescale, Integer.MAX_VALUE);
                }
                return null;
            }
            position += size;
        }
        return null;
    }

    private static String readType(RandomAccessFile file) throws IOException {
        byte[] type = new byte[4];
        file.readFully(type);
        return new String(type, StandardCharsets.US_ASCII);
    }
}
