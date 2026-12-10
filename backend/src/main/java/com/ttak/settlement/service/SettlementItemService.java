package com.ttak.settlement.service;

import com.ttak.common.config.TtakPolicyProperties;
import com.ttak.common.money.FeeRate;
import com.ttak.common.money.FeeVatRate;
import com.ttak.common.money.Money;
import com.ttak.settlement.domain.SettlementItem;
import com.ttak.settlement.domain.SettlementPeriodPolicy;
import com.ttak.settlement.dto.ConfirmedOrderItem;
import com.ttak.settlement.mapper.SettlementItemMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 정산 항목 만들기 (T-30). 구매 확정(order 기능)이 부른다.
 */
@Service
@RequiredArgsConstructor
public class SettlementItemService {

    private static final Logger log = LoggerFactory.getLogger(SettlementItemService.class);

    private final SettlementItemMapper settlementItemMapper;
    private final TtakPolicyProperties policy;
    private final Clock clock;

    /**
     * 구매 확정된 주문 상품의 판매 항목과 (배송비가 있으면) 배송비 항목을 만든다 (FR-CNF-05, POL-04, POL-06, POL-07, POL-14).
     *
     * [Propagation.MANDATORY] 부르는 쪽 트랜잭션 안에서만 실행된다. 트랜잭션 없이 부르면 바로 예외.
     * 구매 확정과 정산 항목은 같은 트랜잭션이어야 해서(T-30), "따로 커밋되는 실수"를 코드가 막는다.
     *
     * [배송비 항목의 동시성] 부르는 쪽이 판매자별 주문 행을 잠근 상태여야 한다 (SettlementItemMapper.xml 주석)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordConfirmation(ConfirmedOrderItem confirmed) {
        LocalDateTime now = LocalDateTime.now(clock);
        // 원래 속한 정산 기간 (POL-14). 판매·배송비 항목 모두 이 상품의 확정 시각 기준
        LocalDateTime periodStart = periodPolicy().periodStartOf(confirmed.confirmedAt());

        settlementItemMapper.insertSale(SettlementItem.forSale(
                confirmed.sellerId(), confirmed.orderItemId(), Money.of(confirmed.saleAmount()),
                FeeRate.ofBasisPoints(confirmed.feeRateBps()), new FeeVatRate(policy.feeVatRateBps()),
                confirmed.confirmedAt(), periodStart, now));

        Money shippingFee = Money.of(confirmed.shippingFee());
        if (shippingFee.isPositive()) {   // 무료배송이면 배송비 항목 없음 (10-4 결정)
            // 판매자별 주문의 첫 확정이면 만들어지고, 이미 있으면 아무것도 하지 않는다 (POL-07)
            settlementItemMapper.insertShippingFeeIfAbsent(SettlementItem.forShippingFee(
                    confirmed.sellerId(), confirmed.sellerOrderId(), shippingFee,
                    confirmed.confirmedAt(), periodStart, now));
        }
        log.info("정산 항목 생성: orderItemId={}, sellerOrderId={}, 기간 시작 {}",
                confirmed.orderItemId(), confirmed.sellerOrderId(), periodStart);
    }

    /** 정책 값은 설정에서 (conventions.md 16장) */
    private SettlementPeriodPolicy periodPolicy() {
        return new SettlementPeriodPolicy(policy.settlementCycle());
    }
}