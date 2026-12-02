package com.ttak.common.exception;

import lombok.Getter;

/**
 * 비즈니스 규칙 위반 (conventions.md 8장).
 * 만들었으면 반드시 throw한다. new만 하고 throw를 빠뜨리면 검사가 아무 일도 하지 않는다.
 */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }
}
