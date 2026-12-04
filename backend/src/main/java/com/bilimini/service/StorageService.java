package com.bilimini.service;

import com.bilimini.config.StorageException;
import com.bilimini.service.storage.MediaStorage;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

@Service
public class StorageService {
    private static final Set<String> VIDEO_EXTENSIONS = Set.of("mp4", "webm", "mov", "m4v");
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final long MAX_VIDEO_BYTES = 500L * 1024 * 1024;
    private static final long MAX_COVER_BYTES = 20L * 1024 * 1024;
    private static final long MAX_AVATAR_BYTES = 5L * 1024 * 1024;

    private final MediaStorage mediaStorage;

    public StorageService(MediaStorage mediaStorage) {
        this.mediaStorage = mediaStorage;
    }

    public String storeVideo(MultipartFile file) {
        return store(file, "videos", VIDEO_EXTENSIONS, MAX_VIDEO_BYTES,
                "不支持的视频格式", "视频文件不能超过500MB");
    }

    public String storeCover(MultipartFile file) {
        return store(file, "covers", IMAGE_EXTENSIONS, MAX_COVER_BYTES,
                "不支持的封面格式", "封面图片不能超过20MB");
    }

    public String storeAvatar(MultipartFile file) {
        return store(file, "avatars", IMAGE_EXTENSIONS, MAX_AVATAR_BYTES,
                "不支持的图片格式", "头像图片不能超过5MB");
    }

    public Path resolve(String url) {
        return mediaStorage.resolve(url);
    }

    public Path allocate(String folder, String extension) {
        return mediaStorage.allocate(folder, extension);
    }

    public String urlOf(Path path) {
        return mediaStorage.urlOf(path);
    }

    public void deleteByUrl(String url) {
        mediaStorage.delete(url);
    }

    private String store(MultipartFile file, String folder, Set<String> allowed, long maxBytes,
                         String errorMessage, String sizeMessage) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("上传文件不能为空");
        }
        if (file.getSize() > maxBytes) {
            throw new IllegalArgumentException(sizeMessage);
        }
        String extension = extensionOf(file.getOriginalFilename());
        if (!allowed.contains(extension)) {
            throw new IllegalArgumentException(errorMessage);
        }
        verifySignature(file, extension, errorMessage);
        return mediaStorage.store(file, folder, extension);
    }

    private void verifySignature(MultipartFile file, String extension, String errorMessage) {
        byte[] header = new byte[12];
        int read;
        try (InputStream input = file.getInputStream()) {
            read = input.readNBytes(header, 0, header.length);
        } catch (IOException exception) {
            throw new StorageException("文件读取失败", exception);
        }
        boolean valid = switch (extension) {
            case "mp4", "m4v", "mov" -> read >= 8 && matches(header, 4, "ftyp");
            case "webm" -> read >= 4
                    && (header[0] & 0xFF) == 0x1A && (header[1] & 0xFF) == 0x45
                    && (header[2] & 0xFF) == 0xDF && (header[3] & 0xFF) == 0xA3;
            case "jpg", "jpeg" -> read >= 3
                    && (header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8 && (header[2] & 0xFF) == 0xFF;
            case "png" -> read >= 8
                    && (header[0] & 0xFF) == 0x89 && header[1] == 'P' && header[2] == 'N' && header[3] == 'G'
                    && (header[4] & 0xFF) == 0x0D && (header[5] & 0xFF) == 0x0A
                    && (header[6] & 0xFF) == 0x1A && (header[7] & 0xFF) == 0x0A;
            case "webp" -> read >= 12 && matches(header, 0, "RIFF") && matches(header, 8, "WEBP");
            default -> false;
        };
        if (!valid) {
            throw new IllegalArgumentException(errorMessage);
        }
    }

    private boolean matches(byte[] data, int offset, String text) {
        byte[] expected = text.getBytes(StandardCharsets.US_ASCII);
        if (data.length < offset + expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (data[offset + i] != expected[i]) {
                return false;
            }
        }
        return true;
    }

    private String extensionOf(String filename) {
        int index = filename == null ? -1 : filename.lastIndexOf('.');
        return index < 0 ? "" : filename.substring(index + 1).toLowerCase(Locale.ROOT);
    }
}
