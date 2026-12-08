-- =====================================================================
-- V4: 관리자 작업 기록 (#7)
--
-- 근거 문서: docs/erd.md 8장 admin_audit_log, POL-36, 설계 재검토 E-05, S-11
--
-- [P1부터 기록하는 이유] (E-05)
-- 판매자 승인, 수수료율 변경은 P1 기능이다. 기록이 P2부터면 P1 동안 관리자가 한 일이 남지 않는다.
-- 관리자 계정이 털렸을 때 "무엇을 했는지" 알 수 있는 유일한 곳이다 (S-11).
-- 조회 화면만 P2다.
--
-- [규칙]
-- 1. 관리자 작업과 같은 트랜잭션에서 INSERT한다. 기록이 실패하면 작업도 취소된다.
--    (작업은 됐는데 기록이 없는 상태를 만들지 않는다)
-- 2. 추가만 한다. UPDATE, DELETE하는 SQL을 만들지 않는다.
-- 3. before_value, after_value에 계좌번호(원문, 암호문 모두)와 비밀번호 해시를 넣지 않는다.
--    이 테이블은 관리자 화면에 그대로 보여줄 기록이라, 여기 들어간 값은 보호받지 못한다.
-- =====================================================================

CREATE TABLE admin_audit_log (
    admin_audit_log_id  BIGINT        NOT NULL AUTO_INCREMENT COMMENT '작업 기록 ID',
    admin_id            BIGINT        NOT NULL COMMENT '작업한 관리자 ID',

    -- 무슨 작업인지. P1: SELLER_APPROVE, SELLER_REJECT, FEE_RATE_CHANGE, SELLER_ORDER_DELIVER
    -- CHECK로 목록을 고정하지 않는다. P2에서 종류가 계속 늘어서, 늘 때마다 마이그레이션을 만들어야 한다.
    -- 대신 앱의 Enum 하나에서만 값을 만든다 (7-4).
    action_type         VARCHAR(50)   NOT NULL COMMENT '작업 종류 (SELLER_APPROVE 등)',

    -- 무엇에 대한 작업인지. 예: target_type = 'SELLER', target_id = 10
    -- 외래 키를 걸지 않는다. 대상이 여러 테이블(seller, fee_rate, seller_order...)이라 하나로 걸 수 없다.
    target_type         VARCHAR(50)   NOT NULL COMMENT '대상 종류 (SELLER, FEE_RATE 등)',
    target_id           BIGINT        NOT NULL COMMENT '대상 ID',

    -- 바뀌기 전과 후의 값. 예: {"status": "PENDING"} → {"status": "APPROVED"}
    -- JSON 타입: MySQL이 올바른 JSON인지 검사하고 저장한다. 깨진 문자열은 거부된다.
    -- 계좌번호와 비밀번호 해시는 넣지 않는다 (위 규칙 3)
    before_value        JSON          NULL COMMENT '변경 전 값 (계좌번호·비밀번호 해시 금지)',
    after_value         JSON          NULL COMMENT '변경 후 값 (계좌번호·비밀번호 해시 금지)',

    -- 반려 사유처럼 관리자가 입력한 이유
    reason              VARCHAR(500)  NULL COMMENT '작업 사유',

    created_at          DATETIME      NOT NULL COMMENT '작업 시각',

    PRIMARY KEY (admin_audit_log_id),

    -- "판매자 10번에게 무슨 일이 있었나"를 찾을 때 (P2 조회 화면, 장애 조사)
    INDEX idx_admin_audit_log_target (target_type, target_id),

    -- 없는 관리자의 기록은 저장되지 않는다. 그리고 기록이 있는 관리자는 지울 수 없다.
    -- 관리자를 지우면 "누가 했는지"가 사라지므로 이게 맞다. (비밀번호 변경 방법은 7-4에서 다시 정함)
    CONSTRAINT fk_admin_audit_log_admin FOREIGN KEY (admin_id) REFERENCES admin (admin_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '관리자 작업 기록 (추가만, POL-36)';