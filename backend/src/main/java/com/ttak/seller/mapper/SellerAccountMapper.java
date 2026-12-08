package com.ttak.seller.mapper;

import com.ttak.seller.domain.SellerAccount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.Optional;

/** seller_account 테이블 SQL. SQL은 resources/mapper/seller/SellerAccountMapper.xml */
@Mapper
public interface SellerAccountMapper {

    /** 새 현재 계좌 저장. 판매자에게 현재 계좌가 이미 있으면 uk_seller_account_active로 DuplicateKeyException */
    void insert(SellerAccount account);

    /** 현재 계좌를 이전 계좌로 바꾼다 (active_flag 1 → NULL). 새 계좌를 넣기 직전에 부른다 */
    int deactivateCurrent(@Param("sellerId") long sellerId);

    /** 현재 계좌 */
    Optional<SellerAccount> findCurrentBySellerId(@Param("sellerId") long sellerId);
}