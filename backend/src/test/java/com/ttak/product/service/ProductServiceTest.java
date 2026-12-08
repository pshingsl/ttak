package com.ttak.product.service;

import com.ttak.common.demo.DemoProperties;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.time.TestClock;
import com.ttak.product.domain.Product;
import com.ttak.product.domain.ProductStatus;
import com.ttak.product.dto.ProductCreateRequest;
import com.ttak.product.mapper.CategoryMapper;
import com.ttak.product.mapper.ProductImageMapper;
import com.ttak.product.mapper.ProductMapper;
import com.ttak.product.storage.ImageProperties;
import com.ttak.seller.mapper.SellerMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.unit.DataSize;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.eq;

/**
 * 상품 등록 서비스의 갈림길을 DB 없이 확인한다.
 *
 * [productMapper.insert를 흉내 내는 이유]
 * 진짜 DB에서는 insert 뒤에 MyBatis가 product.productId에 새 ID를 채운다 (useGeneratedKeys).
 * Mock은 아무것도 하지 않아서 productId가 null로 남고, 서비스가 그 값을 long으로 바꾸다 NPE가 난다.
 * 그래서 "insert가 불리면 넘어온 상품에 ID 100을 넣는다"를 willAnswer로 흉내 낸다.
 */
@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    private static final long SELLER_ID = 10L;
    private static final long NEW_PRODUCT_ID = 100L;

    @Mock private ProductMapper productMapper;
    @Mock private ProductImageMapper productImageMapper;
    @Mock private CategoryMapper categoryMapper;
    @Mock private SellerMapper sellerMapper;

    private ProductService service;

    @BeforeEach
    void setUp() {
        service = new ProductService(productMapper, productImageMapper, categoryMapper, sellerMapper,
                new DemoProperties(List.of("demoseller"), 20, List.of(1L)),
                new ImageProperties("build/test-images", DataSize.ofMegabytes(5), "/images/"),
                TestClock.at("2026-12-08T10:00:00"));
    }

    @Test
    @DisplayName("[API 4.5] 없는 카테고리면 404, 상품을 저장하지 않는다")
    void unknownCategory() {
        given(categoryMapper.existsById(99L)).willReturn(false);

        assertErrorCode(request(99L), ErrorCode.CATEGORY_NOT_FOUND);
        verify(productMapper, never()).insert(any());
    }

    @Test
    @DisplayName("[E-04] 이미지 연결이 0행이면 IMAGE_NOT_FOUND (예외가 나가서 트랜잭션이 상품까지 되돌린다)")
    void imageNotLinked() {
        given(categoryMapper.existsById(1L)).willReturn(true);
        given(sellerMapper.findLoginIdBySellerId(SELLER_ID)).willReturn(Optional.of("normalseller"));
        givenInsertAssignsId();
        given(productImageMapper.linkAsMain(42L, NEW_PRODUCT_ID, SELLER_ID)).willReturn(0);

        assertErrorCode(request(1L), ErrorCode.IMAGE_NOT_FOUND);
    }

    @Test
    @DisplayName("[E-04] 연결할 때 방금 저장한 상품 ID와 내 판매자 ID를 넘긴다")
    void linksNewProductWithOwnSellerId() {
        given(categoryMapper.existsById(1L)).willReturn(true);
        given(sellerMapper.findLoginIdBySellerId(SELLER_ID)).willReturn(Optional.of("normalseller"));
        givenInsertAssignsId();
        given(productImageMapper.linkAsMain(42L, NEW_PRODUCT_ID, SELLER_ID)).willReturn(1);

        assertThat(service.create(SELLER_ID, request(1L)).productId()).isEqualTo(NEW_PRODUCT_ID);
    }

    @Test
    @DisplayName("[S-10] 데모 판매자가 상품 20개를 가지고 있으면 409, 저장하지 않는다")
    void demoSellerAtLimit() {
        given(categoryMapper.existsById(1L)).willReturn(true);
        given(sellerMapper.findLoginIdBySellerId(SELLER_ID)).willReturn(Optional.of("DemoSeller"));   // 대소문자 무시
        given(productMapper.countNotDeletedBySellerId(SELLER_ID)).willReturn(20);

        assertErrorCode(request(1L), ErrorCode.DEMO_PRODUCT_LIMIT);
        verify(productMapper, never()).insert(any());
    }

    @Test
    @DisplayName("[S-10] 데모가 아닌 판매자는 상품 수를 세지도 않는다")
    void normalSellerIsNotCounted() {
        given(categoryMapper.existsById(1L)).willReturn(true);
        given(sellerMapper.findLoginIdBySellerId(SELLER_ID)).willReturn(Optional.of("normalseller"));
        givenInsertAssignsId();
        given(productImageMapper.linkAsMain(42L, NEW_PRODUCT_ID, SELLER_ID)).willReturn(1);

        service.create(SELLER_ID, request(1L));

        verify(productMapper, never()).countNotDeletedBySellerId(anyLong());
    }

    @Test
    @DisplayName("[S-10] 데모 판매자의 기본 상품은 삭제·판매 중지할 수 없다 (409), DB를 건드리지 않는다")
    void demoProtectedProductCannotBeDeletedOrStopped() {
        given(sellerMapper.findLoginIdBySellerId(SELLER_ID)).willReturn(Optional.of("demoseller"));

        assertThatThrownBy(() -> service.delete(SELLER_ID, 1L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.DEMO_PRODUCT_PROTECTED);
        assertThatThrownBy(() -> service.changeStatus(SELLER_ID, 1L, ProductStatus.STOPPED))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.DEMO_PRODUCT_PROTECTED);
        verify(productMapper, never()).delete(anyLong(), anyLong(), any());
        verify(productMapper, never()).changeStatus(anyLong(), anyLong(), any(), any());
    }

    @Test
    @DisplayName("[FR-PRD-02] 같은 상태로 다시 보내서 0행이어도, 내 상품이 이미 그 상태면 성공이다")
    void sameStatusTwiceSucceeds() {
        given(sellerMapper.findLoginIdBySellerId(SELLER_ID)).willReturn(Optional.of("normalseller"));
        given(productMapper.changeStatus(eq(100L), eq(SELLER_ID), eq(ProductStatus.STOPPED), any())).willReturn(0);
        given(productMapper.findMyProductStatus(100L, SELLER_ID)).willReturn(Optional.of("STOPPED"));

        assertThat(service.changeStatus(SELLER_ID, 100L, ProductStatus.STOPPED).status()).isEqualTo("STOPPED");
    }

    /**
     * productMapper.insert(상품)이 불리면, 그 상품의 productId에 100을 넣는다 (DB의 AUTO_INCREMENT 흉내).
     *
     * willAnswer(answer).given(mock).메서드(...): 반환값이 없는(void) 메서드가 불렸을 때 할 일을 정한다.
     * invocation.getArgument(0): 그 호출의 첫 번째 인자 = 서비스가 넘긴 Product 객체.
     * ReflectionTestUtils.setField: private 필드에 값을 넣는 테스트 전용 도구.
     *   운영 코드에 setProductId()를 만들지 않으려고 쓴다 (conventions.md 5장: setter를 열지 않음).
     *   필드 이름("productId")이 바뀌면 이 테스트가 실패해서 알려준다.
     */
    private void givenInsertAssignsId() {
        willAnswer(invocation -> {
            Product product = invocation.getArgument(0);
            ReflectionTestUtils.setField(product, "productId", NEW_PRODUCT_ID);
            return null;
        }).given(productMapper).insert(any(Product.class));
    }

    private void assertErrorCode(ProductCreateRequest request, ErrorCode expected) {
        assertThatThrownBy(() -> service.create(SELLER_ID, request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(expected);
    }

    private static ProductCreateRequest request(long categoryId) {
        return new ProductCreateRequest("수제 가죽 지갑", categoryId, 30_000L, 3_000L, 42L);
    }
}