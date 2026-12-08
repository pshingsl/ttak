package com.ttak.admin.domain;

/**
 * 관리자 작업 종류 (ERD admin_audit_log.action_type).
 * DB에는 CHECK가 없어서(종류가 P2에서 계속 늘어남, V4 주석), 값은 이 Enum에서만 만든다.
 * P2 이후 종류는 그 기능을 만들 때 추가한다.
 */
public enum AdminActionType {
    SELLER_APPROVE,
    SELLER_REJECT,
    FEE_RATE_CHANGE,
    SELLER_ORDER_DELIVER
}