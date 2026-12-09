package com.ttak.order.domain;

import java.util.Objects;

/**
 * 배송지 (ERD payment의 receiver_name ~ address_detail). 결제 1건에 하나 (ERD 0.4).
 *
 * [toString을 가리는 이유] (conventions.md 10장)
 * 이름·전화번호·주소는 개인정보다. record 기본 toString은 모든 값을 그대로 찍어서,
 * 누가 log.info("{}", address)를 쓰면 로그에 남는다. 처음부터 가려 둔다.
 *
 * [정규식 상수] 요청 DTO의 @Pattern이 이 상수를 본다 (Seller.BUSINESS_NUMBER_REGEX와 같은 방식)
 */
public record ShippingAddress(String receiverName, String receiverPhone, String zipCode,
                              String address, String addressDetail) {

    /** 하이픈·공백을 지운 뒤 숫자 9~11자리. 지역번호 일반전화(02-123-4567, 9자리)도 받는다 */
    public static final String PHONE_REGEX = "^[0-9]{9,11}$";
    /** 도로명 우편번호 5자리 */
    public static final String ZIP_CODE_REGEX = "^[0-9]{5}$";

    public ShippingAddress {
        Objects.requireNonNull(receiverName, "receiverName");
        Objects.requireNonNull(receiverPhone, "receiverPhone");
        Objects.requireNonNull(zipCode, "zipCode");
        Objects.requireNonNull(address, "address");
        // addressDetail은 없을 수 있다 (단독 주택 등)
    }

    @Override
    public String toString() {
        return "ShippingAddress[개인정보 가림]";
    }
}