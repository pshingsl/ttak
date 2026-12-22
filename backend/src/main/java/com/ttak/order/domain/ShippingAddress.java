package com.ttak.order.domain;

import java.util.Objects;

/**
 * 배송지 (ERD payment의 receiver_name ~ address_detail). 결제 1건에 하나 (ERD 0.4).
 * <p>
 * [toString을 가리는 이유] (conventions.md 10장)
 * 이름·전화번호·주소는 개인정보다. record 기본 toString은 모든 값을 그대로 찍어서,
 * 누가 log.info("{}", address)를 쓰면 로그에 남는다. 처음부터 가려 둔다.
 * <p>
 * [정규식 상수] 요청 DTO의 @Pattern이 이 상수를 본다 (Seller.BUSINESS_NUMBER_REGEX와 같은 방식)
 */
public record ShippingAddress(String receiverName, String receiverPhone, String zipCode,
                              String address, String addressDetail) {

    /**
     * 받는 분: 한글(완성된 글자)·영문·공백으로 2~50자 (2026-12-23 결정). 숫자·특수문자·자음모음만("ㅎㄱㄷ")은 막는다.
     * 택배 기사가 알아볼 수 있는 이름만 받기 위해서다. 50자는 DB 컬럼 길이 (conventions.md 9장).
     * 화면 규칙(frontend shippingForm.ts)과 같게 둔다
     */
    public static final String RECEIVER_REGEX = "^[가-힣A-Za-z ]{2,50}$";

    /**
     * 연락처: 하이픈·공백을 지운 뒤 국내 전화번호 형식 (2026-12-23 결정, 화면 shippingForm.ts와 같음).
     * 010 + 8자리(11자리) / 011·016~019 + 7~8자리 / 서울 02 + 7~8자리 / 지역번호(031~033, 041~044, 051~055, 061~064) + 7~8자리 / 070 + 8자리
     * 080(수신자 부담)·15XX 대표번호 등은 배송 연락처로 쓰지 않아 받지 않는다
     */
    public static final String PHONE_REGEX =
            "^(010[0-9]{8}|01[16789][0-9]{7,8}|02[0-9]{7,8}|0(3[1-3]|4[1-4]|5[1-5]|6[1-4])[0-9]{7,8}|070[0-9]{8})$";

    /**
     * 우편번호: 국가기초구역번호 5자리 (2015년부터). 첫 자리는 0~6 (01000 서울 ~ 63644 제주).
     * 화면은 우편번호 검색 결과로만 채우지만(F-1-4 결정), API를 직접 부르는 경우를 위해 서버도 형식을 본다.
     * 실제로 있는 번호인지까지는 서버가 확인하지 않는다
     */
    public static final String ZIP_CODE_REGEX = "^[0-6][0-9]{4}$";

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
