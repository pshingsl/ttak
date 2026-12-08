package com.ttak.seller.domain;

import lombok.Getter;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 판매자 정산 계좌 (ERD seller_account). 계좌를 바꾸면 행을 고치지 않고 새 행을 추가한다.
 *
 * [계좌번호 원문이 이 객체에 없다]
 * 암호문(accountNumberEnc)과 가린 값(accountNumberMasked)만 있다. 원문은 AccountNumber로 받아서,
 * 서비스가 암호화한 결과만 넘긴다. 그래서 이 객체를 어디에 찍어도 원문이 나가지 않는다.
 *
 * @Getter의 getAccountNumberEnc()는 byte[]를 그대로 돌려준다. 받은 쪽이 고치면 이 객체도 바뀌지만,
 * 저장(매퍼)과 복호화(지급)에서만 읽기 때문에 받아들인다.
 */
@Getter
public class SellerAccount {

    /** 현재 계좌 표시 (ERD: 현재면 1, 이전이면 NULL) */
    private static final int ACTIVE = 1;
    private static final int ACCOUNT_HOLDER_MAX = 50;   // DB VARCHAR(50)

    private Long sellerAccountId;
    private Long sellerId;
    private String bankCode;
    private byte[] accountNumberEnc;
    private String accountNumberMasked;
    private String accountHolder;
    private Integer activeFlag;
    private LocalDateTime createdAt;

    /** MyBatis 전용 */
    private SellerAccount() {
    }

    /**
     * 새 현재 계좌를 만든다. 저장하기 전에, 이전 현재 계좌의 active_flag를 NULL로 바꿔야 한다
     * (안 바꾸면 uk_seller_account_active에 걸린다).
     *
     * @param encrypted AccountNumberCipher.encrypt 결과
     * @param accountNumber 가린 값을 만드는 데만 쓴다. 원문은 이 객체에 남기지 않는다
     */
    public static SellerAccount register(long sellerId, String bankCode, byte[] encrypted,
                                         AccountNumber accountNumber, String accountHolder, LocalDateTime now) {
        SellerAccount account = new SellerAccount();
        account.sellerId = sellerId;
        account.bankCode = Objects.requireNonNull(bankCode, "bankCode");
        account.accountNumberEnc = Objects.requireNonNull(encrypted, "encrypted");
        account.accountNumberMasked = accountNumber.masked();
        if (accountHolder == null || accountHolder.isBlank() || accountHolder.length() > ACCOUNT_HOLDER_MAX) {
            throw new IllegalArgumentException("accountHolder는 1~" + ACCOUNT_HOLDER_MAX + "자여야 합니다");
        }
        account.accountHolder = accountHolder;
        account.activeFlag = ACTIVE;
        account.createdAt = Objects.requireNonNull(now, "now");
        return account;
    }
}