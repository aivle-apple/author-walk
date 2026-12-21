package com.aivle.bookapp.utils.image;

import com.aivle.bookapp.storage.LocalCoverStorage;
import com.aivle.bookapp.exception.InvalidCoverImageException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CoverUtilTest {

    @TempDir
    Path tempDir;

    private CoverUtil coverUtil;

    @BeforeEach
    void setUp() {
        coverUtil = new CoverUtil(new LocalCoverStorage(tempDir));
    }

    private String createDataUrl(int width, int height)
            throws IOException {

        BufferedImage image = new BufferedImage(
                width, height, BufferedImage.TYPE_INT_RGB
        );

        ByteArrayOutputStream output = new ByteArrayOutputStream();

        ImageIO.write(image, "png", output);

        return "data:image/png;base64,"
                + Base64.getEncoder().encodeToString(output.toByteArray());
    }

    @Test
    void saveCoverTest() throws IOException {

        String dataUrl = createDataUrl(1024, 1536);

        CoverUtil.CoverPaths paths = coverUtil.saveCover(dataUrl);

        // 반환 경로 검증
        assertThat(paths.coverImageUrl())
                .startsWith("/covers/")
                .endsWith("/original.png");

        assertThat(paths.coverThumbnailUrl())
                .startsWith("/covers/")
                .endsWith("/thumbnail.webp");

        // 실제 파일 경로
        Path originalPath = tempDir.resolve(
                paths.coverImageUrl().substring("/covers/".length())
        );

        Path thumbnailPath = tempDir.resolve(
                paths.coverThumbnailUrl().substring("/covers/".length())
        );

        // 파일 생성 여부 확인
        assertThat(Files.exists(originalPath)).isTrue();
        assertThat(Files.exists(thumbnailPath)).isTrue();

        // 동일한 UUID 폴더인지 확인
        assertThat(originalPath.getParent())
                .isEqualTo(thumbnailPath.getParent());

        // 저장된 이미지 읽기
        BufferedImage original = ImageIO.read(originalPath.toFile());
        BufferedImage thumbnail = ImageIO.read(thumbnailPath.toFile());

        assertThat(original).isNotNull();
        assertThat(thumbnail).isNotNull();

        // 원본 크기 유지 확인
        assertThat(original.getWidth()).isEqualTo(1024);
        assertThat(original.getHeight()).isEqualTo(1536);

        // 썸네일 크기 및 비율 확인
        assertThat(thumbnail.getWidth()).isEqualTo(320);
        assertThat(thumbnail.getHeight()).isEqualTo(480);
    }

    @Test
    void smallImageTest() throws IOException {

        String dataUrl = createDataUrl(200, 300);

        CoverUtil.CoverPaths paths = coverUtil.saveCover(dataUrl);

        Path thumbnailPath = tempDir.resolve(
                paths.coverThumbnailUrl().substring("/covers/".length())
        );

        BufferedImage thumbnail = ImageIO.read(thumbnailPath.toFile());

        assertThat(thumbnail).isNotNull();
        assertThat(thumbnail.getWidth()).isEqualTo(200);
        assertThat(thumbnail.getHeight()).isEqualTo(300);
    }

    @Test
    void invalidDataUrlTest() {

        assertThatThrownBy(() -> coverUtil.saveCover(null))
                .isInstanceOf(InvalidCoverImageException.class);

        assertThatThrownBy(() -> coverUtil.saveCover(""))
                .isInstanceOf(InvalidCoverImageException.class);

        assertThatThrownBy(() -> coverUtil.saveCover("invalid"))
                .isInstanceOf(InvalidCoverImageException.class);

        assertThatThrownBy(() -> coverUtil.saveCover(
                "data:image/png;base64,abcde"))
                .isInstanceOf(InvalidCoverImageException.class);
    }

    @Test
    void mimeTypeMismatchTest() throws IOException {

        String dataUrl = createDataUrl(320, 480);

        String invalidDataUrl = dataUrl.replace(
                "data:image/png",
                "data:image/jpeg"
        );

        assertThatThrownBy(() -> coverUtil.saveCover(invalidDataUrl))
                .isInstanceOf(InvalidCoverImageException.class)
                .hasMessageContaining("일치하지 않습니다");
    }

    @Test
    void imageSizeLimitTest() {

        byte[] imageBytes = new byte[7 * 1024 * 1024 + 1];

        String dataUrl = "data:image/png;base64,"
                + Base64.getEncoder().encodeToString(imageBytes);

        assertThatThrownBy(() -> coverUtil.saveCover(dataUrl))
                .isInstanceOf(InvalidCoverImageException.class)
                .hasMessageContaining("7 MiB");
    }

    @Test
    void imagePixelLimitTest() throws IOException {

        String dataUrl = createDataUrl(4097, 4096);

        assertThatThrownBy(() -> coverUtil.saveCover(dataUrl))
                .isInstanceOf(InvalidCoverImageException.class)
                .hasMessageContaining("픽셀");
    }

    @Test
    void deleteCoverTest() throws IOException {

        String dataUrl = createDataUrl(320, 480);

        CoverUtil.CoverPaths paths = coverUtil.saveCover(dataUrl);

        Path originalPath = tempDir.resolve(
                paths.coverImageUrl().substring("/covers/".length())
        );

        Path thumbnailPath = tempDir.resolve(
                paths.coverThumbnailUrl().substring("/covers/".length())
        );

        Path directory = originalPath.getParent();

        // 삭제 전 파일 존재 확인
        assertThat(Files.exists(originalPath)).isTrue();
        assertThat(Files.exists(thumbnailPath)).isTrue();

        // 표지 삭제
        coverUtil.deleteCover(paths.coverImageUrl());

        // 삭제 후 파일 및 폴더 확인
        assertThat(Files.exists(originalPath)).isFalse();
        assertThat(Files.exists(thumbnailPath)).isFalse();
        assertThat(Files.exists(directory)).isFalse();

        // 최상위 저장 폴더는 유지
        assertThat(Files.exists(tempDir)).isTrue();
    }
}