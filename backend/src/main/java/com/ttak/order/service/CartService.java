package com.ttak.order.service;

import com.ttak.common.config.TtakPolicyProperties;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.exception.InvalidInputException;
import com.ttak.common.money.Money;
import com.ttak.order.domain.CartItem;
import com.ttak.order.domain.OrderLine;
import com.ttak.order.domain.SellerAmount;
import com.ttak.order.dto.CartItemAddRequest;
import com.ttak.order.dto.CartItemResponse;
import com.ttak.order.dto.CartLineResponse;
import com.ttak.order.dto.CartResponse;
import com.ttak.order.dto.CartSellerGroupResponse;
import com.ttak.order.mapper.CartItemMapper;
import com.ttak.product.domain.ProductForOrder;
import com.ttak.product.service.ProductQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 장바구니 (FR-ORD-01, FR-ORD-09, api.md 4.6-3). 로그인한 회원 자기 장바구니만.
 * memberId는 토큰에서 온 값이다 (URL로 받지 않음, NFR-SEC-03).
 */
@Service
@RequiredArgsConstructor
public class CartService {

    private final CartItemMapper cartItemMapper;
    private final ProductQueryService productQueryService;   // product 테이블은 product의 서비스로 (conventions.md 1장)
    private final TtakPolicyProperties policy;
    private final Clock clock;

    /**
     * 담기. 같은 상품이 있으면 수량을 더한다 (ERD cart_item).
     *
     * 검사 순서
     *   1. 상품이 없음                          → 404 PRODUCT_NOT_FOUND
     *   2. 내가 판 상품 (POL-38)                 → 409 SELF_PURCHASE_NOT_ALLOWED
     *   3. 판매 중이 아님·판매자 미승인          → 404 PRODUCT_NOT_FOUND (상품 상세 4.6-1과 같은 판단)
     *   4. 이미 담겼으면 수량 더하기. 합이 99 초과 → 400 fields: quantity (수량은 그대로)
     *   5. 처음이면 종류 상한 확인. 차 있으면    → 400 fields: productId
     */
    @Transactional
    public CartItemResponse add(long memberId, CartItemAddRequest request) {
        long productId = request.productId();
        int quantity = request.quantity();

        ProductForOrder product = productQueryService.findForOrder(productId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_NOT_FOUND, "productId=" + productId));
        if (product.isSoldBy(memberId)) {
            throw new BusinessException(ErrorCode.SELF_PURCHASE_NOT_ALLOWED, "productId=" + productId);
        }
        if (!product.isOrderable()) {
            throw new BusinessException(ErrorCode.PRODUCT_NOT_FOUND, "productId=" + productId);
        }

        // 4. 이미 담긴 상품이면 DB가 더한다 (동시에 눌러도 사라지는 수량이 없게, XML 주석)
        if (increase(memberId, productId, quantity)) {
            return current(memberId, productId);
        }
        // 0행: "담긴 적 없음"인지 "상한 초과"인지 구분한다
        if (cartItemMapper.findByMemberAndProduct(memberId, productId).isPresent()) {
            throw new InvalidInputException("quantity", CartItem.QUANTITY_EXCEEDED_REASON);
        }

