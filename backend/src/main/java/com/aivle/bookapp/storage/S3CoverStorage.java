package com.aivle.bookapp.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.ResponseTransformer;
import software.amazon.awssdk.services.s3.S3Client;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.model.*;

import java.io.IOException;
import java.util.Optional;


/**
 * S3 에 표지를 저장하는 구현
 *
 * app.covers.storage=s3 인 경우에만 활성화됩니다.
 */
@Component
@Slf4j
@ConditionalOnProperty(name = "app.covers.storage", havingValue = "s3")
public class S3CoverStorage implements CoverStorage {

    private final S3Client s3Client;
    private final String bucket;

    public S3CoverStorage(@Value("${app.covers.bucket}") String bucket){

        if (bucket == null || bucket.isBlank()) {
            throw new IllegalStateException("app.covers.storage=s3 이면 COVER_BUCKET 이 필요합니다");
        }

        try{
            // 리전, 자격 증명은 환경 변수 또는 EC2 인스턴스 역할에서 자동으로 찾음
            this.s3Client = S3Client.create();
        } catch (Exception e) {
            throw new IllegalStateException("S3 클라이언트 초기화 실패: " + e.getMessage(), e);
        }

        this.bucket = bucket;
        log.info("표지 S3 버킷: {}", this.bucket);
    }

    @Override
    public void save(String uuid, byte[] pngBytes, byte[] webpBytes) {

        String coversKeyPrefix = "covers/" + uuid + "/";

        try {
            // png 파일 업로드
            s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(coversKeyPrefix + "original.png")
                            .contentType("image/png")
                            .cacheControl("public, max-age=31536000, immutable")
                            // 1년 불변 캐시 (완성된 표지는 바뀌지 않으니 캐시기간을 굉장히 길게 잡습니다.
                            // update 될 때에도 uuid가 바뀌므로 캐시가 꼬일 일은 없습니다.)
                            .build(),
                    RequestBody.fromBytes(pngBytes));

            // webp 파일 업로드
            s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(coversKeyPrefix + "thumbnail.webp")
                            .contentType("image/webp")
                            .cacheControl("public, max-age=31536000, immutable")
                            .build(),
                    RequestBody.fromBytes(webpBytes));
        } catch (RuntimeException e){
            try {
                // 업로드가 제대로 되지 않은 경우, 이미 업로드된 파일 존재시 삭제
                delete(uuid);
            } catch (RuntimeException cleanupException) {
                // 이것도 실패시 예외에 추가
                e.addSuppressed(cleanupException);
            }

            throw e;
        }

    }

    @Override
    public void delete(String uuid) {

        String coversKeyPrefix = "covers/" + uuid + "/";

        // S3 객체 삭제
        s3Client.deleteObject(
                DeleteObjectRequest.builder()
                        .bucket(bucket)
                        .key(coversKeyPrefix + "original.png")
                        .build()
        );

        s3Client.deleteObject(
                DeleteObjectRequest.builder()
                        .bucket(bucket)
                        .key(coversKeyPrefix + "thumbnail.webp")
                        .build()
        );
    }


    @Override
    public Optional<byte[]> load(String uuid, String filename) throws IOException {

        if (!filename.equals("original.png") && !filename.equals("thumbnail.webp")) {
            throw new IllegalArgumentException("허용되지 않는 표지 이미지 파일 이름입니다.");
        }

        String coversKeyPrefix = "covers/" + uuid + "/";
        String key = coversKeyPrefix + filename;

        try {
            byte[] responseBytes = s3Client.getObject(
                    GetObjectRequest.builder()
                            .bucket(bucket)
                            .key(key)
                            .build(),
                    ResponseTransformer.toBytes()
            ).asByteArray();

            return Optional.of(responseBytes);
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (RuntimeException e) {
            throw new IOException("S3에서 객체를 로드하는 중 오류 발생: " + e.getMessage(), e);
        }
    }
}
