package com.ttak.settlement.service;

import com.ttak.IntegrationTest;
import com.ttak.settlement.dto.ConfirmedOrderItem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 정산 항목은 구매 확정과 같은 트랜잭션에서만 만들어진다 (T-30, Propagation.MANDATORY).
 * 이 클래스에는 @Transactional을 붙이지 않는다: "트랜잭션 없이 부르면 막힌다"를 확인하는 테스트라서.
 * DB에 닿기 전에 예외가 나므로 지울 데이터도 없다.
 */
@IntegrationTest
class SettlementItemServiceTransactionTest {

    @Autowired private SettlementItemService settlementItemService;

    @Test
    @DisplayName("[T-30] 트랜잭션 밖에서 부르면 IllegalTransactionStateException (따로 커밋되는 실수를 막음)")
    void requiresCallerTransaction() {
        ConfirmedOrderItem confirmed = new ConfirmedOrderItem(1L, 1L, 1L, 10_000, 1_200, 3_000,
                LocalDateTime.of(2026, 12, 11, 10, 0));

        assertThatThrownBy(() -> settlementItemService.recordConfirmation(confirmed))
                .isInstanceOf(IllegalTransactionStateException.class);
    }
}