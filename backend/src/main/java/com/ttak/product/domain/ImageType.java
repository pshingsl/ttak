package com.ttak.product.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * 허용하는 이미지 형식과, 파일 앞부분으로 형식을 알아내는 방법 (S-03 2, 3번).
 *
 * [매직 바이트]
 * 대부분의 파일 형식은 맨 앞 몇 바이트가 정해져 있다. 이걸 "매직 바이트"(파일 서명)라고 한다.
 *   JPEG: FF D8 FF
 *   PNG:  89 50 4E 47 0D 0A 1A 0A   (‰PNG + 줄바꿈 문자들)
 *   WebP: "RIFF" + (4바이트 크기) + "WEBP"
 * 확장자(.jpg)나 요청의 Content-Type은 보내는 사람이 마음대로 바꿀 수 있다.
 * evil.svg를 photo.jpg로 이름만 바꿔 보내도, 앞부분이 "<svg"라서 여기서 걸린다.
 *
 * [SVG·GIF·HTML을 따로 막지 않는 이유]
 * 허용 목록 방식이라 세 가지 외에는 모두 거부된다. 금지 목록을 만들면 빠뜨린 형식이 통과한다.
 *
 * 도메인 객체라 Spring을 모른다.
 */
public enum ImageType {

    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    WEBP("image/webp", "webp");

    private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_SIGNATURE =
            {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] RIFF = {'R', 'I', 'F', 'F'};
    private static final byte[] WEBP_MARK = {'W', 'E', 'B', 'P'};

    /** DB(product_image.content_type)와 응답 Content-Type에 쓰는 값 */
    private final String contentType;
    /** 저장 파일 이름의 확장자. 판단한 형식에서만 만든다 (사용자가 보낸 확장자를 쓰지 않음) */
    private final String extension;

    ImageType(String contentType, String extension) {
        this.contentType = contentType;
        this.extension = extension;
    }

    public String contentType() {
        return contentType;
    }

    public String extension() {
        return extension;
    }

    /**
     * 파일 내용의 앞부분으로 형식을 판단한다.
     * @return 허용 형식이면 그 형식, 아니면 빈 값 (SVG, GIF, HTML, 빈 파일, 깨진 파일 모두)
     */
    public static Optional<ImageType> detect(byte[] content) {
        if (content == null) {
            return Optional.empty();
        }
        if (startsWith(content, 0, JPEG_SIGNATURE)) {
            return Optional.of(JPEG);
        }
        if (startsWith(content, 0, PNG_SIGNATURE)) {
            return Optional.of(PNG);
        }
        // WebP: 0~3번째 "RIFF", 4~7번째는 파일 크기(아무 값), 8~11번째 "WEBP"
        if (startsWith(content, 0, RIFF) && startsWith(content, 8, WEBP_MARK)) {
            return Optional.of(WEBP);
        }
        return Optional.empty();
    }

    /** DB에 저장된 content_type 문자열을 다시 형식으로 (응답할 때) */
    public static Optional<ImageType> fromContentType(String contentType) {
        return Arrays.stream(values()).filter(t -> t.contentType.equals(contentType)).findFirst();
    }

    private static boolean startsWith(byte[] content, int offset, byte[] signature) {
        if (content.length < offset + signature.length) {
            return false;   // 서명보다 짧은 파일
        }
        for (int i = 0; i < signature.length; i++) {
            if (content[offset + i] != signature[i]) {
                return false;
            }
        }
        return true;
    }
}