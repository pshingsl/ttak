package com.ttak.mockbank.transfer.controller;

import com.ttak.mockbank.transfer.dto.TransferResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

/**
 * 잘못된 요청은 422로 답한다. 400은 "명확한 실패(INVALID_ACCOUNT)"로 쓰기 때문에,
 * 정산 서버의 요청 버그(헤더 빠짐, 금액 0 등)를 송금 실패와 섞지 않으려고 상태 코드를 나눴다.
 * 오류 내용에 요청 값을 넣지 않는다 (계좌번호가 섞일 수 있음)
 */
@RestControllerAdvice
public class InvalidRequestHandler {

    @ExceptionHandler({MissingRequestHeaderException.class, MethodArgumentNotValidException.class,
            HandlerMethodValidationException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<TransferResponse> invalid(Exception e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(TransferResponse.invalidRequest(e.getClass().getSimpleName()));
    }
}