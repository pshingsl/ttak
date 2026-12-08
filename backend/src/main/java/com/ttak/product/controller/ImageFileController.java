package com.ttak.product.controller;

import com.ttak.product.domain.ImageType;
import com.ttak.product.mapper.ProductImageMapper;
import com.ttak.product.storage.ImageStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Duration;

/**
 * 이미지 내려주기 (S-03 5번, 8-2 결정 (가): 앱이 직접 내려줌). 공개 API (SecurityConfig PUBLIC_GET).
 *
 * [주소 모양을 정규식으로 못 박는 이유] (S-03 4번)
 * {fileName:정규식}: 주소의 이 부분이 정규식에 맞을 때만 이 메서드로 온다. 안 맞으면 Spring이 404.
 * 그래서 "../", 한글, 다른 확장자가 들어간 주소는 이 코드에 오지도 않는다.
 *
 * [Content-Type을 DB에서 읽는 이유] (S-03 5번)
 * 업로드 때 파일 앞부분으로 판단해 저장한 형식으로 고정한다. 확장자나 파일 내용에서 다시 추측하지 않는다.
 * DB에 없는 파일(DB 저장 실패 후 남은 파일, 데모 초기화로 지운 행)은 내려주지 않는다.
 */
@RestController
@RequiredArgsConstructor
public class ImageFileController {

    /** 파일 이름: UUID(36자) + . + 허용 확장자 */
    private static final String FILE_NAME = "{fileName:[0-9a-f\\-]{36}\\.(?:jpg|png|webp)}";

    private final ImageStorage imageStorage;
    private final ProductImageMapper productImageMapper;

    @GetMapping("/images/products/{year:\\d{4}}/{month:\\d{2}}/" + FILE_NAME)
    public ResponseEntity<Resource> image(@PathVariable String year, @PathVariable String month,
                                          @PathVariable String fileName) throws NoResourceFoundException {
        String storageKey = "products/" + year + "/" + month + "/" + fileName;

        // DB에 있는 이미지만. 형식도 DB 값을 쓴다
        ImageType type = productImageMapper.findContentTypeByStorageKey(storageKey)
                .flatMap(ImageType::fromContentType)
                .orElseThrow(() -> notFound(storageKey));
        Resource file = imageStorage.load(storageKey).orElseThrow(() -> notFound(storageKey));

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(type.contentType()))
                // 브라우저가 내용을 보고 형식을 "추측"하지 않게 (이미지를 HTML로 해석해 스크립트를 실행하는 것 방지)
                .header("X-Content-Type-Options", "nosniff")
                // 혹시 문서로 열리더라도 스크립트·외부 자원을 아무것도 불러오지 못하게 (두 번째 방어선)
                .header("Content-Security-Policy", "default-src 'none'")
                // 파일 이름이 UUID라 같은 주소의 내용은 절대 바뀌지 않는다. 브라우저가 1년간 다시 받지 않게
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .body(file);
    }

    /** 다른 "없는 주소"와 같은 404 응답이 되게, Spring이 쓰는 예외를 그대로 쓴다 (GlobalExceptionHandler.handleNotFound) */
    private static NoResourceFoundException notFound(String storageKey) {
        return new NoResourceFoundException(org.springframework.http.HttpMethod.GET, "/images/" + storageKey, null);
    }
}