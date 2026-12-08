package com.ttak.product.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * 상품 이미지 설정 (S-03, application.yml ttak.image).
 *
 * DataSize: "5MB" 같은 글자를 바이트 수로 바꿔 주는 Spring 타입. 숫자(5242880)를 직접 쓰는 것보다 읽기 쉽다.
 *
 * @param storageDir 이미지 파일을 저장하는 폴더
 * @param maxSize    한 파일의 최대 크기 (S-03 1번)
 * @param urlPrefix  화면에 보내는 주소의 앞부분. "/images/" + 저장 경로 = 이미지 주소
 */
@ConfigurationProperties(prefix = "ttak.image")
public record ImageProperties(String storageDir, DataSize maxSize, String urlPrefix) {

    public ImageProperties {
        if (storageDir == null || storageDir.isBlank()) {
            throw new IllegalArgumentException("ttak.image.storage-dir(환경변수 IMAGE_STORAGE_DIR)이 비어 있습니다");
        }
        if (maxSize == null || maxSize.toBytes() <= 0) {
            throw new IllegalArgumentException("ttak.image.max-size는 0보다 커야 합니다");
        }
        if (urlPrefix == null || !urlPrefix.endsWith("/")) {
            throw new IllegalArgumentException("ttak.image.url-prefix는 /로 끝나야 합니다");
        }
    }

    /** 저장 경로를 화면용 주소로 바꾼다. 예: products/2026/12/abc.jpg → /images/products/2026/12/abc.jpg */
    public String urlOf(String storageKey) {
        return urlPrefix + storageKey;
    }
}