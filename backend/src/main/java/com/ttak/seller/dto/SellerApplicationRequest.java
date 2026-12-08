package com.ttak.seller.dto;

import com.ttak.seller.domain.AccountNumber;
import com.ttak.seller.domain.Seller;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 판매자 신청 요청 (api.md 4.3, FR-SEL-01, 02).
 *
 * [입력 정리는 여기 한 곳에서]
 * 사업자번호와 계좌번호는 사람이 "123-45-67890", "110 234 567890"처럼 적기 쉬워서, 하이픈과 공백을 지우고 받는다.
 * 정리는 간결한 생성자에서 한다. JSON을 이 객체로 바꾸는 순간 실행되고, @Valid 검증은 정리된 값으로 한다.
 *
 * [정규식은 도메인 상수를 쓴다]
 * Seller.BUSINESS_NUMBER_REGEX, AccountNumber.REGEX. 검증 규칙이 DTO와 도메인 두 곳으로 갈라지지 않게.
 *
 * [@Valid가 account에도 붙은 이유]
 * 안쪽 객체(AccountRequest)의 검증 어노테이션은, 바깥 필드에 @Valid가 있어야 검사된다.
 * 없으면 account.accountNumber가 "abc"여도 통과한다. 오류 필드 이름은 "account.accountNumber"로 나간다.
 */
public record SellerApplicationRequest(

        @NotNull(message = "필수 값입니다")
        @Pattern(regexp = Seller.BUSINESS_NUMBER_REGEX, message = "숫자 10자리여야 합니다")
        String businessNumber,

        @NotBlank(message = "필수 값입니다")
        @Size(max = 100, message = "100자 이하여야 합니다")
        String businessName,

        @NotNull(message = "필수 값입니다")
        @Valid
        AccountRequest account
) {

    public SellerApplicationRequest {
        businessNumber = removeSeparators(businessNumber);
        businessName = businessName == null ? null : businessName.strip();
    }

    /**
     * 정산 계좌. toString()이 계좌번호를 가린다 (record 기본 toString은 원문을 넣는다).
     * 바깥 SellerApplicationRequest의 기본 toString은 account.toString()을 부르므로, 바깥도 안전하다.
     */
    public record AccountRequest(

            /** 금융결제원 은행 코드 3자리 (예: 004 국민). 실제 있는 은행인지는 확인하지 않는다 (약점 3) */
            @NotNull(message = "필수 값입니다")
            @Pattern(regexp = "^[0-9]{3}$", message = "숫자 3자리여야 합니다")
            String bankCode,

            @NotNull(message = "필수 값입니다")
            @Pattern(regexp = AccountNumber.REGEX, message = "숫자 10~16자리여야 합니다")
            String accountNumber,

            @NotBlank(message = "필수 값입니다")
            @Size(max = 50, message = "50자 이하여야 합니다")
            String accountHolder
    ) {
        public AccountRequest {
            bankCode = bankCode == null ? null : bankCode.strip();
            accountNumber = removeSeparators(accountNumber);
            accountHolder = accountHolder == null ? null : accountHolder.strip();
        }

        @Override
        public String toString() {
            return "AccountRequest[bankCode=" + bankCode + ", accountNumber=***, accountHolder=" + accountHolder + "]";
        }
    }

    /**
     * 하이픈과 공백(전각 공백 포함)을 지운다.
     * \\s는 영문 공백·탭·줄바꿈, \\u3000은 전각 공백(　). 한글 입력기에서 섞여 들어오는 경우가 있다.
     */
    static String removeSeparators(String value) {
        return value == null ? null : value.replaceAll("[\\s\\u3000-]", "");
    }
}