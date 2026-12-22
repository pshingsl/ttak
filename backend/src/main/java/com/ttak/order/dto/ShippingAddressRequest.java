package com.ttak.order.dto;

import com.ttak.order.domain.ShippingAddress;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 배송지 요청 (api.md 4.7). 길이는 DB 컬럼과 같게 (conventions.md 9장: 넘으면 DB 오류 500 전에 400으로).
 *
 * [입력 정리] 전화번호는 "010-1234-5678"처럼 적기 쉬워서 하이픈·공백을 지우고 받는다 (판매자 신청과 같은 방식).
 * 상세 주소는 공백만이면 없는 것으로 본다.
 *
 * [toString을 가리는 이유] 이름·전화번호·주소는 개인정보다 (conventions.md 10장)
 */
public record ShippingAddressRequest(

        // @NotBlank·@Size 대신 @Pattern 하나로: 길이(2~50)까지 정규식에 넣어 칸 하나에 오류가 하나만 나오게 한다
        @NotNull(message = "필수 값입니다")
        @Pattern(regexp = ShippingAddress.RECEIVER_REGEX, message = "한글 또는 영문으로 2~50자여야 합니다 (숫자·특수문자 불가)")
        String receiver,

        @NotNull(message = "필수 값입니다")
        @Pattern(regexp = ShippingAddress.PHONE_REGEX, message = "올바른 전화번호가 아닙니다 (휴대폰, 지역번호, 070)")
        String phone,

        @NotNull(message = "필수 값입니다")
        @Pattern(regexp = ShippingAddress.ZIP_CODE_REGEX, message = "우편번호 5자리가 아닙니다")
        String zipCode,

        @NotBlank(message = "필수 값입니다")
        @Size(max = 200, message = "200자 이하여야 합니다")
        String address,

        @Size(max = 200, message = "200자 이하여야 합니다")
        String addressDetail
) {

    public ShippingAddressRequest {
        receiver = receiver == null ? null : receiver.strip();
        phone = phone == null ? null : phone.replaceAll("[\\s-]", "");
        zipCode = zipCode == null ? null : zipCode.strip();
        address = address == null ? null : address.strip();
        addressDetail = addressDetail == null || addressDetail.isBlank() ? null : addressDetail.strip();
    }

    public ShippingAddress toDomain() {
        return new ShippingAddress(receiver, phone, zipCode, address, addressDetail);
    }

    @Override
    public String toString() {
        return "ShippingAddressRequest[개인정보 가림]";
    }
}
