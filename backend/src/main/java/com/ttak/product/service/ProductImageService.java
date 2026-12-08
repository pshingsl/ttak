package com.ttak.product.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.product.domain.ImageType;
import com.ttak.product.domain.ProductImage;
import com.ttak.product.dto.ProductImageUploadResponse;
import com.ttak.product.mapper.ProductImageMapper;
import com.ttak.product.storage.ImageProperties;
import com.ttak.product.storage.ImageStorage;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * 상품 이미지 업로드 (FR-PRD-01, api.md 4.5-1, S-03, E-04).
 *
 * [검증 순서]
 *   1. 크기 (S-03 1번): Spring multipart 설정이 먼저 막지만, 설정이 바뀌거나 빠져도 여기서 한 번 더
 *   2. 형식 (S-03 2, 3번): 파일 앞부분으로만 판단. 파일 이름·확장자·요청 Content-Type은 보지 않는다
 *   3. 경로 (S-03 4번): 서버가 만든 무작위 값만. 사용자가 보낸 파일 이름은 어디에도 쓰지 않는다
 *
 * [파일 먼저, DB 나중]
 * DB에 먼저 넣고 파일 저장이 실패하면, "DB에는 있는데 파일이 없는" 이미지가 상품에 붙어 깨진 그림이 보인다.
 * 파일을 먼저 저장하고 DB가 실패하면, 방금 저장한 파일을 지운다. 지우기도 실패하면 "DB에 없는 파일"이 남는데,
 * 화면 어디에도 나오지 않고 P3 정리 배치가 지운다.
 *
 * [@Transactional이 없는 이유]
 * DB 작업이 INSERT 한 번뿐이라 트랜잭션으로 묶을 다른 작업이 없다. 파일 저장은 트랜잭션으로 되돌릴 수 없다.
 */
@Service
@RequiredArgsConstructor
public class ProductImageService {

    private static final Logger log = LoggerFactory.getLogger(ProductImageService.class);

    /** 저장 경로의 연/월 폴더. 한 폴더에 파일이 너무 많이 쌓이지 않게 나눈다 */
    private static final DateTimeFormatter YEAR_MONTH = DateTimeFormatter.ofPattern("yyyy/MM");

    private final ImageStorage imageStorage;
    private final ProductImageMapper productImageMapper;
    private final ImageProperties imageProperties;
    private final Clock clock;

    /**
     * @param sellerId 인터셉터가 확인한 승인된 판매자 (@CurrentSeller)
     */
    public ProductImageUploadResponse upload(long sellerId, MultipartFile file) {
        byte[] content = readContent(file);

        if (content.length > imageProperties.maxSize().toBytes()) {
            throw new BusinessException(ErrorCode.IMAGE_TOO_LARGE, "sellerId=" + sellerId + ", size=" + content.length);
        }

        // 형식은 내용으로만 판단한다. 판단에 실패하면 SVG든 GIF든 빈 파일이든 같은 오류
        ImageType type = ImageType.detect(content)
                .orElseThrow(() -> new BusinessException(ErrorCode.IMAGE_TYPE_NOT_ALLOWED, "sellerId=" + sellerId));

        LocalDateTime now = LocalDateTime.now(clock);
        // 예: products/2026/12/0b6f0c2e-....-e1.jpg  (확장자도 판단한 형식에서 만든다)
        String storageKey = "products/" + now.format(YEAR_MONTH) + "/" + UUID.randomUUID() + "." + type.extension();

        imageStorage.save(storageKey, content);

        ProductImage image = ProductImage.uploaded(sellerId, storageKey, type, content.length, now);
        try {
            productImageMapper.insert(image);
        } catch (RuntimeException e) {
            deleteQuietly(storageKey);
            throw e;
        }

        return new ProductImageUploadResponse(image.getProductImageId(), imageProperties.urlOf(storageKey));
    }

    private static byte[] readContent(MultipartFile file) {
        try {
            return file.getBytes();   // 최대 5MB라 메모리에 한 번에 읽어도 괜찮다
        } catch (IOException e) {
            throw new UncheckedIOException("업로드 파일을 읽을 수 없습니다", e);
        }
    }

    /** DB 저장 실패 뒤 파일 치우기. 여기서 또 실패해도 원래 오류를 덮지 않는다 */
    private void deleteQuietly(String storageKey) {
        try {
            imageStorage.delete(storageKey);
        } catch (RuntimeException cleanupFailure) {
            log.warn("DB 저장 실패 후 이미지 파일을 지우지 못했습니다 (나중에 정리 필요): {}", storageKey);
        }
    }
}