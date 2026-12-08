package com.ttak.product.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** 파일 앞부분으로 형식을 판단하는지 (S-03 2, 3번). 진짜 이미지 대신 "앞부분만 진짜인" 바이트를 쓴다 */
public class ImageTypeTest {

    /** 다른 테스트에서도 쓰려고 public static으로 둔다 */
    public static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F'};
    public static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};
    public static final byte[] WEBP = {'R', 'I', 'F', 'F', 0x24, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};
    public static final byte[] SVG =
            "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8);
    public static final byte[] GIF = {'G', 'I', 'F', '8', '9', 'a', 1, 0, 1, 0};
    public static final byte[] HTML = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);

    @Test
    @DisplayName("[S-03] JPEG, PNG, WebP는 앞부분으로 알아낸다")
    void detectsAllowedTypes() {
        assertThat(ImageType.detect(JPEG)).contains(ImageType.JPEG);
        assertThat(ImageType.detect(PNG)).contains(ImageType.PNG);
        assertThat(ImageType.detect(WEBP)).contains(ImageType.WEBP);
    }

    @Test
    @DisplayName("[S-03 3번] SVG, GIF, HTML은 허용 형식이 아니다")
    void rejectsDangerousTypes() {
        assertThat(ImageType.detect(SVG)).isEmpty();
        assertThat(ImageType.detect(GIF)).isEmpty();
        assertThat(ImageType.detect(HTML)).isEmpty();
    }

    @Test
    @DisplayName("[S-03] 빈 파일, 서명보다 짧은 파일, RIFF지만 WebP가 아닌 파일(WAV)은 거부")
    void rejectsShortOrSimilarFiles() {
        assertThat(ImageType.detect(new byte[0])).isEmpty();
        assertThat(ImageType.detect(new byte[]{(byte) 0xFF, (byte) 0xD8})).isEmpty();
        byte[] wav = {'R', 'I', 'F', 'F', 0x24, 0, 0, 0, 'W', 'A', 'V', 'E'};
        assertThat(ImageType.detect(wav)).isEmpty();
    }
}