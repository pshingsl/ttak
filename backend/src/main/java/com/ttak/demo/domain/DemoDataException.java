package com.ttak.demo.domain;

/**
 * 데모 데이터를 만들거나 되돌릴 수 없는 상황 (설정이 틀림, 기본 상품 ID를 다른 판매자가 씀, 다른 판매자의 정산이 엮임).
 * 메시지에는 ID와 개수만 넣는다 (금액·계좌·아이디 없음). 로그에 그대로 남겨도 되는 문장만.
 * 이 예외가 나면 데모 작업만 멈추고 앱은 계속 돈다 (DemoDataInitializer, DemoResetScheduler)
 */
public class DemoDataException extends RuntimeException {

    public DemoDataException(String message) {
        super(message);
    }
}