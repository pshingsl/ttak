package com.ttak.order.service;

import com.ttak.admin.domain.AdminActionType;
import com.ttak.admin.domain.AdminAuditLog;
import com.ttak.admin.domain.AuditTargetType;
import com.ttak.admin.mapper.AdminAuditLogMapper;
import com.ttak.common.config.TtakPolicyProperties;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.order.domain.Courier;
import com.ttak.order.domain.DeliveryPolicy;
import com.ttak.order.domain.SellerOrder;
import com.ttak.order.domain.SellerOrderStatus;
import com.ttak.order.dto.SellerOrderDeliverResponse;
import com.ttak.order.dto.SellerOrderShipResponse;
import com.ttak.order.mapper.OrderItemMapper;
import com.ttak.order.mapper.SellerOrderMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 판매자별 주문의 상태 변경: 발송(api.md 4.9), 배송 완료(4.10, 판매자·관리자).
 *
 * [흐름] 잠그고 읽기 → 규칙 판단(domain) → 조건부 UPDATE → 바뀐 행 수 확인. 외부 호출이 없어 트랜잭션 하나로 끝난다.
 *
 * [다른 기능의 매퍼를 쓰는 예외] 관리자 작업 기록(AdminAuditLogMapper)은 admin 기능이지만 여기서 바로 쓴다.
 * 기록은 작업과 같은 트랜잭션이어야 하고(POL-36), 판매자 승인(SellerReviewService)도 같은 방식이다.
 */
@Service
@RequiredArgsConstructor
public class SellerOrderService {

    private static final Logger log = LoggerFactory.getLogger(SellerOrderService.class);

    private final SellerOrderMapper sellerOrderMapper;
    private final OrderItemMapper orderItemMapper;
    private final AdminAuditLogMapper adminAuditLogMapper;
    private final TtakPolicyProperties policy;
    private final Clock clock;

    /**
     * T-13 발송 (FR-DLV-01).
     *  - 없거나 남의 주문: 404 SELLER_ORDER_NOT_FOUND
     *  - 이미 같은 택배사·송장으로 발송함: 200 (멱등, 10-2 결정). 발송 시각은 처음 값 그대로
     *  - 그 밖에 결제 완료(PAID)가 아님: 409 SELLER_ORDER_NOT_PAID (다른 송장으로 다시 보내기 포함)
     */
    @Transactional
    public SellerOrderShipResponse ship(long sellerId, long sellerOrderId, Courier courier, String trackingNo) {
        // 잠그고 읽는다: 같은 주문에 동시에 온 두 번째 요청은 여기서 기다렸다가 첫 요청이 바꾼 값을 읽는다 (XML 주석)
        SellerOrder order = sellerOrderMapper.findByIdAndSellerIdForUpdate(sellerOrderId, sellerId)
                .orElseThrow(() -> notFound(sellerOrderId));

        if (order.isShippedWith(courier, trackingNo)) {
            return new SellerOrderShipResponse(sellerOrderId, order.getStatus().name());   // 다시 요청: 바꾸지 않음
        }

        order.ship(courier, trackingNo, LocalDateTime.now(clock));   // PAID가 아니면 409

        if (sellerOrderMapper.ship(order) == 0) {
            // 잠근 행이라 다른 요청이 사이에 바꿀 수 없다. 0이면 잠금이 빠졌거나 데이터가 깨진 것 → 되돌린다
            throw new IllegalStateException("잠근 판매자별 주문의 발송 UPDATE가 0행: sellerOrderId=" + sellerOrderId);
        }
        // 송장번호는 개인정보는 아니지만 로그에 남길 이유가 없어 ID만 남긴다
        log.info("발송 처리: sellerOrderId={}, courier={}", sellerOrderId, courier);
        return new SellerOrderShipResponse(sellerOrderId, order.getStatus().name());
    }

