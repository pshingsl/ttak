package com.ttak.seller.domain;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 정산 계좌번호 (POL-37). 숫자만 10~16자리.
 *
 * [값 객체로 만든 이유]
 * 계좌번호를 String으로 들고 다니면 log.info("계좌: {}", accountNumber) 한 줄로 원문이 로그에 남는다.
 * 이 객체는 toString()이 가린 값만 돌려줘서, 실수로 찍어도 원문이 나가지 않는다 (conventions.md 10장).
 * 원문이 필요할 때(암호화할 때)만 value()를 직접 부른다. 코드에 value()가 보이면 "여기서 원문을 쓴다"는 표시다.
 *
 * [하이픈을 여기서 빼지 않는 이유]
 * 사용자 입력 정리(하이픈, 공백 제거)는 요청 DTO에서 한 번만 한다 (7-3). 두 곳에서 하면 규칙이 갈라진다.
 * 여기까지 형식에 안 맞는 값이 왔다면 우리 코드의 실수라서 IllegalArgumentException(500)이다 (Member와 같은 규칙).
 *
 * 도메인 객체라 Spring을 모른다 (conventions.md 1장).
 */
public record AccountNumber(String value) {

    /**
     * 국내 은행 계좌번호는 대부분 10~14자리. 증권사·가상계좌 여유를 두고 16자리까지.
     * 요청 DTO의 @Pattern도 이 상수를 쓴다. 규칙을 한 곳에만 둬서, 화면 검증과 도메인 검증이 갈라지지 않게.
     * (어노테이션 값에는 컴파일할 때 정해지는 상수만 쓸 수 있어서 public static final String으로 둔다)
     */
    public static final String REGEX = "^[0-9]{10,16}$";
    private static final Pattern DIGITS_10_TO_16 = Pattern.compile(REGEX);

    /** 가린 값에서 앞뒤로 보여주는 자리 수 (POL-37 예: 110-***-***789) */
    private static final int VISIBLE_DIGITS = 3;

    public AccountNumber {
        Objects.requireNonNull(value, "value");
        if (!DIGITS_10_TO_16.matcher(value).matches()) {
            // 메시지에 값을 넣지 않는다. 계좌번호가 로그에 남지 않게
            throw new IllegalArgumentException("계좌번호는 숫자 10~16자리여야 합니다");
        }
    }

    /**
     * 화면용 가린 값. 앞 3자리와 뒤 3자리만 보여준다.
     * 예: 0000000000123 → 000-***-***123
     * seller_account.account_number_masked에 저장해서, 화면에 보여줄 때 복호화하지 않는다.
     */
    public String masked() {
        return value.substring(0, VISIBLE_DIGITS)
                + "-***-***"
                + value.substring(value.length() - VISIBLE_DIGITS);
    }

    /** 로그에 찍혀도 원문이 나가지 않게 가린 값만 */
    @Override
    public String toString() {
        return "AccountNumber[" + masked() + "]";
    }
}