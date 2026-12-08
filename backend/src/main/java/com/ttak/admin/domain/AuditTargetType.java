package com.ttak.admin.domain;

/** 작업 대상 종류 (ERD admin_audit_log.target_type). target_id가 어느 테이블의 ID인지 알려준다 */
public enum AuditTargetType {
    SELLER,
    FEE_RATE,
    SELLER_ORDER
}