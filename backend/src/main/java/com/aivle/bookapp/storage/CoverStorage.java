package com.aivle.bookapp.storage;

import java.io.IOException;
import java.util.Optional;

/**
 * 표지 이미지를 저장하는 인터페이스
 *
 * 로컬 혹은 S3 등 다양한 저장소에 저장할 수 있도록 인터페이스를 정의
 */
public interface CoverStorage {

    /**
     * 표지 이미지를 저장하는 메서드
     * @param uuid 저장할 표지 이미지의 UUID
     * @param pngBytes PNG 형식의 이미지 바이트 배열
     * @param webpBytes WebP 형식의 이미지 바이트 배열
     * @throws IOException 저장 중 오류가 발생하면 IOException 발생
     */
    public void save(String uuid, byte[] pngBytes, byte[] webpBytes) throws IOException;

    /**
     * 표지 이미지를 삭제하는 메서드
     * @param uuid 삭제할 표지 이미지의 UUID
     * @throws IOException 삭제 중 오류가 발생하면 IOException 발생
     */
    public void delete(String uuid) throws IOException;

    /**
     * 표지 이미지를 로드하는 메서드
     * @param uuid 로드할 표지 이미지의 UUID
     * @param filename 로드할 이미지 파일 이름 (original.png 또는 thumbnail.webp)
     * @return 이미지 바이트 배열(또는 존재하지 않으면 Optional.empty())
     */
    public Optional<byte[]> load(String uuid, String filename) throws IOException;

}
