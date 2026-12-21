package com.aivle.bookapp.controller;


import com.aivle.bookapp.storage.CoverStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.MediaType;

import java.util.concurrent.TimeUnit;
import java.io.IOException;
import java.util.Optional;

@RestController
@RequestMapping("/covers")
@RequiredArgsConstructor
public class CoverController {

    // 표지 주소 : /covers/{uuid v4}/original.png 또는 thumbnail.webp 만 허용
    // 향후 다른 경로 및 다른 파일 허용이 필요할 경우 이 곳을 수정해야 합니다.
    private static final String COVER_PATTERN =
            "/{uuid:[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}}"
                    + "/{file:original\\.png|thumbnail\\.webp}";

    private static final MediaType IMAGE_WEBP = MediaType.parseMediaType("image/webp");

    //  CoverStorage를 주입받아 표지 이미지를 로드하는 Storage 구현체
    //  LocalCoverStorage 또는 S3CoverStorage
    private final CoverStorage coverStorage;

    // GET /covers/{uuid}/{file} 요청을 처리하여 표지 이미지를 반환
    @GetMapping(COVER_PATTERN)
    public ResponseEntity<byte[]> getCoverImage(@PathVariable String uuid, @PathVariable String file) throws IOException {

        // coverStorage.load(uuid, file) 메서드를 호출하여 표지 이미지를 로드하고
        // ResponseEntity를 반환합니다. 표지 이미지가 존재하지 않으면 404 Not Found를 반환합니다.
        return coverStorage.load(uuid, file)
                .map(bytes -> ResponseEntity.ok()
                        .contentType(file.equals("original.png") ? MediaType.IMAGE_PNG : IMAGE_WEBP) // 파일 확장자에 따라 Content-Type 설정
                        .cacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic().immutable()) // 캐시 설정
                        .body(bytes))

                .orElseGet(() -> ResponseEntity.notFound().build());

    }

}
