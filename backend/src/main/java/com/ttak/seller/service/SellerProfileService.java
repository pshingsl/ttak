package com.ttak.seller.service;

import com.ttak.seller.domain.Seller;
import com.ttak.seller.domain.SellerAccount;
import com.ttak.seller.dto.SellerProfileResponse;
import com.ttak.seller.mapper.SellerAccountMapper;
import com.ttak.seller.mapper.SellerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 판매자 정보 (api.md 4.3-2).
 * sellerId를 받는다. memberId가 아니다: 판매자 API의 서비스는 인터셉터가 확인한 sellerId로 일한다 (conventions.md 9장).
 */
@Service
@RequiredArgsConstructor
public class SellerProfileService {

    private final SellerMapper sellerMapper;
    private final SellerAccountMapper sellerAccountMapper;

    @Transactional(readOnly = true)
    public SellerProfileResponse getProfile(long sellerId) {
        // 인터셉터가 방금 확인한 판매자라 없을 수 없다. 없으면 데이터가 깨진 것이라 500
        Seller seller = sellerMapper.findById(sellerId)
                .orElseThrow(() -> new IllegalStateException("인터셉터를 통과한 판매자가 없음: sellerId=" + sellerId));
        SellerAccount account = sellerAccountMapper.findCurrentBySellerId(sellerId)
                .orElseThrow(() -> new IllegalStateException("현재 계좌가 없는 판매자: sellerId=" + sellerId));

        return new SellerProfileResponse(
                seller.getSellerId(),
                seller.getStatus().name(),
                seller.getBusinessNumber(),
                seller.getBusinessName(),
                seller.getApprovedAt(),
                account.getBankCode(),
                account.getAccountNumberMasked(),
                account.getAccountHolder());
    }
}