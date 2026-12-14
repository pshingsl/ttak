package com.ttak.payout.mapper;

import com.ttak.payout.domain.Payout;
import com.ttak.payout.domain.PayoutStatus;
import com.ttak.payout.dto.PayoutRow;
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

    /** 판매자의 지급 대기·보내는 중(READY, IN_PROGRESS) 지급 중 가장 이른 지급일. 없으면 null (#12 12-5 결정) */
    LocalDate findEarliestUpcomingPayoutDate(@Param("sellerId") long sellerId);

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

    // ----- 관리자 조회 (api.md 4.16, #12 12-5). 화면 목록이라 OFFSET 페이지 (처리 대상 읽기가 아님) -----

    /** 지급 목록. sellerId·status·지급일 범위는 null이면 조건 없음. 지급일이 늦은 것부터, 같으면 지급 ID 큰 것부터 */
    List<PayoutRow> findRows(@Param("sellerId") Long sellerId, @Param("status") PayoutStatus status,
                             @Param("dateFrom") LocalDate dateFrom, @Param("dateTo") LocalDate dateTo,
                             @Param("size") int size, @Param("offset") long offset);

    long countRows(@Param("sellerId") Long sellerId, @Param("status") PayoutStatus status,
                   @Param("dateFrom") LocalDate dateFrom, @Param("dateTo") LocalDate dateTo);

    /** 지급 한 건 (상세) */
    Optional<PayoutRow> findRow(@Param("payoutId") long payoutId);
}