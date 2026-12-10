package com.ttak.order.domain;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 배송 완료 규칙 (POL-09). 숫자는 설정값(ttak.policy)에서 받아 만든다 → 도메인은 Spring을 모른다.
 * (FeeRateRegistrationPolicy와 같은 방식: 서비스가 TtakPolicyProperties로 만들어 넘긴다)
 *
 * @param minDaysAfterShip 판매자가 배송 완료를 누르려면 발송 후 지나야 하는 일 수 (1 = 24시간, 10-3 결정)
 * @param autoConfirmDays  배송 완료 날짜 + 며칠의 00:00에 자동 구매 확정하는지
 */
public record DeliveryPolicy(int minDaysAfterShip, int autoConfirmDays) {

    public DeliveryPolicy {
        if (minDaysAfterShip < 0 || autoConfirmDays < 1) {
            throw new IllegalArgumentException("배송 정책 값이 올바르지 않습니다: " + minDaysAfterShip + ", " + autoConfirmDays);
        }
    }

    /**
     * 판매자가 지금 배송 완료를 누를 수 있는지 (POL-09). 시각 기준 24시간 단위 (10-3 결정).
     * 예: 12/10 09:00:00 발송 → 12/11 08:59:59까지 409 DELIVERY_TOO_EARLY, 12/11 09:00:00부터 가능.
     * "다음 날 00:00부터"로 세면 23:59 발송 후 1분 만에 누를 수 있어서, 정책 목적(바로 누르지 못하게)에 어긋난다.
     *
     * [plusDays가 24시간과 같은 이유] 서울 시간대는 서머타임이 없어서 하루가 항상 24시간이다 (POL-13)
     */
    public void checkSellerCanDeliver(LocalDateTime shippedAt, LocalDateTime now) {
        Objects.requireNonNull(shippedAt, "shippedAt");
        Objects.requireNonNull(now, "now");
        LocalDateTime allowedFrom = shippedAt.plusDays(minDaysAfterShip);
        if (now.isBefore(allowedFrom)) {
            // 로그용 detail에는 시각만 (에러 메시지에 정책 숫자를 쓰지 않는다, conventions.md 8장)
            throw new BusinessException(ErrorCode.DELIVERY_TOO_EARLY,
                    "shippedAt=" + shippedAt + ", allowedFrom=" + allowedFrom);
        }
    }

    /**
     * 자동 구매 확정 예정 시각 = 배송 완료 "날짜" + autoConfirmDays일의 00:00 (POL-09 표).
     * 11/26 00:00, 15:00, 23:59:59 배송 완료 → 모두 12/3 00:00. 시각은 버리고 날짜로만 센다.
     */
    public LocalDateTime autoConfirmAt(LocalDateTime deliveredAt) {
        Objects.requireNonNull(deliveredAt, "deliveredAt");
        return deliveredAt.toLocalDate().plusDays(autoConfirmDays).atStartOfDay();
    }
}