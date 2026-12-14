-- =====================================================================
-- V11: 지급 시도 (ERD payout_attempt, POL-20, #12 12-0)
--
-- 지급 1건은 여러 번의 시도로 이뤄질 수 있다. 시도마다 새 멱등 키(지급ID-시도번호)를 붙여 은행에 보낸다.
-- 결과를 모르는 시도(REQUESTED, UNKNOWN)가 있으면 새로 보내지 않고 먼저 은행에 결과를 조회한다 (중복 송금 방지).
-- 지급 1건에 성공한 시도는 최대 하나: success_payout_id 유니크가 마지막 방어선 (NFR-INT-03)
-- =====================================================================

CREATE TABLE payout_attempt (
    payout_attempt_id    BIGINT        NOT NULL AUTO_INCREMENT COMMENT '지급 시도 ID',
    payout_id            BIGINT        NOT NULL COMMENT '지급 ID',
    attempt_no           INT           NOT NULL COMMENT '시도 번호 (1부터)',

    -- 은행에 보내는 멱등 키. 형식은 "지급ID-시도번호" (POL-20). 아래 CHECK가 형식을 지킨다
    idempotency_key      VARCHAR(50)   NOT NULL COMMENT '멱등 키 (지급ID-시도번호)',

    status               VARCHAR(30)   NOT NULL COMMENT 'REQUESTED, SUCCEEDED, FAILED, UNKNOWN, DEFERRED',
    bank_response_code   VARCHAR(30)   NULL COMMENT '은행 응답 코드 (실패·점검 중일 때, 예: INVALID_ACCOUNT, MAINTENANCE)',
    bank_transaction_id  VARCHAR(100)  NULL COMMENT '은행 거래 ID (성공일 때)',
    requested_at         DATETIME      NOT NULL COMMENT '시도를 저장한 시각 (은행 호출 직전)',
    responded_at         DATETIME      NULL COMMENT '결과가 정해진 시각 (응답 또는 결과 조회)',

    -- 성공한 시도일 때만 payout_id, 아니면 NULL. NULL은 유니크에서 여러 개 허용되므로 "성공은 지급당 하나"만 막는다
    success_payout_id    BIGINT GENERATED ALWAYS AS (CASE WHEN status = 'SUCCEEDED' THEN payout_id END) STORED
                         COMMENT '성공한 시도의 지급 ID (유니크: 지급당 성공 하나)',

    PRIMARY KEY (payout_attempt_id),

    -- payout_id가 맨 앞이라 아래 외래 키의 인덱스 역할도 한다 (지급의 시도 목록 읽기)
    CONSTRAINT uk_payout_attempt_no UNIQUE (payout_id, attempt_no),
    CONSTRAINT uk_payout_attempt_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT uk_payout_attempt_success UNIQUE (success_payout_id),

    CONSTRAINT ck_payout_attempt_status
        CHECK (status IN ('REQUESTED', 'SUCCEEDED', 'FAILED', 'UNKNOWN', 'DEFERRED')),

    CONSTRAINT ck_payout_attempt_no CHECK (attempt_no >= 1),

    -- 멱등 키 = "지급ID-시도번호". 코드가 다른 형식으로 만들면 저장에서 막힌다
    CONSTRAINT ck_payout_attempt_key CHECK (idempotency_key = CONCAT(payout_id, '-', attempt_no)),

    -- 상태별로 있어야 하는 결과 칸 (T-60 ~ T-63)
    --  결과 모름(REQUESTED, UNKNOWN): 응답 시각·거래 ID 없음
    --  성공: 응답 시각·거래 ID 있음
    --  실패·점검 중: 응답 시각·응답 코드 있음, 거래 ID 없음
    CONSTRAINT ck_payout_attempt_result CHECK (
           (status IN ('REQUESTED', 'UNKNOWN')
                AND responded_at IS NULL AND bank_transaction_id IS NULL)
        OR (status = 'SUCCEEDED'
                AND responded_at IS NOT NULL AND bank_transaction_id IS NOT NULL)
        OR (status IN ('FAILED', 'DEFERRED')
                AND responded_at IS NOT NULL AND bank_response_code IS NOT NULL AND bank_transaction_id IS NULL)
    ),

    CONSTRAINT fk_payout_attempt_payout FOREIGN KEY (payout_id) REFERENCES payout (payout_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '지급 시도 (POL-20)';