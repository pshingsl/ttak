package com.ttak.seller.service;

import com.ttak.common.crypto.AccountNumberCipher;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.seller.domain.AccountNumber;
import com.ttak.seller.domain.Seller;
import com.ttak.seller.domain.SellerAccount;
import com.ttak.seller.domain.SellerStatus;
import com.ttak.seller.dto.MySellerApplicationResponse;
import com.ttak.seller.dto.SellerApplicationRequest;
import com.ttak.seller.dto.SellerApplicationResponse;
import com.ttak.seller.mapper.SellerAccountMapper;
import com.ttak.seller.mapper.SellerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 판매자 신청 (FR-SEL-01, 02, 08, api.md 4.3).
 *
 * [한 트랜잭션으로 묶는 이유]
 * 판매자 행과 계좌 행은 같이 있어야 의미가 있다. 계좌 저장에서 실패했는데 판매자 행만 남으면,
 * "계좌 없는 판매자"가 승인되어 정산을 받을 곳이 없게 된다. 하나라도 실패하면 전부 되돌린다.
 * 사업자번호가 겹쳐 DuplicateKeyException이 나도 전부 되돌려진다 (재신청 때 이전 계좌 끄기까지).
 *
 * [암호화를 트랜잭션 안에서 하는 이유]
 * AES-GCM은 1ms도 안 걸린다. BCrypt(0.1초)처럼 DB 연결을 오래 붙잡지 않는다.
 */
@Service
@RequiredArgsConstructor
public class SellerApplicationService {

    private final SellerMapper sellerMapper;
    private final SellerAccountMapper sellerAccountMapper;
    private final AccountNumberCipher accountNumberCipher;
    private final Clock clock;

    /**
     * 판매자 신청 또는 재신청.
     *
     * @param memberId 토큰에서 꺼낸 회원 ID (URL·본문에서 받지 않음)
     */
    @Transactional
    public SellerApplicationResponse apply(long memberId, SellerApplicationRequest request) {
        LocalDateTime now = LocalDateTime.now(clock);
        Optional<Seller> existing = sellerMapper.findByMemberId(memberId);

        long sellerId = existing.isEmpty()
                ? applyFirstTime(memberId, request, now)
                : reapply(existing.get(), request, now);

        // 여기부터는 처음 신청과 재신청이 같다: 새 계좌를 현재 계좌로 저장
        AccountNumber accountNumber = new AccountNumber(request.account().accountNumber());
        SellerAccount account = SellerAccount.register(
                sellerId,
                request.account().bankCode(),
                accountNumberCipher.encrypt(accountNumber.value()),   // 원문은 여기서만 꺼내 바로 암호화
                accountNumber,
                request.account().accountHolder(),
                now);
        sellerAccountMapper.insert(account);

        return new SellerApplicationResponse(sellerId, SellerStatus.PENDING.name(), account.getAccountNumberMasked());
    }

    /**
     * 내 신청 상태 (api.md 4.3-1). 신청한 적이 없으면 404.
     */
    @Transactional(readOnly = true)
    public MySellerApplicationResponse getMyApplication(long memberId) {
        Seller seller = sellerMapper.findByMemberId(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SELLER_NOT_FOUND, "memberId=" + memberId));

        // 판매자 행은 항상 현재 계좌와 함께 만들어진다 (apply의 트랜잭션). 없으면 데이터가 깨진 것이라 500
        SellerAccount account = sellerAccountMapper.findCurrentBySellerId(seller.getSellerId())
                .orElseThrow(() -> new IllegalStateException("현재 계좌가 없는 판매자: sellerId=" + seller.getSellerId()));

        return new MySellerApplicationResponse(
                seller.getSellerId(),
                seller.getStatus().name(),
                seller.getBusinessNumber(),
                seller.getBusinessName(),
                account.getBankCode(),
                account.getAccountNumberMasked(),
                account.getAccountHolder(),
                seller.getRejectReason());
    }

    /**
     * 처음 신청 (T-70).
     * 같은 회원이 동시에 두 번 처음 신청하면, 둘 다 "없음"을 보고 INSERT한다.
     * 두 번째는 uk_seller_member에 걸려 DuplicateKeyException → GlobalExceptionHandler가 SELLER_ALREADY_APPLIED(409)로 바꾼다.
     */
    private long applyFirstTime(long memberId, SellerApplicationRequest request, LocalDateTime now) {
        Seller seller = Seller.apply(memberId, request.businessNumber(), request.businessName(), now);
        sellerMapper.insert(seller);
        return seller.getSellerId();
    }

    /**
     * 재신청 (T-73). 반려된 경우만.
     * 대기·승인·중지·탈퇴면 409. 탈퇴(WITHDRAWN)한 판매자의 재가입은 P2에서 정한다 (약점 4).
     */
    private long reapply(Seller seller, SellerApplicationRequest request, LocalDateTime now) {
        if (!seller.getStatus().canReapply()) {
            throw new BusinessException(ErrorCode.SELLER_ALREADY_APPLIED,
                    "sellerId=" + seller.getSellerId() + ", status=" + seller.getStatus());
        }

        // 조건부 UPDATE: 반려 상태일 때만 PENDING으로. 0행이면 다른 요청이 먼저 재신청했다
        int updated = sellerMapper.reapply(
                seller.getSellerId(),
                Seller.requireBusinessNumber(request.businessNumber()),
                Seller.requireBusinessName(request.businessName()),
                now);
        if (updated == 0) {
            throw new BusinessException(ErrorCode.SELLER_ALREADY_APPLIED, "sellerId=" + seller.getSellerId());
        }

        // 이전 계좌는 지우지 않고 "이전 계좌"로 남긴다 (ERD seller_account: 이력 보존)
        sellerAccountMapper.deactivateCurrent(seller.getSellerId());
        return seller.getSellerId();
    }
}