package com.ttak.order.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.order.domain.Courier;
import com.ttak.order.domain.SellerOrder;
import com.ttak.order.dto.SellerOrderShipResponse;
import com.ttak.order.mapper.SellerOrderMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 판매자의 주문 처리 (api.md 4.9 발송, 4.10 배송 완료는 10-3에서 추가). 판매자별 주문의 상태를 바꾼다.
 *
 * [흐름] 잠그고 읽기 → 규칙 판단(domain) → 조건부 UPDATE → 바뀐 행 수 확인. 외부 호출이 없어 트랜잭션 하나로 끝난다.
 */
@Service
@RequiredArgsConstructor
public class SellerOrderService {

    private static final Logger log = LoggerFactory.getLogger(SellerOrderService.class);

    private final SellerOrderMapper sellerOrderMapper;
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
                .orElseThrow(() -> new BusinessException(ErrorCode.SELLER_ORDER_NOT_FOUND,
                        "sellerOrderId=" + sellerOrderId));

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
}