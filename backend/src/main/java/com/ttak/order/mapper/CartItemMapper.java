package com.ttak.order.mapper;

import com.ttak.order.domain.CartItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

/** cart_item 테이블 SQL. SQL은 resources/mapper/order/CartItemMapper.xml */
@Mapper
public interface CartItemMapper {

    /** 처음 담기. 저장 후 cartItemId가 채워진다. 같은 회원·상품이 이미 있으면 DuplicateKeyException (uk_cart_item_member_product) */
    void insert(CartItem item);

    /**
     * 이미 담긴 상품의 수량을 더한다. 더한 결과가 maxQuantity 이하일 때만.
     * @return 1 = 더함, 0 = 담긴 적 없음 또는 상한 초과 (둘의 구분은 findByMemberAndProduct로)
     */
    int increaseQuantity(@Param("memberId") long memberId, @Param("productId") long productId,
                         @Param("amount") int amount, @Param("maxQuantity") int maxQuantity);

    Optional<CartItem> findByMemberAndProduct(@Param("memberId") long memberId, @Param("productId") long productId);

    /** 담긴 상품 종류 수 (장바구니 상한 확인) */
    int countByMemberId(@Param("memberId") long memberId);

    /** 내 장바구니 전체. 최근에 담은 것부터 (상한이 있어서 페이징하지 않는다) */
    List<CartItem> findByMemberId(@Param("memberId") long memberId);

    /** 내 장바구니의 한 줄. 남의 것이면 빈 값 */
    Optional<CartItem> findMine(@Param("cartItemId") long cartItemId, @Param("memberId") long memberId);

    /** 내 장바구니 줄 여러 개 (주문 생성). 남의 줄·없는 줄은 결과에서 빠진다 → 서비스가 개수로 404 판단 */
    List<CartItem> findMineByIds(@Param("memberId") long memberId, @Param("cartItemIds") List<Long> cartItemIds);

    /** 수량 변경. 내 것일 때만. @return 바뀐 행 수 (0이면 없거나 남의 것) */
    int changeQuantity(@Param("cartItemId") long cartItemId, @Param("memberId") long memberId,
                       @Param("quantity") int quantity);

    /** 빼기. 내 것일 때만. @return 지운 행 수 (0이면 없거나 남의 것) */
    int delete(@Param("cartItemId") long cartItemId, @Param("memberId") long memberId);

    /** 결제가 승인된 상품을 장바구니에서 지운다 (api.md 4.8 7단계). @return 지운 행 수 */
    int deleteOrderedItems(@Param("memberId") long memberId, @Param("paymentId") long paymentId);
}