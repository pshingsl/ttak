-- =====================================================================
-- 모의 은행 V1: 받은 송금 기록 (POL-19, POL-20, #12 12-1)
--
-- mock_bank 스키마에 만든다 (정산 서버와 같은 MySQL, 다른 스키마).
-- 기록이 남아 있어야 "조회했는데 기록이 없으면 실패"(POL-20)라는 정산 서버의 판단이 맞다.
-- 계좌번호 전체는 저장하지 않는다 (끝 세 자리만 남긴 가린 값)
-- =====================================================================

CREATE TABLE transfer (
    transfer_id            BIGINT        NOT NULL AUTO_INCREMENT,
    idempotency_key        VARCHAR(50)   NOT NULL COMMENT '정산 서버의 멱등 키 (지급ID-시도번호)',
    bank_code              VARCHAR(10)   NOT NULL,
    account_number_masked  VARCHAR(30)   NOT NULL COMMENT '끝 세 자리만 남긴 계좌번호 (예: ****999)',
    amount                 BIGINT        NOT NULL,
    result                 VARCHAR(20)   NOT NULL COMMENT 'SUCCEEDED, FAILED (점검 중은 기록하지 않음)',
    response_code          VARCHAR(30)   NULL COMMENT '실패 코드 (예: INVALID_ACCOUNT)',
    bank_transaction_id    VARCHAR(100)  NULL COMMENT '성공한 송금의 거래 ID',
    created_at             DATETIME      NOT NULL,

    PRIMARY KEY (transfer_id),

    -- 같은 멱등 키는 한 번만 처리한다 (다시 오면 처음 결과를 그대로 돌려줌)
    CONSTRAINT uk_transfer_idempotency_key UNIQUE (idempotency_key),

    CONSTRAINT ck_transfer_amount CHECK (amount > 0),
    CONSTRAINT ck_transfer_result CHECK (result IN ('SUCCEEDED', 'FAILED')),

    -- 성공은 거래 ID만, 실패는 실패 코드만
    CONSTRAINT ck_transfer_result_columns CHECK (
           (result = 'SUCCEEDED' AND bank_transaction_id IS NOT NULL AND response_code IS NULL)
        OR (result = 'FAILED' AND response_code IS NOT NULL AND bank_transaction_id IS NULL)
    )

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '모의 은행이 받은 송금';