        // 5. 새 줄. 종류 상한은 새 줄일 때만 본다 (이미 있는 상품의 수량은 상한과 관계없이 늘릴 수 있다)
        int maxItems = policy.cartMaxItems();
        if (cartItemMapper.countByMemberId(memberId) >= maxItems) {
            throw new InvalidInputException("productId", "장바구니에는 최대 " + maxItems + "종류까지 담을 수 있습니다");
        }
        try {
            cartItemMapper.insert(CartItem.create(memberId, productId, quantity, LocalDateTime.now(clock)));
        } catch (DuplicateKeyException e) {
            // 같은 상품을 처음 담는 요청이 동시에 두 번 와서, 다른 요청이 먼저 넣었다 (uk_cart_item_member_product).
            // 오류로 끝내지 않고 그 줄에 더한다. MySQL은 중복 키 오류가 난 문장만 되돌리고 트랜잭션은 계속 쓸 수 있다
            if (!increase(memberId, productId, quantity)) {
                throw new InvalidInputException("quantity", CartItem.QUANTITY_EXCEEDED_REASON);
            }
        }
        return current(memberId, productId);
    }

    /** 내 장바구니. 판매자별로 묶고, 주문할 수 있는 상품만 합계에 넣는다 */
    @Transactional(readOnly = true)
    public CartResponse getCart(long memberId) {
        List<CartItem> items = cartItemMapper.findByMemberId(memberId);   // 최근 것부터
        if (items.isEmpty()) {
            return CartResponse.empty();
        }

        // 상품 정보는 한 번에 읽는다 (줄마다 읽으면 최대 100번 조회)
        Map<Long, ProductForOrder> products = productQueryService
                .findAllForOrder(items.stream().map(CartItem::getProductId).toList()).stream()
                .collect(Collectors.toMap(ProductForOrder::productId, Function.identity()));

        // 판매자별로 묶는다. LinkedHashMap: 처음 나온 순서를 지켜서 "최근에 담은 상품의 판매자"가 위로 온다
        Map<Long, List<Line>> bySeller = new LinkedHashMap<>();
        for (CartItem item : items) {
            ProductForOrder product = products.get(item.getProductId());
            if (product == null) {
                // cart_item.product_id에는 외래 키가 있고 상품은 지우지 않는다(상태만 DELETED). 없으면 데이터가 깨진 것
                throw new IllegalStateException("장바구니의 상품이 없음: cartItemId=" + item.getCartItemId());
            }
            bySeller.computeIfAbsent(product.sellerId(), id -> new ArrayList<>()).add(new Line(item, product));
        }

        List<CartSellerGroupResponse> groups = new ArrayList<>();
        Money total = Money.ZERO;
        for (List<Line> lines : bySeller.values()) {
            SellerAmount amount = amountOf(lines);
            total = total.plus(amount.total());
            groups.add(toGroup(lines, amount));
        }
        return new CartResponse(groups, total.value());
    }

    /** 수량 변경 ("이 수량으로"). 남의 것이거나 없으면 404 */
    @Transactional
    public CartItemResponse changeQuantity(long memberId, long cartItemId, int quantity) {
        if (cartItemMapper.changeQuantity(cartItemId, memberId, quantity) == 0) {
            throw new BusinessException(ErrorCode.CART_ITEM_NOT_FOUND, "cartItemId=" + cartItemId);
        }
        return cartItemMapper.findMine(cartItemId, memberId)
                .map(CartItemResponse::from)
                .orElseThrow(() -> new IllegalStateException("방금 바꾼 장바구니 줄이 없음: cartItemId=" + cartItemId));
    }

    /** 빼기. 남의 것이거나 없으면 404 */
    @Transactional
    public void remove(long memberId, long cartItemId) {
        if (cartItemMapper.delete(cartItemId, memberId) == 0) {
            throw new BusinessException(ErrorCode.CART_ITEM_NOT_FOUND, "cartItemId=" + cartItemId);
        }
    }

    // =================================================================

    /** 장바구니 줄과 그 상품을 함께 다루려고 묶은 것 (이 클래스 안에서만) */
    private record Line(CartItem item, ProductForOrder product) {

        OrderLine toOrderLine() {
            return new OrderLine(product.productId(), product.sellerId(), product.price(),
                    item.getQuantity(), product.shippingFee());
        }
    }

    private boolean increase(long memberId, long productId, int quantity) {
        return cartItemMapper.increaseQuantity(memberId, productId, quantity, CartItem.MAX_QUANTITY) == 1;
    }

    private CartItemResponse current(long memberId, long productId) {
        return cartItemMapper.findByMemberAndProduct(memberId, productId)
                .map(CartItemResponse::from)
                .orElseThrow(() -> new IllegalStateException("방금 담은 장바구니 줄이 없음: productId=" + productId));
    }

    /** 주문할 수 있는 줄만으로 판매자 금액을 계산한다. 하나도 없으면 0원 (규칙은 SellerAmount에) */
    private static SellerAmount amountOf(List<Line> lines) {
        List<OrderLine> orderable = lines.stream()
                .filter(line -> line.product().isOrderable())
                .map(Line::toOrderLine)
                .toList();
        return orderable.isEmpty() ? SellerAmount.NONE : SellerAmount.of(orderable);
    }

    private static CartSellerGroupResponse toGroup(List<Line> lines, SellerAmount amount) {
        ProductForOrder first = lines.get(0).product();
        List<CartLineResponse> items = lines.stream()
                .map(line -> new CartLineResponse(
                        line.item().getCartItemId(),
                        line.product().productId(),
                        line.product().name(),
                        line.product().price().value(),
                        line.item().getQuantity(),
                        line.toOrderLine().amount().value(),
                        line.product().shippingFee().value(),
                        line.product().mainImageUrl(),
                        line.product().isOrderable()))
                .toList();
        return new CartSellerGroupResponse(first.sellerId(), first.sellerName(), items,
                amount.itemAmount().value(), amount.shippingFee().value());
    }
}