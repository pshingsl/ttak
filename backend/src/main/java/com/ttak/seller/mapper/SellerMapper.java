package com.ttak.seller.mapper;

import com.ttak.seller.domain.Seller;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.time.LocalDateTime;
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
}