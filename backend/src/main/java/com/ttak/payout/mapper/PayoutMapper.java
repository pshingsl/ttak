package com.ttak.payout.mapper;

import com.ttak.payout.domain.Payout;
import com.ttak.payout.domain.PayoutStatus;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** payout 테이블 SQL. SQL은 resources/mapper/payout/PayoutMapper.xml */
@Mapper
public interface PayoutMapper {

    /** 지급 대기 저장. 같은 정산의 지급이 이미 있으면 uk_payout_settlement 위반 */
    void insert(Payout payout);

    /** 판매자의 지급 대기(READY) 지급 중 가장 이른 지급일. 없으면 null */
    LocalDate findEarliestReadyPayoutDate(@Param("sellerId") long sellerId);

    /** 지급 한 건을 읽으면서 잠근다 (같은 지급을 두 실행이 동시에 처리하지 않게) */
    Optional<Payout> findForUpdate(@Param("payoutId") long payoutId);

    /** 상태 전이 (T-51, T-53, T-54). expectedStatus인 행만 바뀐다. @return 바뀐 행 수 */
    int updateStatus(@Param("payout") Payout payout, @Param("expectedStatus") PayoutStatus expectedStatus);


    /**
     * 지급 배치 대상 (READY, IN_PROGRESS, payout_date ≤ payoutDate). 지급 ID 순서로 afterPayoutId 다음부터 limit개.
     * 처리하면 PAID 등으로 빠지므로 마지막 ID 다음부터 읽는다 (conventions.md 17장)
     */
    List<Long> findDuePayoutIds(@Param("payoutDate") LocalDate payoutDate, @Param("afterPayoutId") long afterPayoutId,
                                @Param("limit") int limit);
}