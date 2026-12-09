package com.ttak.admin.domain;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.money.FeeRate;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 수수료율 등록 규칙 (POL-03, FR-ADM-01, api.md 4.15). 9-0에서 규칙을 다 만들고, 9-7 API는 이걸 부르기만 한다.
 *
 * [규칙을 도메인 객체에 둔 이유] (conventions.md 1장, 5장)
 * 규칙이 서비스의 if문에 흩어지면 DB 없이 테스트할 수 없다.
 * 여기 두면 "5%p 경계", "시작일이 지금과 같을 때" 같은 경계를 단위 테스트로 빠르게 확인한다.
 *
 * [정책 숫자는 받는다] 상한(30%)과 확인 기준(5%p)은 설정값(ttak.policy)이다. 이 객체는 숫자를 모른다.
 *
 * 규칙 (순서대로 검사)
 *   1. 범위:      1 ~ maxBps (FEE_RATE_INVALID, 400)
 *   2. 시작:      지금보다 뒤 (FEE_RATE_START_IN_PAST, 409). 이미 들어간 주문의 요율이 바뀌지 않게
 *   3. 큰 변경:   새 요율이 시작하기 "직전"에 적용되는 요율(예약 요율 포함)과 차이가 기준 이상이면
 *                 confirmLargeChange가 true여야 함 (FEE_RATE_LARGE_CHANGE, 409).
 *                 그 순간 실제로 일어날 변화를 본다 (2026-12-10 결정, 9-7).
 *                 예: 지금 12%, 1/1부터 20% 예약 → 2/1부터 13% 등록은 20% → 13%(7%p)라 확인 필요
 *                 직전 요율이 없으면(새 카테고리의 첫 요율) 비교할 대상이 없어 건너뜀
 *   (같은 시작일 중복은 DB 유니크 uk_fee_rate_active가 막는다: 동시에 두 번 등록해도 하나만 됨)
 */
public class FeeRateRegistrationPolicy {

    private final int maxBps;
    private final int confirmThresholdBps;

    /**
     * @param maxBps              요율 상한 (ttak.policy.fee-rate-max-bps, 3000 = 30%)
     * @param confirmThresholdBps 이만큼 이상 바뀌면 확인 필요 (ttak.policy.fee-rate-confirm-threshold-bps, 500 = 5%p)
     */
    public FeeRateRegistrationPolicy(int maxBps, int confirmThresholdBps) {
        if (maxBps < 1 || confirmThresholdBps < 1) {
            throw new IllegalArgumentException("수수료율 정책 값은 1 이상이어야 합니다");
        }
        this.maxBps = maxBps;
        this.confirmThresholdBps = confirmThresholdBps;
    }

    /**
     * 새 요율을 등록해도 되는지. 안 되면 BusinessException.
     *
     * @param newRateBps         새 요율 (FeeRate로 바꾸기 전 숫자: 0이나 음수도 여기서 400으로 거른다)
     * @param validFrom          적용 시작
     * @param previousRate       새 요율이 시작하기 직전에 적용되는 요율 (FeeRateQueryService.rateJustBefore). 없으면 빈 값
     * @param confirmLargeChange 관리자가 큰 변경을 확인했는지 (화면의 두 번째 요청)
     * @param now                지금 (Clock에서)
     * @return 검사를 통과한 요율 값 객체
     */
    public FeeRate check(int newRateBps, LocalDateTime validFrom, Optional<FeeRate> previousRate,
                         boolean confirmLargeChange, LocalDateTime now) {
        // 1. 범위. FeeRate 생성자는 0%~100%만 보므로, 정책 상한은 여기서 본다
        if (newRateBps < 1 || newRateBps > maxBps) {
            throw new BusinessException(ErrorCode.FEE_RATE_INVALID, "rateBps=" + newRateBps);
        }
        FeeRate newRate = FeeRate.ofBasisPoints(newRateBps);

        // 2. 시작은 지금보다 "뒤". 같은 시각도 안 된다: 그 순간 들어온 주문이 어느 요율인지 애매해진다
        if (!validFrom.isAfter(now)) {
            throw new BusinessException(ErrorCode.FEE_RATE_START_IN_PAST, "validFrom=" + validFrom);
        }

        // 3. 큰 변경 확인. 직전 요율이 없으면(첫 요율) 건너뛴다
        if (previousRate.isPresent() && !confirmLargeChange) {
            int diff = Math.abs(newRate.basisPoints() - previousRate.get().basisPoints());
            if (diff >= confirmThresholdBps) {   // "5%p 이상" → 같을 때도 확인 (POL-03)
                throw new BusinessException(ErrorCode.FEE_RATE_LARGE_CHANGE,
                        "previous=" + previousRate.get().basisPoints() + ", new=" + newRateBps);
            }
        }

        return newRate;
    }
}