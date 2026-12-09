package com.ttak.admin.service;

import com.ttak.admin.mapper.FeeRateMapper;
import com.ttak.common.money.FeeRate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 수수료율 조회. 주문(order)이 "이 카테고리의 지금 요율"을 물어볼 때 이 서비스를 부른다.
 * 다른 기능의 매퍼를 직접 쓰지 않는다 (conventions.md 1장 의존 방향).
 *
 * [@Transactional이 없는 이유]
 * 주문 생성 트랜잭션 안에서 불린다. 따로 트랜잭션을 열 필요가 없고, 조회 한 번이라 묶을 다른 작업도 없다.
 */
@Service
@RequiredArgsConstructor
public class FeeRateQueryService {

    private final FeeRateMapper feeRateMapper;

    /**
     * 그 시각에 유효한 요율. 주문 시점 요율을 order_item에 복사할 때 쓴다 (POL-05, 9-3).
     *
     * @throws IllegalStateException 요율이 없는 카테고리 (500).
     *         P1은 카테고리 3개 모두 초기 요율이 있어서 생기지 않는다. 생기면 설정·데이터 문제라 사용자 잘못이 아니다.
     *         카테고리 추가 기능이 생기면 "카테고리와 첫 요율을 같이 만든다"로 막는다 (9-0 약점 3)
     */
    public FeeRate rateAt(long categoryId, LocalDateTime at) {
        return feeRateMapper.findRateAt(categoryId, at)
                .orElseThrow(() -> new IllegalStateException(
                        "유효한 수수료율이 없는 카테고리: categoryId=" + categoryId + ", at=" + at));
    }

    /** 지금 유효한 요율. 없으면 빈 값. 관리자 등록의 5%p 비교에 쓴다 (9-7) */
    public Optional<FeeRate> currentRate(long categoryId, LocalDateTime now) {
        return feeRateMapper.findRateAt(categoryId, now);
    }

    /**
     * 새 요율이 시작하기 직전에 적용되는 요율 (9-7 5%p 비교, POL-03 2026-12-10 결정). 예약 요율도 포함한다.
     * DATETIME은 초 단위라 "1초 전" = 바로 직전 순간이다.
     * 같은 시각에 시작하는 요율은 보지 않는다: 그건 중복 등록이라 uk_fee_rate_active가 막는다
     */
    public Optional<FeeRate> rateJustBefore(long categoryId, LocalDateTime validFrom) {
        return feeRateMapper.findRateAt(categoryId, validFrom.minusSeconds(1));
    }
}