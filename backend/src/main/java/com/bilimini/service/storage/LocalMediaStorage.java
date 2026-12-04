package com.bilimini.service.storage;

import com.bilimini.config.StorageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Component
public class LocalMediaStorage implements MediaStorage {
    private static final Logger log = LoggerFactory.getLogger(LocalMediaStorage.class);

    private final Path root;

    public LocalMediaStorage(@Value("${app.upload-dir}") String uploadDir) {
        this.root = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    @Override
    public String store(MultipartFile file, String folder, String extension) {
        Path target = allocate(folder, extension);
        try (InputStream input = file.getInputStream()) {
            Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            throw new StorageException("文件保存失败", exception);
        }
        return urlOf(target);
    }

    @Override
    public Path resolve(String url) {
        if (url == null || !url.startsWith("/uploads/")) {
            return null;
        }
        Path target = root.resolve(url.substring("/uploads/".length())).normalize();
        return target.startsWith(root) ? target : null;
    }

    @Override
    public Path allocate(String folder, String extension) {
        try {
            Path directory = root.resolve(folder).normalize();
            if (!directory.startsWith(root)) {
                throw new IllegalArgumentException("文件路径不合法");
            }
            Files.createDirectories(directory);
            return directory.resolve(UUID.randomUUID() + "." + extension).normalize();
        } catch (IOException exception) {
            throw new StorageException("文件目录创建失败", exception);
        }
    }

    @Override
    public String urlOf(Path path) {
        String relative = root.relativize(path.toAbsolutePath().normalize()).toString().replace('\\', '/');
        return "/uploads/" + relative;
    }

    @Override
    public void delete(String url) {
        Path target = resolve(url);
        if (target == null) {
            return;
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException exception) {
            log.warn("删除文件失败: {}", target, exception);
        }
    }
}