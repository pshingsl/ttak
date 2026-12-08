package com.ttak.seller.domain;

import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 판매자 (ERD seller). Member와 같은 규칙: private 생성자, 생성 메서드로만 만듦, Spring·MyBatis를 모름.
 *
 * 상태를 바꾸는 메서드(승인, 반려, 재신청)를 여기 두지 않은 이유:
 * 상태 변경은 "지금 이 상태일 때만" 바꾸는 조건부 UPDATE로 한다 (동시에 두 요청이 와도 하나만 성공하게).
 * 객체를 읽어서 고친 뒤 저장하는 방식은, 읽은 뒤 다른 요청이 먼저 바꾸면 그걸 덮어쓴다.
 * 그래서 규칙(어떤 상태에서 바꿀 수 있나)은 SellerStatus와 매퍼의 WHERE 조건에 있다.
 */
@Getter
public class Seller {

    /**
     * 사업자번호: 숫자 정확히 10자리 (POL-26). DB의 ck_seller_business_number와 같은 규칙.
     * 요청 DTO의 @Pattern도 이 상수를 쓴다.
     */
    public static final String BUSINESS_NUMBER_REGEX = "^[0-9]{10}$";
    private static final Pattern BUSINESS_NUMBER = Pattern.compile(BUSINESS_NUMBER_REGEX);
    private static final int BUSINESS_NAME_MAX = 100;   // DB VARCHAR(100)

    private Long sellerId;
    private Long memberId;
    private String businessNumber;
    private String businessName;
    private SellerStatus status;
    private LocalDateTime approvedAt;
    private String rejectReason;
    private Long reviewedBy;
    private LocalDateTime reviewedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** MyBatis 전용 */
    private Seller() {
    }

    /**
     * 처음 판매자 신청 (T-70). 상태는 승인 대기(PENDING).
     * 사업자번호가 다른 판매자와 겹치는지는 여기서 모른다. DB 유니크(uk_seller_active_business_number)가 막는다.
     */
    public static Seller apply(long memberId, String businessNumber, String businessName, LocalDateTime now) {
        Seller seller = new Seller();
        seller.memberId = memberId;
        seller.businessNumber = requireBusinessNumber(businessNumber);
        seller.businessName = requireBusinessName(businessName);
        seller.status = SellerStatus.PENDING;
        seller.createdAt = Objects.requireNonNull(now, "now");
        seller.updatedAt = now;
        return seller;
    }

    /** 재신청할 때도 같은 규칙으로 검사하려고 public static으로 둔다 (SellerApplicationService) */
    public static String requireBusinessNumber(String value) {
        if (value == null || !BUSINESS_NUMBER.matcher(value).matches()) {
            // 요청 DTO에서 먼저 막으므로, 여기 오면 우리 코드의 실수다 → IllegalArgumentException(500)
            throw new IllegalArgumentException("businessNumber는 숫자 10자리여야 합니다");
        }
        return value;
    }

    public static String requireBusinessName(String value) {
        if (value == null || value.isBlank() || value.length() > BUSINESS_NAME_MAX) {
            throw new IllegalArgumentException("businessName은 1~" + BUSINESS_NAME_MAX + "자여야 합니다");
        }
        return value;
    }
}