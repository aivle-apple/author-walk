package com.aivle.bookapp.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * 서버 디스크 (app.covers.dir) 에 표지를 저장하는 구현
 *
 * app.covers.storage=local 인 경우에만 활성화됩니다.
 *
 * {uuid}/original.png, {uuid}/thumbnail.webp 구조로 저장하고,
 * WebConfig 의 /covers/** 리소스 핸들러가 같은 폴더를 서빙합니다.
 */
@Component
@Slf4j
@ConditionalOnProperty(name = "app.covers.storage", havingValue = "local", matchIfMissing = true)
public class LocalCoverStorage implements CoverStorage {

    private static final String ORIGINAL_FILE = "original.png";
    private static final String THUMBNAIL_FILE = "thumbnail.webp";

    private final Path coversDir;

    public LocalCoverStorage(@Value("${app.covers.dir}") Path coversDir) {
        this.coversDir = coversDir.toAbsolutePath().normalize();

        log.info("표지 폴더: {}", this.coversDir);
    }

    @Override
    public void save(String uuid, byte[] pngBytes, byte[] webpBytes) throws IOException {
        Path directory = resolveDirectory(uuid);

        try {
            Files.createDirectories(directory);
            Files.write(directory.resolve(ORIGINAL_FILE), pngBytes);
            Files.write(directory.resolve(THUMBNAIL_FILE), webpBytes);
        } catch (IOException | RuntimeException e) {
            // 일부만 저장된 경우 남은 파일 정리
            try {
                deleteFiles(directory);
            } catch (IOException cleanupException) {
                e.addSuppressed(cleanupException);
            }
            throw e;
        }
    }

    @Override
    public void delete(String uuid) throws IOException {
        deleteFiles(resolveDirectory(uuid));
    }

    @Override
    public Optional<byte[]> load(String uuid, String filename) throws IOException {

        if (!filename.equals(ORIGINAL_FILE) && !filename.equals(THUMBNAIL_FILE)) {
            throw new IllegalArgumentException("허용되지 않는 표지 이미지 파일 이름입니다.");
        }

        Path filePath = resolveDirectory(uuid).resolve(filename);

        // 파일이 존재하지 않으면 Optional.empty() 반환
        if (!Files.exists(filePath)) {
            return Optional.empty();
        }

        return Optional.of(Files.readAllBytes(filePath));
    }


    // uuid 폴더 경로 계산, 저장 폴더 밖을 가리키면 거부
    private Path resolveDirectory(String uuid) {
        Path directory = coversDir.resolve(uuid).normalize();

        if (!directory.startsWith(coversDir) || directory.equals(coversDir)) {
            throw new IllegalArgumentException("허용되지 않는 표지 이미지 경로입니다.");
        }
        return directory;
    }

    private void deleteFiles(Path directory) throws IOException {
        Files.deleteIfExists(directory.resolve(THUMBNAIL_FILE));
        Files.deleteIfExists(directory.resolve(ORIGINAL_FILE));
        Files.deleteIfExists(directory);
    }
}
