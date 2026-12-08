package com.ttak.product.service;

import com.ttak.common.demo.DemoProperties;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.money.Money;
import com.ttak.product.domain.Product;
import com.ttak.product.dto.ProductCreateRequest;
import com.ttak.product.dto.ProductCreateResponse;
import com.ttak.product.mapper.CategoryMapper;
import com.ttak.product.mapper.ProductImageMapper;
import com.ttak.product.mapper.ProductMapper;
import com.ttak.seller.mapper.SellerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 판매자의 상품 관리 (FR-PRD-01, 02, 05, api.md 4.5).
 * 판매자 API라 sellerId를 받는다. memberId가 아니다 (conventions.md 9장 "판매자 API 권한").
 */
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductMapper productMapper;
    private final ProductImageMapper productImageMapper;
    private final CategoryMapper categoryMapper;
    private final SellerMapper sellerMapper;
    private final DemoProperties demoProperties;
    private final Clock clock;

    /**
     * 상품 등록 (api.md 4.5).
     *
     * [한 트랜잭션: 상품 저장 + 이미지 연결]
     * 이미지 연결은 상품 ID가 있어야 해서 상품을 먼저 저장한다.
     * 이미지가 잘못됐으면(0행) 예외를 던지고, @Transactional이 방금 저장한 상품까지 되돌린다.
     * "이미지 없는 상품"이 남지 않는다. (ProductCreateRollbackTest가 진짜 커밋으로 확인)
     *
     * [순서: 싼 확인부터]
     * 카테고리(1행 조회) → 데모 상한(데모일 때만 COUNT) → 저장 → 이미지 연결.
     * 잘못된 요청은 INSERT까지 가지 않고 끝난다.
     */
    @Transactional
    public ProductCreateResponse create(long sellerId, ProductCreateRequest request) {
        if (!categoryMapper.existsById(request.categoryId())) {
            throw new BusinessException(ErrorCode.CATEGORY_NOT_FOUND, "categoryId=" + request.categoryId());
        }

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
            // 없음 / 남의 이미지 / 이미 쓴 이미지를 구분하지 않는다 (남의 이미지가 있다는 것도 알려주지 않음)
            throw new BusinessException(ErrorCode.IMAGE_NOT_FOUND,
                    "sellerId=" + sellerId + ", imageId=" + request.mainImageId());
        }

        return new ProductCreateResponse(product.getProductId());
    }

    /**
     * 데모 판매자는 삭제되지 않은 상품을 max-products개까지만 (S-10).
     * 공개된 데모 판매자 계정으로 상품을 수백 개 올려 화면을 더럽히는 것을 막는다.
     * 데모가 아니면 세지도 않는다 (조회 1번만: 아이디 확인).
     */
    private void checkDemoLimit(long sellerId) {
        String loginId = sellerMapper.findLoginIdBySellerId(sellerId).orElse(null);
        if (!demoProperties.isDemo(loginId)) {
            return;
        }
        if (productMapper.countNotDeletedBySellerId(sellerId) >= demoProperties.maxProducts()) {
            throw new BusinessException(ErrorCode.DEMO_PRODUCT_LIMIT, "sellerId=" + sellerId);
        }
    }
}