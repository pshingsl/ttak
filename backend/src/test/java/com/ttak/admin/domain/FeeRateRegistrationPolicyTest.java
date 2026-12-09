package com.ttak.admin.domain;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.money.FeeRate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 수수료율 등록 규칙 (POL-03, FR-ADM-01). 정책 값은 설정과 같게: 상한 3000, 확인 기준 500 */
class FeeRateRegistrationPolicyTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 9, 10, 0, 0);
    private static final LocalDateTime TOMORROW = NOW.plusDays(1);
    private static final Optional<FeeRate> CURRENT_12_PERCENT = Optional.of(FeeRate.ofBasisPoints(1200));

    private final FeeRateRegistrationPolicy policy = new FeeRateRegistrationPolicy(3000, 500);

    // ---- 1. 범위 ----

    @Test
    @DisplayName("[POL-03] 1bps(0.01%)와 3000bps(30%)는 등록할 수 있다 (경계 안쪽)")
    void rangeBoundariesPass() {
        assertThat(policy.check(1, TOMORROW, Optional.empty(), false, NOW).basisPoints()).isEqualTo(1);
        assertThat(policy.check(3000, TOMORROW, Optional.empty(), false, NOW).basisPoints()).isEqualTo(3000);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -100, 3001, 10000})
    @DisplayName("[POL-03] 0 이하, 30% 초과는 FEE_RATE_INVALID")
    void outOfRangeIsInvalid(int bps) {
        assertError(() -> policy.check(bps, TOMORROW, Optional.empty(), false, NOW), ErrorCode.FEE_RATE_INVALID);
    }

    // ---- 2. 시작 시각 ----

    @Test
    @DisplayName("[POL-03] 시작이 지금과 같거나 과거면 FEE_RATE_START_IN_PAST, 1초 뒤면 통과")
    void startMustBeAfterNow() {
        assertError(() -> policy.check(1200, NOW, Optional.empty(), false, NOW), ErrorCode.FEE_RATE_START_IN_PAST);
        assertError(() -> policy.check(1200, NOW.minusDays(1), Optional.empty(), false, NOW),
                ErrorCode.FEE_RATE_START_IN_PAST);

        assertThat(policy.check(1200, NOW.plusSeconds(1), Optional.empty(), false, NOW)).isNotNull();
    }

    // ---- 3. 큰 변경 확인 ----

    @Test
    @DisplayName("[POL-03] 현재 12%에서 17%(차이 5%p 정확히)는 확인이 필요하다 (\"이상\")")
    void exactlyThresholdNeedsConfirm() {
        assertError(() -> policy.check(1700, TOMORROW, CURRENT_12_PERCENT, false, NOW), ErrorCode.FEE_RATE_LARGE_CHANGE);
    }

    @Test
    @DisplayName("[POL-03] 4.99%p 차이는 확인 없이 통과")
    void belowThresholdPasses() {
        assertThat(policy.check(1699, TOMORROW, CURRENT_12_PERCENT, false, NOW).basisPoints()).isEqualTo(1699);
    }

    @Test
    @DisplayName("[POL-03] 내리는 쪽도 같다: 12% → 7%는 확인 필요")
    void decreaseAlsoNeedsConfirm() {
        assertError(() -> policy.check(700, TOMORROW, CURRENT_12_PERCENT, false, NOW), ErrorCode.FEE_RATE_LARGE_CHANGE);
    }

    @Test
    @DisplayName("[POL-03] 확인(confirmLargeChange = true)하면 큰 변경도 통과")
    void confirmedLargeChangePasses() {
        assertThat(policy.check(2500, TOMORROW, CURRENT_12_PERCENT, true, NOW).basisPoints()).isEqualTo(2500);
    }

    @Test
    @DisplayName("[9-0 첫 요율] 지금 유효한 요율이 없으면(새 카테고리) 비교 대상이 없어 확인을 건너뛴다")
    void firstRateSkipsLargeChangeCheck() {
        // 카테고리 추가 기능이 생기면 이 테스트가 "첫 요율 규칙"을 알려준다
        assertThat(policy.check(3000, TOMORROW, Optional.empty(), false, NOW).basisPoints()).isEqualTo(3000);
    }

    @Test
    @DisplayName("[conventions 8장] 오류 메시지(ErrorCode)에 정책 숫자가 없다")
    void messagesHaveNoPolicyNumbers() {
        assertThat(ErrorCode.FEE_RATE_INVALID.getMessage()).doesNotContain("30", "3000");
        assertThat(ErrorCode.FEE_RATE_LARGE_CHANGE.getMessage()).doesNotContain("5", "500");
    }

    private static void assertError(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(expected);
    }
}