    /**
     * T-14 판매자의 배송 완료 (FR-DLV-02, POL-09).
     *  - 없거나 남의 주문: 404 SELLER_ORDER_NOT_FOUND
     *  - 이미 배송 완료: 200, 처음 값 그대로 (10-3 결정. 관리자가 먼저 처리한 경우도)
     *  - 발송 상태가 아님: 409 SELLER_ORDER_NOT_SHIPPED
     *  - 발송 후 24시간 전: 409 DELIVERY_TOO_EARLY
     */
    @Transactional
    public SellerOrderDeliverResponse deliverBySeller(long sellerId, long sellerOrderId) {
        SellerOrder order = sellerOrderMapper.findByIdAndSellerIdForUpdate(sellerOrderId, sellerId)
                .orElseThrow(() -> notFound(sellerOrderId));
        if (order.isDelivered()) {
            return alreadyDelivered(order);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        order.deliverBySeller(now, deliveryPolicy());
        return saveDelivery(order, now);
    }

    /**
     * T-14 관리자의 배송 완료 (FR-DLV-02, E-05). 발송 상태면 기다리지 않고 바로 처리하고, 같은 트랜잭션에서 작업 기록을 남긴다.
     * 기록 INSERT가 실패하면 배송 완료도 되돌려진다 (POL-36). 이미 배송 완료면 200이고 기록은 다시 남기지 않는다.
     */
    @Transactional
    public SellerOrderDeliverResponse deliverByAdmin(long adminId, long sellerOrderId) {
        SellerOrder order = sellerOrderMapper.findByIdForUpdate(sellerOrderId)
                .orElseThrow(() -> notFound(sellerOrderId));
        if (order.isDelivered()) {
            return alreadyDelivered(order);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        order.deliverByAdmin(now);
        SellerOrderDeliverResponse response = saveDelivery(order, now);

        adminAuditLogMapper.insert(AdminAuditLog.statusChanged(adminId, AdminActionType.SELLER_ORDER_DELIVER,
                AuditTargetType.SELLER_ORDER, sellerOrderId,
                SellerOrderStatus.SHIPPED.name(), SellerOrderStatus.DELIVERED.name(), null, now));
        return response;
    }

    // =================================================================

    /** 배송 완료 저장 + 주문 상품의 자동 구매 확정 예정 시각 (같은 트랜잭션, api.md 4.10) */
    private SellerOrderDeliverResponse saveDelivery(SellerOrder order, LocalDateTime now) {
        long sellerOrderId = order.getSellerOrderId();
        if (sellerOrderMapper.deliver(order) == 0) {
            // 잠근 행이라 사이에 바뀔 수 없다. 0이면 잠금이 빠졌거나 데이터가 깨진 것 → 되돌린다
            throw new IllegalStateException("잠근 판매자별 주문의 배송 완료 UPDATE가 0행: sellerOrderId=" + sellerOrderId);
        }

        LocalDateTime autoConfirmAt = deliveryPolicy().autoConfirmAt(order.getDeliveredAt());
        int scheduled = orderItemMapper.scheduleAutoConfirm(sellerOrderId, autoConfirmAt, now);
        if (scheduled == 0) {
            // 판매자별 주문에는 주문 상품이 최소 하나 있고, P1에는 환불이 없어 모두 ORDERED다 (9-3).
            // 0이면 자동 확정이 영원히 안 되는 주문이 생긴다 → 되돌린다 (P2 환불 때 다시 본다, 10-3 약점 2)
            throw new IllegalStateException("자동 구매 확정을 예약할 주문 상품이 없음: sellerOrderId=" + sellerOrderId);
        }
        log.info("배송 완료: sellerOrderId={}, by={}, 상품 {}개, 자동 확정 {}",
                sellerOrderId, order.getDeliveredByType(), scheduled, autoConfirmAt);
        return new SellerOrderDeliverResponse(sellerOrderId, order.getStatus().name(), order.getDeliveredAt(),
                autoConfirmAt);
    }

    /** 다시 온 요청: 바꾸지 않고 저장된 값을 돌려준다. 자동 확정 시각도 다시 계산하지 않고 읽는다 (그 사이 설정이 바뀌어도 맞게) */
    private SellerOrderDeliverResponse alreadyDelivered(SellerOrder order) {
        return new SellerOrderDeliverResponse(order.getSellerOrderId(), order.getStatus().name(),
                order.getDeliveredAt(), orderItemMapper.findAutoConfirmAt(order.getSellerOrderId()));
    }

    /** 정책 숫자는 설정값에서 (conventions.md 16장). 상태가 없는 작은 객체라 부를 때마다 만든다 */
    private DeliveryPolicy deliveryPolicy() {
        return new DeliveryPolicy(policy.deliveryMinDaysAfterShip(), policy.autoConfirmDays());
    }

    private static BusinessException notFound(long sellerOrderId) {
        return new BusinessException(ErrorCode.SELLER_ORDER_NOT_FOUND, "sellerOrderId=" + sellerOrderId);
    }
}