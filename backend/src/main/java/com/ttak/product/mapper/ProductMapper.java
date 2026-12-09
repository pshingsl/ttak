package com.ttak.product.mapper;

import com.ttak.common.money.Money;
import com.ttak.product.domain.Product;
import com.ttak.product.domain.ProductStatus;
import com.ttak.product.dto.ProductForOrderRow;
import com.ttak.product.dto.PublicProductRow;
import com.ttak.product.dto.SellerProductRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** product 테이블 SQL. SQL은 resources/mapper/product/ProductMapper.xml */
@Mapper
public interface ProductMapper {

    /** 저장. 저장 후 productId가 채워진다 */
    void insert(Product product);

    /** 판매자의 삭제되지 않은 상품 수 (데모 판매자 상한 확인, S-10) */
    int countNotDeletedBySellerId(@Param("sellerId") long sellerId);

    /** 내 상품 목록 (삭제 제외). status가 null이면 판매 중·판매 중지 모두 */
    List<SellerProductRow> findMyProducts(@Param("sellerId") long sellerId,
                                          @Param("status") ProductStatus status,
                                          @Param("size") int size,
                                          @Param("offset") long offset);

    long countMyProducts(@Param("sellerId") long sellerId, @Param("status") ProductStatus status);

    /** 수정. 내 상품이고 삭제되지 않았을 때만. @return 바뀐 행 수 (0이면 없음·남의 것·삭제됨) */
    int update(@Param("productId") long productId, @Param("sellerId") long sellerId,
               @Param("categoryId") long categoryId, @Param("name") String name,
               @Param("price") Money price, @Param("shippingFee") Money shippingFee,
               @Param("now") LocalDateTime now);

    /** 판매 중지·재개. 내 상품이고 삭제되지 않았을 때만. @return 바뀐 행 수 */
    int changeStatus(@Param("productId") long productId, @Param("sellerId") long sellerId,
                     @Param("status") ProductStatus status, @Param("now") LocalDateTime now);

    /** 삭제 (상태만 DELETED). 내 상품이고 아직 삭제되지 않았을 때만. @return 바뀐 행 수 */
    int delete(@Param("productId") long productId, @Param("sellerId") long sellerId,
               @Param("now") LocalDateTime now);

    /** 내 상품이고 삭제되지 않았으면 상태 (ON_SALE, STOPPED). 아니면 빈 값 */
    Optional<String> findMyProductStatus(@Param("productId") long productId, @Param("sellerId") long sellerId);

    /**
     * 공개 상품 목록 (api.md 4.6). 판매 중 + 승인된 판매자만.
     * @param categoryId null이면 전체
     * @param keyword    LikeEscaper로 이스케이프한 검색어. null이면 검색 안 함
     */
    List<PublicProductRow> findPublicProducts(@Param("categoryId") Long categoryId,
                                              @Param("keyword") String keyword,
                                              @Param("size") int size,
                                              @Param("offset") long offset);

    long countPublicProducts(@Param("categoryId") Long categoryId, @Param("keyword") String keyword);

    /** 공개 상품 상세 (api.md 4.6-1). 목록과 같은 조건 */
    Optional<PublicProductRow> findPublicProduct(@Param("productId") long productId);

    /**
     * 주문용 상품 (9-2 장바구니, 9-3 주문 생성). 상태와 관계없이 읽는다: 판단은 ProductForOrder.isOrderable()
     * @param productIds 비어 있으면 안 된다 (IN () 은 SQL 문법 오류). 서비스가 먼저 거른다
     */
    List<ProductForOrderRow> findForOrder(@Param("productIds") Collection<Long> productIds);
}