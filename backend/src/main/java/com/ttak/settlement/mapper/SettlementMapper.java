package com.ttak.settlement.mapper;

import com.ttak.settlement.domain.Settlement;
import com.ttak.settlement.domain.SettlementStatus;
import com.ttak.settlement.dto.SettlementPayoutAccount;
import com.ttak.settlement.dto.SettlementAccountView;
import com.ttak.settlement.dto.SettlementRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** settlement 테이블 SQL. SQL은 resources/mapper/settlement/SettlementMapper.xml */
@Mapper
public interface SettlementMapper {

    /** 1차 확정 정산 저장 (PENDING). 같은 판매자·같은 기간이 있으면 uk_settlement_seller_period 위반 */
    void insert(Settlement settlement);

    /** 이 판매자의 이 기간 정산이 이미 있는가 (1차 확정을 다시 실행했을 때 건너뛰려고) */
    boolean existsBySellerAndPeriod(@Param("sellerId") long sellerId, @Param("periodStart") LocalDateTime periodStart);


    /**
     * 2차 확정 대상 판매자: 이 기간의 PENDING 정산을 가진 판매자를 afterSellerId 다음부터 순서대로 limit명.
     * 처리하면 PENDING에서 빠지므로 마지막 판매자 다음부터 읽는다 (conventions.md 17장)
     */
    List<Long> findPendingSellerIds(@Param("periodStart") LocalDateTime periodStart,
                                    @Param("afterSellerId") long afterSellerId, @Param("limit") int limit);

    /** 판매자의 이 기간 정산을 읽으면서 잠근다 (2차 확정을 두 실행이 동시에 해도 한쪽만) */
    Optional<Settlement> findBySellerAndPeriodForUpdate(@Param("sellerId") long sellerId,
                                                        @Param("periodStart") LocalDateTime periodStart);

    /** T-41. PENDING인 행만 바뀐다. @return 바뀐 행 수 */
    int secondConfirm(Settlement settlement);


    /** 정산 한 건을 읽으면서 잠근다 (지급 완료 T-44) */
    Optional<Settlement> findByIdForUpdate(@Param("settlementId") long settlementId);

    /** 상태만 바꾼다 (T-44). expectedStatus인 행만 바뀐다. @return 바뀐 행 수 */
    int updateStatus(@Param("settlement") Settlement settlement, @Param("expectedStatus") SettlementStatus expectedStatus);

    /** 지급에 쓸 고정 계좌 (2차 확정 때 복사한 것). CONFIRMED·PAID 정산만 */
    Optional<SettlementPayoutAccount> findPayoutAccount(@Param("settlementId") long settlementId);

    /** 관리자 지급 상세에 보여줄 고정 계좌 (은행 코드, 가린 계좌번호, 예금주). 2차 확정이 끝난 정산만 */
    Optional<SettlementAccountView> findAccountView(@Param("settlementId") long settlementId);

    // =================================================================
    // 조회 (11-3, FR-STL-10). 화면 목록이라 OFFSET 쪽 나누기를 쓴다 (처리하면서 읽는 배치가 아님)
    // =================================================================

    /**
     * 정산 목록. 조건이 null이면 그 조건 없이. 기간 시작이 늦은 정산부터, 같으면 판매자 ID 순서.
     * @param sellerId 판매자 화면은 자기 ID, 관리자 화면은 null(전체) 또는 고른 판매자
     * @param periodFrom periodTo와 함께 null이거나 함께 값 (SettlementSearchRange)
     */
    List<SettlementRow> findRows(@Param("sellerId") Long sellerId, @Param("status") SettlementStatus status,
                                 @Param("periodFrom") LocalDateTime periodFrom, @Param("periodTo") LocalDateTime periodTo,
                                 @Param("size") int size, @Param("offset") long offset);

    long countRows(@Param("sellerId") Long sellerId, @Param("status") SettlementStatus status,
                   @Param("periodFrom") LocalDateTime periodFrom, @Param("periodTo") LocalDateTime periodTo);

    /**
     * 정산 한 건. sellerId가 있으면 그 판매자의 정산일 때만 (남의 정산은 없는 것과 같게, 404)
     * @param sellerId 판매자 화면은 자기 ID, 관리자 화면은 null
     */
    Optional<SettlementRow> findRow(@Param("settlementId") long settlementId, @Param("sellerId") Long sellerId);

    /** 판매자의 가장 최근 정산 (기간 시작이 가장 늦은 것, 상태 무관) */
    Optional<SettlementRow> findLatestRow(@Param("sellerId") long sellerId);
}