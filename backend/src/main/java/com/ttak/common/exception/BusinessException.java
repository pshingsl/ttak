package com.ttak.common.exception;

import lombok.Getter;

/**
 * 비즈니스 규칙 위반 (conventions.md 8장).
 * 만들었으면 반드시 throw한다. new만 하고 throw를 빠뜨리면 검사가 아무 일도 하지 않는다.
 *
 * getMessage()는 로그용이다. detail이 들어 있을 수 있어서 응답에 쓰지 않는다.
 * 응답 메시지는 getErrorCode().getMessage()로 만든다.
 */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    /**
     * detail은 어느 대상에서 틀렸는지 로그에 남기기 위한 값이다. 응답에는 나가지 않는다.
     * ID만 넣는다. 이름, 계좌번호, 사업자번호, 토큰은 넣지 않는다 (conventions.md 10장).
     * 예: new BusinessException(ErrorCode.SETTLEMENT_ALREADY_CONFIRMED, "settlementId=" + id)
     */
    public BusinessException(ErrorCode errorCode, String detail) {
        super(errorCode.getMessage() + " [" + detail + "]");
        this.errorCode = errorCode;
    }
}