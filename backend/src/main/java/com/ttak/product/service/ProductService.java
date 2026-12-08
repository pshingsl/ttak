package com.ttak.product.service;

import com.ttak.common.demo.DemoProperties;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.money.Money;
import com.ttak.common.response.PageResponse;
import com.ttak.product.domain.Product;
import com.ttak.product.domain.ProductStatus;
import com.ttak.product.dto.ProductCreateRequest;
import com.ttak.product.dto.ProductCreateResponse;
import com.ttak.product.dto.ProductStatusResponse;
import com.ttak.product.dto.ProductUpdateRequest;
import com.ttak.product.dto.SellerProductResponse;
import com.ttak.product.dto.SellerProductRow;
import com.ttak.product.mapper.CategoryMapper;
import com.ttak.product.mapper.ProductImageMapper;
import com.ttak.product.mapper.ProductMapper;
import com.ttak.product.storage.ImageProperties;
import com.ttak.seller.mapper.SellerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 판매자의 상품 관리 (FR-PRD-01, 02, 05, api.md 4.5, 4.5-2).
 * 판매자 API라 sellerId를 받는다. memberId가 아니다 (conventions.md 9장 "판매자 API 권한").
 *
 * [내 상품만] 수정·상태 변경·삭제 SQL은 모두 WHERE seller_id = 나 조건부 UPDATE다.
 * 남의 상품이면 0행 → 404 PRODUCT_NOT_FOUND. 403이 아닌 이유: 그 상품이 있다는 것도 알려주지 않으려고 (api.md 1.4).
 */
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductMapper productMapper;
    private final ProductImageMapper productImageMapper;
    private final CategoryMapper categoryMapper;
    private final SellerMapper sellerMapper;
    private final DemoProperties demoProperties;
    private final ImageProperties imageProperties;
    private final Clock clock;

    // =================================================================
    // 등록 (8-3)
    // =================================================================

    /**
     * 상품 등록 (api.md 4.5).
     * 상품 저장 + 이미지 연결을 한 트랜잭션으로. 이미지가 잘못됐으면(0행) 예외로 상품까지 되돌린다.
     */
    @Transactional
    public ProductCreateResponse create(long sellerId, ProductCreateRequest request) {
        requireCategory(request.categoryId());
        checkDemoLimit(sellerId);

        Product product = Product.register(
                sellerId,
                request.categoryId(),
                request.name(),
                Money.of(request.price()),
                Money.of(request.shippingFee()),
                LocalDateTime.now(clock));
        productMapper.insert(product);

        int linked = productImageMapper.linkAsMain(request.mainImageId(), product.getProductId(), sellerId);
        if (linked == 0) {
            // 없음 / 남의 이미지 / 이미 쓴 이미지를 구분하지 않는다
            throw new BusinessException(ErrorCode.IMAGE_NOT_FOUND,
                    "sellerId=" + sellerId + ", imageId=" + request.mainImageId());
        }

        return new ProductCreateResponse(product.getProductId());
    }

    // =================================================================
    // 관리 (8-4)
    // =================================================================

    /**
     * 내 상품 목록 (api.md 4.5-2). 삭제한 상품은 안 보인다.
     *
     * @param status null이면 판매 중·판매 중지 모두. DELETED는 컨트롤러가 받지 않는다
     */
    @Transactional(readOnly = true)
    public PageResponse<SellerProductResponse> getMyProducts(long sellerId, ProductStatus status, int page, int size) {
        long offset = (long) page * size;   // int끼리 곱하면 넘칠 수 있다 (7-4와 같음)
        List<SellerProductResponse> content = productMapper.findMyProducts(sellerId, status, size, offset).stream()
                .map(this::toResponse)
                .toList();
        return PageResponse.of(content, page, size, productMapper.countMyProducts(sellerId, status));
    }

    /**
     * 수정 (FR-PRD-02). 이름·카테고리·가격·배송비. 이미 들어간 주문은 주문 시점 값을 저장해서 바뀌지 않는다 (POL-05).
     * 데모 기본 상품도 수정은 막지 않는다 (S-10은 삭제·판매 중지만, 약점 1 참고).
     */
    @Transactional
    public ProductStatusResponse update(long sellerId, long productId, ProductUpdateRequest request) {
        requireCategory(request.categoryId());

        // 범위 검사는 DTO가 했다. 도메인 검사를 한 번 더 거치려고 Money로 바꾼다 (생성자가 아닌 값 객체라 범위는 DTO·DB가 막음)
        int updated = productMapper.update(productId, sellerId, request.categoryId(), request.name(),
                Money.of(request.price()), Money.of(request.shippingFee()), LocalDateTime.now(clock));
        if (updated == 0) {
            throw productNotFound(sellerId, productId);
        }
        return new ProductStatusResponse(productId, currentStatus(sellerId, productId));
    }

    /**
     * 판매 중지·재개 (FR-PRD-02). 같은 상태로 다시 보내도 성공(200).
     * 판매 중지는 데모 기본 상품이면 막는다 (S-10). 재개는 막지 않는다 (원래대로 돌리는 것이라).
     */
    @Transactional
    public ProductStatusResponse changeStatus(long sellerId, long productId, ProductStatus target) {
        if (target == ProductStatus.STOPPED) {
            checkNotProtected(sellerId, productId);
        }

        int updated = productMapper.changeStatus(productId, sellerId, target, LocalDateTime.now(clock));
        if (updated == 0) {
            // MySQL은 값이 실제로 바뀐 행만 센다. 같은 상태 + 같은 시각이면 0행이 나올 수 있어서,
            // "없다"고 단정하지 않고 지금 상태를 다시 본다. 내 상품이고 이미 그 상태면 성공이다
            String current = currentStatusOrNull(sellerId, productId);
            if (!target.name().equals(current)) {
                throw productNotFound(sellerId, productId);
            }
        }
        return new ProductStatusResponse(productId, target.name());
    }

    /**
     * 삭제 (FR-PRD-05). 상태만 DELETED로. 이미 들어간 주문 내역에는 남는다.
     * 데모 기본 상품이면 막는다 (S-10). 이미 삭제했으면 404 (다시 지울 것이 없음).
     */
    @Transactional
    public ProductStatusResponse delete(long sellerId, long productId) {
        checkNotProtected(sellerId, productId);

        if (productMapper.delete(productId, sellerId, LocalDateTime.now(clock)) == 0) {
            throw productNotFound(sellerId, productId);
        }
        return new ProductStatusResponse(productId, ProductStatus.DELETED.name());
    }

    // =================================================================
    // 도우미
    // =================================================================

    private void requireCategory(long categoryId) {
        if (!categoryMapper.existsById(categoryId)) {
            throw new BusinessException(ErrorCode.CATEGORY_NOT_FOUND, "categoryId=" + categoryId);
        }
    }

    /** 데모 판매자는 삭제되지 않은 상품을 max-products개까지만 (S-10) */
    private void checkDemoLimit(long sellerId) {
        String loginId = sellerMapper.findLoginIdBySellerId(sellerId).orElse(null);
        if (!demoProperties.isDemo(loginId)) {
            return;
        }
        if (productMapper.countNotDeletedBySellerId(sellerId) >= demoProperties.maxProducts()) {
            throw new BusinessException(ErrorCode.DEMO_PRODUCT_LIMIT, "sellerId=" + sellerId);
        }
    }

    /** 데모 판매자의 기본 상품이면 409 (S-10). 데모가 아닌 판매자는 ID가 같아도 막지 않는다 */
    private void checkNotProtected(long sellerId, long productId) {
        String loginId = sellerMapper.findLoginIdBySellerId(sellerId).orElse(null);
        if (demoProperties.isProtectedProduct(loginId, productId)) {
            throw new BusinessException(ErrorCode.DEMO_PRODUCT_PROTECTED,
                    "sellerId=" + sellerId + ", productId=" + productId);
        }
    }

    /** 수정 직후의 상태 (수정은 상태를 바꾸지 않으므로 판매 중 또는 중지) */
    private String currentStatus(long sellerId, long productId) {
        String status = currentStatusOrNull(sellerId, productId);
        if (status == null) {
            throw productNotFound(sellerId, productId);
        }
        return status;
    }

    /** 내 상품이고 삭제되지 않았으면 상태, 아니면 null */
    private String currentStatusOrNull(long sellerId, long productId) {
        return productMapper.findMyProductStatus(productId, sellerId).orElse(null);
    }

    private SellerProductResponse toResponse(SellerProductRow row) {
        return new SellerProductResponse(
                row.productId(),
                row.name(),
                row.categoryId(),
                row.categoryName(),
                row.price(),
                row.shippingFee(),
                row.status(),
                row.storageKey() == null ? null : imageProperties.urlOf(row.storageKey()),
                row.createdAt());
    }

    private static BusinessException productNotFound(long sellerId, long productId) {
        return new BusinessException(ErrorCode.PRODUCT_NOT_FOUND, "sellerId=" + sellerId + ", productId=" + productId);
    }
}