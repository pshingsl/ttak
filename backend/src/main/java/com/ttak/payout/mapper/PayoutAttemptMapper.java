package com.ttak.payout.mapper;

import com.ttak.payout.domain.PayoutAttempt;
import com.ttak.payout.domain.PayoutAttemptStatus;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** payout_attempt 테이블 SQL. SQL은 resources/mapper/payout/PayoutAttemptMapper.xml */
@Mapper
public interface PayoutAttemptMapper {

    /** T-60 새 시도. 같은 번호·같은 키면 uk_payout_attempt_no·uk_payout_attempt_idempotency_key 위반 */
    void insert(PayoutAttempt attempt);

    /** 지급의 시도 목록, 시도 번호 순서 (uk_payout_attempt_no로 읽음) */
    List<PayoutAttempt> findByPayoutId(@Param("payoutId") long payoutId);

    /** 결과 기록 (T-61 ~ T-63). expectedStatus인 행만 바뀐다. @return 바뀐 행 수 */
    int updateResult(@Param("attempt") PayoutAttempt attempt, @Param("expectedStatus") PayoutAttemptStatus expectedStatus);
}