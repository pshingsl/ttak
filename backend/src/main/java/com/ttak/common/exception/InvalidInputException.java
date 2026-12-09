package com.ttak.common.exception;

import lombok.Getter;

/**
 * 서비스에서 발견한 입력값 문제를 400 INVALID_INPUT + fields로 돌려줄 때 쓴다 (api.md 1.3).
 *
 * [왜 필요한가]
 * @Valid는 "요청 하나만 보고" 판단할 수 있는 것만 막는다. "이미 90개 담겼는데 20개 더"처럼
 * DB를 봐야 아는 초과는 서비스에서 알 수 있다. 그런데 BusinessException(INVALID_INPUT)으로 던지면
 * 응답에 fields가 없어서, 화면이 어느 칸이 왜 틀렸는지 보여줄 수 없다.
 *
 * [정책 숫자는 reason에] (conventions.md 8장)
 * ErrorCode 메시지에는 정책 숫자를 쓰지 않는다. 숫자를 보여줘야 하면 이 예외의 reason에 설정값으로 만든다.
 *
 * reason에 사용자가 보낸 값을 넣지 않는다 (conventions.md 10장). "최대 99개"는 되고 "110개는 안 됩니다"는 안 된다.
 */
@Getter
public class InvalidInputException extends BusinessException {

    private final String field;
    private final String reason;

    public InvalidInputException(String field, String reason) {
        super(ErrorCode.INVALID_INPUT, "field=" + field);   // 로그에는 칸 이름만
        this.field = field;
        this.reason = reason;
    }
}