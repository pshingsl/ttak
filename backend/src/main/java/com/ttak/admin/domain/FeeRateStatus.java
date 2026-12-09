package com.ttak.admin.domain;

/** 수수료율 상태 (ERD fee_rate.status, ck_fee_rate_status) */
public enum FeeRateStatus {
    ACTIVE,     // 유효. 시작 시각이 되면 적용된다
    CANCELED    // 시작 전에 취소됨 (FR-ADM-06, P2). 적용되지 않지만 기록으로 남는다
}