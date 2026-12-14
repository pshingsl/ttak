package com.ttak.seller.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.seller.domain.SellerAccount;
import com.ttak.seller.dto.SettlementAccountSnapshot;
import com.ttak.seller.mapper.SellerAccountMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 다른 기능이 판매자 계좌를 읽는 창구 (CLAUDE.md: 다른 기능의 mapper를 직접 쓰지 않고 그 기능의 service를 부른다).
 */
@Service
@RequiredArgsConstructor
public class SellerAccountQueryService {

    private final SellerAccountMapper sellerAccountMapper;

    /**
     * 판매자의 현재 정산 계좌 (2차 확정의 계좌 고정, POL-17).
     * 없으면 404 SELLER_ACCOUNT_NOT_FOUND. P1에서는 입점 신청 때 계좌가 필수라 생기지 않는다 (P2: 보류 NO_ACCOUNT, POL-24)
     */
    @Transactional(readOnly = true)
    public SettlementAccountSnapshot getSettlementAccount(long sellerId) {
        SellerAccount account = sellerAccountMapper.findCurrentBySellerId(sellerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SELLER_ACCOUNT_NOT_FOUND, "sellerId=" + sellerId));
        return new SettlementAccountSnapshot(account.getBankCode(), account.getAccountNumberEnc(),
                account.getAccountNumberMasked(), account.getAccountHolder());
    }
}