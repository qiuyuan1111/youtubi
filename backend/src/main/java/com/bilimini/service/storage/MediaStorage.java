package com.bilimini.service.storage;

import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;

/**
 * 媒体存储抽象。当前只有本地目录实现，后续可替换为对象存储。
 */
public interface MediaStorage {
    String store(MultipartFile file, String folder, String extension);

    Path resolve(String url);

    Path allocate(String folder, String extension);

    String urlOf(Path path);

    void delete(String url);
}
