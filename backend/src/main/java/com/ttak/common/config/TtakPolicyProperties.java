package com.ttak.common.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 정책에 나오는 숫자를 설정 파일에서 받는다 (conventions.md 16장).
 * 코드에 7일, 30% 같은 숫자를 직접 쓰지 않고 이 객체에서 꺼내 쓴다.
 * 값이 없거나 범위를 벗어나면 서버가 켜지지 않는다.
 */
@Validated
@ConfigurationProperties(prefix = "ttak.policy")
public record TtakPolicyProperties(

        /** 정산 주기 (POL-14) */
        @NotNull
        SettlementCycle settlementCycle,

        /** 배송 완료 날짜 + 며칠 00:00에 자동 구매 확정하는지 (POL-09) */
        @NotNull @Min(1)
        Integer autoConfirmDays,

        /** 발송 후 며칠이 지나야 판매자가 배송 완료 처리를 할 수 있는지 (POL-09) */
        @NotNull @Min(0)
        Integer deliveryMinDaysAfterShip,

        /** 지급 최대 시도 횟수 (POL-20) */
        @NotNull @Min(1)
        Integer payoutMaxAttempts,

        /** 수수료 부가세율, bps. 0으로 시작하고 10%로 바꿀 때 1000 (POL-06) */
        @NotNull @Min(0) @Max(10_000)
        Integer feeVatRateBps,

        /** 수수료율 상한, bps (POL-03) */
        @NotNull @Min(1) @Max(10_000)
        Integer feeRateMaxBps,

        /** 현재 요율과 이만큼 이상 차이 나면 한 번 더 확인, bps (POL-03) */
        @NotNull @Min(1)
        Integer feeRateConfirmThresholdBps,

        /**
         * 장바구니에 담을 수 있는 상품 종류 수 (conventions.md 9장 입력값 범위, 9-2).
         * 상한이 없으면 스크립트로 수만 개를 담아 장바구니 조회를 무겁게 만들 수 있다
         */
        @NotNull @Min(1)
        Integer cartMaxItems

) {
}