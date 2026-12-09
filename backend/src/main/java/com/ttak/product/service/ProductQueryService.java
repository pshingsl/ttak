package com.ttak.product.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.money.Money;
import com.ttak.common.response.PageResponse;
import com.ttak.common.sql.LikeEscaper;
import com.ttak.product.domain.ProductForOrder;
import com.ttak.product.domain.ProductStatus;
import com.ttak.product.dto.*;
import com.ttak.product.mapper.CategoryMapper;
import com.ttak.product.mapper.ProductMapper;
import com.ttak.product.storage.ImageProperties;
import com.ttak.seller.domain.SellerStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 공개 상품 조회 (FR-PRD-03, api.md 4.6). 로그인 없이 누구나.
 *
 * [판매자용 ProductService와 나눈 이유]
 * 공개 조회는 sellerId가 없고 읽기만 한다. 판매자 서비스는 "내 상품만" 규칙이 모든 메서드에 있다.
 * 한 클래스에 섞으면 어떤 메서드가 판매자 확인 없이 불려도 되는지 헷갈린다.
 */
@Service
@RequiredArgsConstructor
public class ProductQueryService {

    private final ProductMapper productMapper;
    private final CategoryMapper categoryMapper;
    private final ImageProperties imageProperties;

    /**
     * 상품 목록. 판매 중 + 승인된 판매자의 상품만, 최신순.
     * 없는 카테고리로 찾으면 빈 목록이다 (검색 조건이라 "맞는 상품 없음"이 정확한 답).
     */
    @Transactional(readOnly = true)
    public PageResponse<PublicProductResponse> search(ProductSearchRequest request) {
        // 검색어의 %, _, \ 를 글자 그대로 찾게 (A-03). null이면 검색하지 않는다
        String keyword = LikeEscaper.escape(request.keyword());
        long offset = (long) request.page() * request.size();

        List<PublicProductResponse> content = productMapper
                .findPublicProducts(request.categoryId(), keyword, request.size(), offset).stream()
                .map(this::toResponse)
                .toList();
        long total = productMapper.countPublicProducts(request.categoryId(), keyword);

        return PageResponse.of(content, request.page(), request.size(), total);
    }

    /** 상품 상세. 판매 중이 아니거나, 판매자가 승인 상태가 아니거나, 없으면 404 */
    @Transactional(readOnly = true)
    public PublicProductResponse getProduct(long productId) {
        return productMapper.findPublicProduct(productId)
                .map(this::toResponse)
                .orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_NOT_FOUND, "productId=" + productId));
    }

    /** 카테고리 전체 (상품 등록 화면의 선택지, 목록 화면의 탭) */
    @Transactional(readOnly = true)
    public List<CategoryResponse> getCategories() {
        return categoryMapper.findAll();
    }

    /**
     * 카테고리가 있나 (9-7 수수료율 등록). 없는 카테고리면 외래 키 오류(500) 대신 404로 답하려고.
     * 카테고리는 3개라 전체를 읽어 찾는다 (쿼리 하나, 인덱스 필요 없음)
     */
    @Transactional(readOnly = true)
    public boolean categoryExists(long categoryId) {
        return categoryMapper.findAll().stream().anyMatch(category -> category.categoryId() == categoryId);
    }

    /**
     * 주문용 상품 여러 개 (9-2 장바구니 조회, 9-3 주문 생성). 상태와 관계없이 읽는다.
     * 다른 기능(order)이 product 테이블을 읽을 때는 ProductMapper가 아니라 이 메서드를 부른다 (conventions.md 1장).
     * 없는 ID는 결과에서 빠진다. 순서는 보장하지 않는다 (부르는 쪽이 ID로 찾는다)
     */
    @Transactional(readOnly = true)
    public List<ProductForOrder> findAllForOrder(Collection<Long> productIds) {
        if (productIds.isEmpty()) {
            return List.of();   // IN () 은 SQL 문법 오류라 DB에 가기 전에 돌려준다
        }
        return productMapper.findForOrder(productIds).stream()
                .map(this::toForOrder)
                .toList();
    }

    /** 주문용 상품 하나 (9-2 장바구니 담기). 없으면 빈 값 */
    @Transactional(readOnly = true)
    public Optional<ProductForOrder> findForOrder(long productId) {
        return findAllForOrder(List.of(productId)).stream().findFirst();
    }

    private ProductForOrder toForOrder(ProductForOrderRow row) {
        return new ProductForOrder(
                row.productId(),
                row.sellerId(),
                row.sellerMemberId(),
                row.sellerName(),
                SellerStatus.APPROVED.name().equals(row.sellerStatus()),   // 글자를 직접 쓰지 않아 오타를 컴파일러가 막는다
                row.categoryId(),
                row.name(),
                Money.of(row.price()),
                Money.of(row.shippingFee()),
                ProductStatus.valueOf(row.status()),
                row.storageKey() == null ? null : imageProperties.urlOf(row.storageKey()));
    }

    private PublicProductResponse toResponse(PublicProductRow row) {
        return new PublicProductResponse(
                row.productId(),
                row.name(),
                row.categoryId(),
                row.categoryName(),
                row.price(),
                row.shippingFee(),
                row.storageKey() == null ? null : imageProperties.urlOf(row.storageKey()),
                row.sellerName());
    }
}