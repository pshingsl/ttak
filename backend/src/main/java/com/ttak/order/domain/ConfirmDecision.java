package com.ttak.order.domain;

/** 결제 승인 요청을 어떻게 처리할지 (Payment.decideConfirm의 결과, api.md 4.8 2~4단계) */
public enum ConfirmDecision {
    ALREADY_APPROVED,   // 이미 승인됨. Toss를 다시 부르지 않고 그 결과를 돌려준다 (멱등, FR-ORD-05)
    REQUEST_APPROVAL,   // 처음 요청. 키를 저장하고 Toss 승인을 부른다
    LOOKUP_FIRST        // 전에 승인을 요청했는데 결과를 모름. Toss 조회부터 한다 (POL-39)
}