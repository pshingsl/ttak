package com.ttak.order.service;

import com.ttak.admin.service.FeeRateQueryService;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.exception.InvalidInputException;
import com.ttak.common.money.FeeRate;
import com.ttak.order.domain.CartItem;
import com.ttak.order.domain.OrderItem;
import com.ttak.order.domain.OrderNo;
import com.ttak.order.domain.OrderSheet;
import com.ttak.order.domain.OrderSheetLine;
import com.ttak.order.domain.Payment;
import com.ttak.order.domain.SellerOrder;
import com.ttak.order.dto.OrderCreateRequest;
import com.ttak.order.dto.OrderCreateResponse;
import com.ttak.order.mapper.CartItemMapper;
import com.ttak.order.mapper.OrderItemMapper;
import com.ttak.order.mapper.PaymentMapper;
import com.ttak.order.mapper.SellerOrderMapper;
import com.ttak.product.domain.ProductForOrder;
import com.ttak.product.service.ProductQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 주문 생성 (FR-ORD-02, 03, 04, 05, 09, api.md 4.7).
 * 결제(READY), 판매자별 주문(PAYMENT_PENDING), 주문 상품(ORDERED)을 한 트랜잭션에서 만든다.
 * 검사 하나라도 실패하면 아무것도 저장되지 않는다 (저장은 검사가 다 끝난 뒤에 시작).
 *
 * 외부 호출(Toss)이 없어서 트랜잭션 하나로 충분하다. Toss는 결제 승인(9-5)에서 트랜잭션 밖에서 부른다 (POL-30).
 */
@Service
@RequiredArgsConstructor
public class OrderService {

    private final CartItemMapper cartItemMapper;
    private final PaymentMapper paymentMapper;
    private final SellerOrderMapper sellerOrderMapper;
    private final OrderItemMapper orderItemMapper;
    private final ProductQueryService productQueryService;   // 다른 기능은 service로 (conventions.md 1장)
    private final FeeRateQueryService feeRateQueryService;
    private final Clock clock;

    @Transactional
    public OrderCreateResponse create(long memberId, OrderCreateRequest request) {
        List<Long> cartItemIds = request.cartItemIds();

        // 1. 같은 줄이 두 번이면 400. 개수(1~50)는 @Size가 이미 막았다
        if (new HashSet<>(cartItemIds).size() != cartItemIds.size()) {
            throw new InvalidInputException("cartItemIds", "같은 장바구니 항목이 두 번 들어 있습니다");
        }

        // 2. 내 장바구니 줄만 읽는다. 하나라도 없으면(남의 것·이미 뺀 것) 404
        Map<Long, CartItem> cartItems = cartItemMapper.findMineByIds(memberId, cartItemIds).stream()
                .collect(Collectors.toMap(CartItem::getCartItemId, Function.identity()));
        for (Long cartItemId : cartItemIds) {
            if (!cartItems.containsKey(cartItemId)) {
                throw new BusinessException(ErrorCode.CART_ITEM_NOT_FOUND, "cartItemId=" + cartItemId);
            }
        }

        // 3. 지금 가격·배송비·카테고리 (장바구니는 가격을 저장하지 않는다, FR-ORD-04)
        Map<Long, ProductForOrder> products = productQueryService
                .findAllForOrder(cartItems.values().stream().map(CartItem::getProductId).toList()).stream()
                .collect(Collectors.toMap(ProductForOrder::productId, Function.identity()));

        // 4~5. 요청 순서대로 줄을 만든다 (주문명의 "첫 상품" = 요청의 첫 줄)
        LocalDateTime now = LocalDateTime.now(clock);
        Map<Long, FeeRate> ratesByCategory = new HashMap<>();   // 카테고리마다 한 번만 조회
        List<OrderSheetLine> lines = new ArrayList<>();
        for (Long cartItemId : cartItemIds) {
            CartItem cartItem = cartItems.get(cartItemId);
            ProductForOrder product = products.get(cartItem.getProductId());
            if (product == null) {
                // cart_item.product_id에 외래 키가 있고 상품은 지우지 않는다. 없으면 데이터가 깨진 것
                throw new IllegalStateException("장바구니의 상품이 없음: cartItemId=" + cartItemId);
            }
            // POL-38 두 번째 확인. 장바구니에서 막았어도, 담은 뒤 판매자가 된 경우 등을 여기서 한 번 더 막는다
            if (product.isSoldBy(memberId)) {
                throw new BusinessException(ErrorCode.SELF_PURCHASE_NOT_ALLOWED, "productId=" + product.productId());
            }
            // 담은 뒤 판매 중지·삭제·판매자 중지 (state-machines.md 상품 절)
            if (!product.isOrderable()) {
                throw new BusinessException(ErrorCode.PRODUCT_NOT_ON_SALE, "productId=" + product.productId());
            }
            FeeRate rate = ratesByCategory.computeIfAbsent(product.categoryId(),
                    categoryId -> feeRateQueryService.rateAt(categoryId, now));   // POL-05: "주문 시점" 요율
            lines.add(new OrderSheetLine(product.productId(), product.sellerId(), product.sellerName(), product.name(),
                    product.categoryId(), product.price(), product.shippingFee(), cartItem.getQuantity(), rate));
        }

        // 6. 묶기·금액·주문명은 도메인이 정한다
        OrderSheet sheet = OrderSheet.of(lines);

        // 7. 저장: 결제 → 판매자별 주문 → 주문 상품 (외래 키 순서)
        OrderNo orderNo = OrderNo.issue(now.toLocalDate(), UUID.randomUUID());
        Payment payment = Payment.ready(orderNo, memberId, sheet.totalAmount(),
                request.shippingAddress().toDomain(), now);
        paymentMapper.insert(payment);

        List<OrderCreateResponse.SellerOrderSummary> summaries = new ArrayList<>();
        for (OrderSheet.SellerGroup group : sheet.sellerGroups()) {
            SellerOrder sellerOrder = SellerOrder.pending(payment.getPaymentId(), group.sellerId(), group.amount(), now);
            sellerOrderMapper.insert(sellerOrder);
            for (OrderSheetLine line : group.lines()) {
                orderItemMapper.insert(OrderItem.ordered(sellerOrder.getSellerOrderId(), line, now));
            }
            summaries.add(new OrderCreateResponse.SellerOrderSummary(group.sellerName(),
                    group.amount().itemAmount().value(), group.amount().shippingFee().value()));
        }

        // 장바구니는 여기서 지우지 않는다: 결제창에서 취소하면 그대로 남아야 한다. 승인(9-5 7단계)에서 지운다
        return new OrderCreateResponse(payment.getPaymentId(), orderNo.value(),
                sheet.totalAmount().value(), sheet.orderName(), summaries);
    }
}