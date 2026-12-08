package com.ttak.seller.mapper;

import com.ttak.seller.domain.Seller;
import com.ttak.seller.domain.SellerStatus;
import com.ttak.seller.dto.AdminSellerApplicationItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** seller 테이블 SQL. SQL은 resources/mapper/seller/SellerMapper.xml */
@Mapper
public interface SellerMapper {

    /**
     * 처음 신청. 저장 후 sellerId가 채워진다.
     * 이미 판매자 행이 있으면 uk_seller_member, 사업자번호가 겹치면 uk_seller_active_business_number로 DuplicateKeyException.
     */
    void insert(Seller seller);

    /** 회원의 판매자 행 (회원 한 명은 판매자 하나, uk_seller_member) */
    Optional<Seller> findByMemberId(@Param("memberId") long memberId);

    /**
     * 반려된 판매자의 재신청 (T-73). 반려 상태일 때만 바꾼다.
     *
     * @return 바뀐 행 수. 0이면 그 사이에 다른 요청이 먼저 바꿨다 (동시 재신청)
     */
    int reapply(@Param("sellerId") long sellerId,
                @Param("businessNumber") String businessNumber,
                @Param("businessName") String businessName,
                @Param("now") LocalDateTime now);

    /** 승인 (T-71). 승인 대기일 때만. @return 바뀐 행 수 (0이면 없거나 대기가 아님) */
    int approve(@Param("sellerId") long sellerId, @Param("adminId") long adminId, @Param("now") LocalDateTime now);

    /** 반려 (T-72). 승인 대기일 때만. @return 바뀐 행 수 */
    int reject(@Param("sellerId") long sellerId, @Param("adminId") long adminId,
               @Param("reason") String reason, @Param("now") LocalDateTime now);

    /** 0행일 때 "없음(404)"과 "대기 아님(409)"을 구분하려고 */
    boolean existsById(@Param("sellerId") long sellerId);

    /** 관리자 신청 목록. 현재 계좌의 가린 값을 함께 읽는다 */
    List<AdminSellerApplicationItem> findApplicationsByStatus(@Param("status") SellerStatus status,
                                                              @Param("size") int size,
                                                              @Param("offset") long offset);

    long countByStatus(@Param("status") SellerStatus status);

    /** 판매자 ID로 찾는다. 인터셉터가 확인한 sellerId로 판매자 정보를 읽을 때 */
    Optional<Seller> findById(@Param("sellerId") long sellerId);

    /** 판매자의 회원 아이디. 데모 판매자인지 확인할 때 (S-10). 카카오 회원(P2)은 null */
    Optional<String> findLoginIdBySellerId(@Param("sellerId") long sellerId);
}