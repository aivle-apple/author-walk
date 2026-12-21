package com.aivle.bookapp.utils.image;

import com.aivle.bookapp.exception.InvalidCoverImageException;
import com.aivle.bookapp.storage.CoverStorage;
import org.springframework.stereotype.Component;

import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Iterator;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class CoverUtil {

    // 변환된 표지 파일을 실제로 저장, 삭제하는 저장소 (로컬 디스크, S3 등)
    private final CoverStorage coverStorage;

    private static final int MAX_IMAGE_BYTES = 7 * 1024 * 1024;
    private static final long MAX_PIXELS = 4096L * 4096;
    private static final int THUMBNAIL_WIDTH = 320;
    private static final float THUMBNAIL_QUALITY = 0.8f;

    private static final Pattern DATA_URL_PATTERN =
            Pattern.compile("^data:image/(png|jpeg|webp);base64,([A-Za-z0-9+/=]+)$");

    private static final Pattern COVER_PATH_PATTERN =
            Pattern.compile(
                    "^/covers/([0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12})/original\\.png$"
            );

    public record CoverPaths(
            String coverImageUrl,
            String coverThumbnailUrl
    ) {}

    public CoverUtil(CoverStorage coverStorage) {
        this.coverStorage = coverStorage;
    }

    private byte[] decodeDataUrl(String dataUrl) {

        if (dataUrl == null || dataUrl.isBlank()) {
            throw new InvalidCoverImageException("표지 이미지가 비어 있습니다.");
        }

        // 디코딩 전 Base64 최대 길이 검증
        long maxEncodedLength = 4L * ((MAX_IMAGE_BYTES + 2L) / 3);

        if (dataUrl.length() > maxEncodedLength + 23) {
            throw new InvalidCoverImageException("표지 이미지 용량은 7 MiB 이하여야 합니다.");
        }

        // Data URL 형식 검증
        Matcher matcher = DATA_URL_PATTERN.matcher(dataUrl);

        if (!matcher.matches()) {
            throw new InvalidCoverImageException("지원하지 않는 표지 이미지 형식입니다.");
        }

        // Base64 디코딩
        byte[] imageBytes;

        try {
            imageBytes = Base64.getDecoder().decode(matcher.group(2));
        } catch (IllegalArgumentException e) {
            throw new InvalidCoverImageException("잘못된 Base64 이미지 데이터입니다.");
        }

        // 디코딩 후 실제 용량 검증
        if (imageBytes.length > MAX_IMAGE_BYTES) {
            throw new InvalidCoverImageException("표지 이미지 용량은 7 MiB 이하여야 합니다.");
        }

        return imageBytes;
    }

    private BufferedImage readImage(byte[] imageBytes, String mimeType) {

        try (ImageInputStream input = ImageIO.createImageInputStream(
                new ByteArrayInputStream(imageBytes))) {

            if (input == null) {
                throw new InvalidCoverImageException("이미지를 읽을 수 없습니다.");
            }

            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);

            if (!readers.hasNext()) {
                throw new InvalidCoverImageException("유효하지 않은 이미지입니다.");
            }

            ImageReader reader = readers.next();

            try {
                reader.setInput(input);

                // 실제 이미지 형식 검증
                String format = reader.getFormatName();

                if (!format.equalsIgnoreCase("png")
                        && !format.equalsIgnoreCase("jpeg")
                        && !format.equalsIgnoreCase("webp")) {
                    throw new InvalidCoverImageException(
                            "지원하지 않는 이미지 형식입니다.");
                }

                // Data URL에 선언된 형식과 실제 이미지 형식 비교
                if (!format.equalsIgnoreCase(mimeType)) {
                    throw new InvalidCoverImageException(
                            "선언된 이미지 형식과 실제 이미지 형식이 일치하지 않습니다."
                    );
                }

                // 이미지 크기 확인
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);

                // 최대 픽셀 수 검증
                if (width <= 0 || height <= 0
                        || (long) width * height > MAX_PIXELS) {
                    throw new InvalidCoverImageException(
                            "허용된 이미지 픽셀 수를 초과했습니다.");
                }

                // 검증 완료 후 이미지 읽기
                return reader.read(0);

            } finally {
                reader.dispose();
            }

        } catch (IOException e) {
            throw new InvalidCoverImageException(
                    "이미지를 읽을 수 없습니다.", e);
        }
    }

    private BufferedImage createThumbnail(BufferedImage original) {

        int originalWidth = original.getWidth();
        int originalHeight = original.getHeight();

        // 최대 너비 320px, 작은 이미지는 확대하지 않음
        int width = Math.min(originalWidth, THUMBNAIL_WIDTH);

        // 원본 이미지 비율 유지
        int height = Math.max(1, (int) Math.round(
                (double) originalHeight * width / originalWidth
        ));

        // 썸네일 이미지 생성
        BufferedImage thumbnail = new BufferedImage(
                width, height, BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D graphics = thumbnail.createGraphics();

        try {
            // 이미지 축소 품질 설정
            graphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC
            );

            graphics.drawImage(
                    original, 0, 0, width, height, null
            );

        } finally {
            graphics.dispose();
        }

        return thumbnail;
    }

    // 원본을 PNG 바이트로 변환
    private byte[] encodeOriginal(BufferedImage original) throws IOException {

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();

        boolean encoded = ImageIO.write(original, "png", buffer);

        if (!encoded) {
            throw new IOException("원본 표지 이미지 변환에 실패했습니다.");
        }
        return buffer.toByteArray();
    }

    // 썸네일을 WebP 바이트로 변환
    private byte[] encodeThumbnail(BufferedImage thumbnail) throws IOException {

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();

        // WebP 이미지 Writer 가져오기
        Iterator<ImageWriter> writers =
                ImageIO.getImageWritersByFormatName("webp");

        if (!writers.hasNext()) {
            throw new IOException("WebP 인코더를 찾을 수 없습니다.");
        }

        ImageWriter writer = writers.next();

        try (ImageOutputStream output =
                     ImageIO.createImageOutputStream(buffer)) {

            if (output == null) {
                throw new IOException("썸네일 출력 스트림 생성에 실패했습니다.");
            }

            writer.setOutput(output);

            // 압축 옵션 설정
            ImageWriteParam param = writer.getDefaultWriteParam();

            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionType("Lossy");
            param.setCompressionQuality(THUMBNAIL_QUALITY);

            // WebP 이미지 저장
            writer.write(
                    null,
                    new IIOImage(thumbnail, null, null),
                    param
            );

        } finally {
            writer.dispose();
        }
        // try 를 벗어나며 출력 스트림이 닫혀야 버퍼에 모두 기록됨
        return buffer.toByteArray();
    }

    public CoverPaths saveCover(String dataUrl) {

        // Data URL 디코딩 및 이미지 검증
        byte[] imageBytes = decodeDataUrl(dataUrl);

        // Data URL에 선언된 이미지 형식 추출
        String mimeType = dataUrl.substring(
                "data:image/".length(),
                dataUrl.indexOf(';')
        );

        BufferedImage original = readImage(imageBytes, mimeType);

        // 썸네일 생성
        BufferedImage thumbnail = createThumbnail(original);

        // UUID 기반 저장 키 생성
        String uuid = UUID.randomUUID().toString();

        try {
            // PNG, WebP 로 변환한 뒤 저장소에 저장 (실패 시 정리는 저장소가 담당)
            coverStorage.save(uuid, encodeOriginal(original), encodeThumbnail(thumbnail));

            // DB에 저장할 URL 경로 반환
            return new CoverPaths(
                    "/covers/" + uuid + "/original.png",
                    "/covers/" + uuid + "/thumbnail.webp"
            );

        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException(
                    "표지 이미지 저장에 실패했습니다.", e
            );
        }
    }

    public void deleteCover(String coverImageUrl) {

        // 표지가 없는 경우 삭제하지 않음
        if (coverImageUrl == null || coverImageUrl.isBlank()) {
            return;
        }

        // 표지 경로 검증
        Matcher matcher = COVER_PATH_PATTERN.matcher(coverImageUrl);

        if (!matcher.matches()) {
            throw new IllegalArgumentException(
                    "잘못된 표지 이미지 경로입니다."
            );
        }

        // UUID 추출 (패턴이 UUID 형식만 허용하므로 경로 조작 불가)
        String uuid = matcher.group(1);

        try {
            coverStorage.delete(uuid);

        } catch (IOException e) {
            throw new IllegalStateException(
                    "표지 이미지 삭제에 실패했습니다.", e
            );
        }
    }

    public void validateCover(String dataUrl) {
        byte[] imageBytes = decodeDataUrl(dataUrl);

        String mimeType = dataUrl.substring(
                "data:image/".length(),
                dataUrl.indexOf(';')
        );

        readImage(imageBytes, mimeType);
    }
}