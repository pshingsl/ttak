-- =====================================================================
-- V10: 정산, 지급, 정산 실패 기록 + 정산 항목의 미뤄 둔 외래 키 (#11 11-0)
--
-- 근거 문서: docs/erd.md 5장 settlement·settlement_failure, 6장 payout
--           docs/state-machines.md 5장(T-40 ~ T-45), 6장(T-50 ~ T-57)
--           POL-16(1차 확정), POL-17(2차 확정, 계좌 고정, 지급 대기), POL-18(지급일), POL-27(확정 후 수정 금지)
--
-- [왜 payout까지 지금 만드나] 2차 확정(11-2)이 같은 트랜잭션에서 지급을 READY로 만든다 (POL-17, T-41 + T-50).
--   지급 시도(payout_attempt)와 지급 배치는 #12에서 만든다.
-- [왜 settlement_failure를 P1에 만드나] 정산 배치는 실패한 판매자를 여기 남긴다 (conventions.md 17장, 11-0 결정).
--   조회 화면·API는 P2 (FR-STL-12)
-- =====================================================================


-- ---------------------------------------------------------------------
-- 정산 (판매자 한 명의 정산 기간 하나)
-- 1차 확정이 PENDING으로 만들고, 2차 확정이 CONFIRMED로 바꾸며 계좌를 고정한다. CONFIRMED 이후 금액은 고치지 않는다
-- ---------------------------------------------------------------------
CREATE TABLE settlement (
    settlement_id            BIGINT         NOT NULL AUTO_INCREMENT COMMENT '정산 ID',
    seller_id                BIGINT         NOT NULL COMMENT '판매자 ID',

    -- 정산 기간 [시작, 끝) (POL-14). WEEKLY면 월요일 00:00 ~ 다음 월요일 00:00
    period_start             DATETIME       NOT NULL COMMENT '정산 기간 시작 (포함)',
    period_end               DATETIME       NOT NULL COMMENT '정산 기간 끝 (미포함)',

    status                   VARCHAR(30)    NOT NULL COMMENT 'PENDING, CONFIRMED, HELD, CARRIED_OVER, PAID',

    -- 합계 (ERD E-03: 정산 항목의 합이지만, 2차 확정 때 알린 금액을 그대로 남기는 기록이라 저장한다)
    total_sale_amount        BIGINT         NOT NULL COMMENT '판매 금액 합 (판매 + 배송비 + 환불 차감)',
    total_fee_amount         BIGINT         NOT NULL COMMENT '수수료 합',
    total_fee_vat_amount     BIGINT         NOT NULL COMMENT '수수료 부가세 합',
    total_adjustment_amount  BIGINT         NOT NULL COMMENT '조정 합 (P2)',
    carry_over_amount        BIGINT         NOT NULL COMMENT '넘어온 이월 금액 (P2)',
    payout_amount            BIGINT         NOT NULL COMMENT '최종 정산 금액 (음수 가능, 0 이하면 이월 P2)',

    payout_date              DATE           NULL COMMENT '지급일 (2차 확정 때 계산, POL-18)',
    hold_reason              VARCHAR(30)    NULL COMMENT 'HELD일 때만: NO_ACCOUNT, ADMIN, NEGATIVE_STREAK, RETURNED (P2, POL-24)',

    -- 2차 확정 시점 계좌 고정 (POL-17). 이후 판매자가 계좌를 바꿔도 이번 지급에는 영향 없음
    bank_code                VARCHAR(10)    NULL COMMENT '은행 코드 (2차 확정 때 고정)',
    account_number_enc       VARBINARY(255) NULL COMMENT '계좌번호 암호문 (2차 확정 때 seller_account에서 복사, conventions.md 20장)',
    account_holder           VARCHAR(50)    NULL COMMENT '예금주 (2차 확정 때 고정)',

    first_confirmed_at       DATETIME       NOT NULL COMMENT '1차 확정 시각',
    second_confirmed_at      DATETIME       NULL COMMENT '2차 확정 시각',

    created_at               DATETIME       NOT NULL,
    updated_at               DATETIME       NOT NULL,

    PRIMARY KEY (settlement_id),

    -- 같은 판매자·같은 기간 정산은 하나 (NFR-INT-01, POL-29). 1차 확정을 두 번 돌려도 두 번째는 여기서 막힌다.
    -- (seller_id, period_start) 순서라 판매자별 정산 목록(최근 기간부터)도 이 인덱스로 읽는다
    CONSTRAINT uk_settlement_seller_period UNIQUE (seller_id, period_start),
    -- 정산 항목·지급의 복합 외래 키가 가리키는 짝 (판매자 일치, V8·V9와 같은 이유)
    CONSTRAINT uk_settlement_id_seller UNIQUE (settlement_id, seller_id),

    -- 2차 확정: 그 기간의 PENDING 정산을 판매자 순서로 (마지막 판매자 다음부터 읽기, conventions.md 17장)
    INDEX idx_settlement_period_status_seller (period_start, status, seller_id),

    CONSTRAINT ck_settlement_status
        CHECK (status IN ('PENDING', 'CONFIRMED', 'HELD', 'CARRIED_OVER', 'PAID')),

    CONSTRAINT ck_settlement_period CHECK (period_end > period_start),

    -- 최종 금액 = 판매 - 수수료 - 부가세 + 조정 + 이월 (각 합계는 정산 항목 종류별 합, 정합성 점검 쿼리가 따로 확인)
    CONSTRAINT ck_settlement_payout_amount CHECK (
        payout_amount = total_sale_amount - total_fee_amount - total_fee_vat_amount
                        + total_adjustment_amount + carry_over_amount
    ),

    -- 보류 사유는 HELD일 때만 있고, HELD면 반드시 있다
    -- [IS NOT NULL을 직접 쓰는 이유] NULL IN (...)은 "알 수 없음"이라 CHECK를 통과한다 (conventions.md 18장)
    CONSTRAINT ck_settlement_hold_reason CHECK (
       (status = 'HELD' AND hold_reason IS NOT NULL
                AND hold_reason IN ('NO_ACCOUNT', 'ADMIN', 'NEGATIVE_STREAK', 'RETURNED'))
        OR (status <> 'HELD' AND hold_reason IS NULL)
    ),

    -- 2차 확정이 끝난 정산(CONFIRMED, PAID)은 지급일·계좌·확정 시각이 모두 있고, 금액이 0보다 크다 (T-41)
    -- [IS NOT NULL을 직접 쓰는 이유] CHECK는 NULL(알 수 없음)이면 통과시킨다 (conventions.md 18장, #10 10-0)
    CONSTRAINT ck_settlement_confirmed CHECK (
           status NOT IN ('CONFIRMED', 'PAID')
        OR (second_confirmed_at IS NOT NULL AND payout_date IS NOT NULL AND payout_amount > 0
            AND bank_code IS NOT NULL AND account_number_enc IS NOT NULL AND account_holder IS NOT NULL)
    ),

    -- 1차 확정만 된 정산(PENDING)은 2차 확정 칸이 비어 있다
    CONSTRAINT ck_settlement_pending CHECK (
        status <> 'PENDING' OR (second_confirmed_at IS NULL AND payout_date IS NULL AND account_number_enc IS NULL)
    ),

    -- 암호문 최소 길이: 버전 1 + IV 12 + 태그 16 + 계좌번호 (seller_account와 같은 규칙)
    CONSTRAINT ck_settlement_enc_length CHECK (account_number_enc IS NULL OR LENGTH(account_number_enc) >= 30),

    CONSTRAINT fk_settlement_seller FOREIGN KEY (seller_id) REFERENCES seller (seller_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '정산 (판매자 한 명의 정산 기간 하나. 2차 확정 이후 금액 고정)';


-- ---------------------------------------------------------------------
-- 지급 (정산 하나에 지급 하나). 2차 확정이 READY로 만들고(T-50), 지급 배치(#12)가 처리한다
-- ---------------------------------------------------------------------
CREATE TABLE payout (
    payout_id      BIGINT       NOT NULL AUTO_INCREMENT COMMENT '지급 ID',
    settlement_id  BIGINT       NOT NULL COMMENT '정산 ID (정산 하나에 지급 하나)',
    seller_id      BIGINT       NOT NULL COMMENT '판매자 ID',
    amount         BIGINT       NOT NULL COMMENT '지급 금액 (0원 이하는 이월이라 지급을 만들지 않음)',
    payout_date    DATE         NOT NULL COMMENT '지급일 (POL-18)',
    status         VARCHAR(30)  NOT NULL COMMENT 'READY, IN_PROGRESS, PAID, WAITING_ADMIN, DELAYED, RETURNED',
    paid_at        DATETIME     NULL COMMENT '지급 완료 시각',
    returned_at    DATETIME     NULL COMMENT '반송 시각 (P3, POL-32)',
    created_at     DATETIME     NOT NULL,
    updated_at     DATETIME     NOT NULL,

    PRIMARY KEY (payout_id),

    -- 정산 하나에 지급 하나 (2차 확정을 두 번 돌려도 지급이 둘이 되지 않음)
    CONSTRAINT uk_payout_settlement UNIQUE (settlement_id),

    -- 지급 배치: "지급일이 된 지급 대기·진행 중" (POL-18, T-51)
    INDEX idx_payout_status_date (status, payout_date),
    -- 관리자 지급 목록의 판매자 검색
    INDEX idx_payout_seller (seller_id),

    CONSTRAINT ck_payout_amount CHECK (amount > 0),

    CONSTRAINT ck_payout_status
        CHECK (status IN ('READY', 'IN_PROGRESS', 'PAID', 'WAITING_ADMIN', 'DELAYED', 'RETURNED')),

    -- 지급 완료(PAID)와 반송(RETURNED)만 완료 시각이 있다
    CONSTRAINT ck_payout_paid CHECK (
           (status IN ('PAID', 'RETURNED') AND paid_at IS NOT NULL)
        OR (status NOT IN ('PAID', 'RETURNED') AND paid_at IS NULL)
    ),

    CONSTRAINT ck_payout_returned CHECK (
           (status = 'RETURNED' AND returned_at IS NOT NULL)
        OR (status <> 'RETURNED' AND returned_at IS NULL)
    ),

    -- 판매자 일치: 지급의 판매자 = 그 정산의 판매자 (uk_settlement_id_seller를 가리킴)
    CONSTRAINT fk_payout_settlement
        FOREIGN KEY (settlement_id, seller_id) REFERENCES settlement (settlement_id, seller_id),
    CONSTRAINT fk_payout_seller FOREIGN KEY (seller_id) REFERENCES seller (seller_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '지급 (정산 하나에 하나, 금액 > 0)';


-- ---------------------------------------------------------------------
-- 정산 배치에서 실패한 판매자 (conventions.md 17장, 11-0 결정)
-- 다음 실행 때 데이터 상태로 다시 대상이 되므로, 이 표는 "무슨 일이 있었나"의 기록이다
-- ---------------------------------------------------------------------
CREATE TABLE settlement_failure (
    settlement_failure_id  BIGINT         NOT NULL AUTO_INCREMENT COMMENT '정산 실패 기록 ID',
    job_execution_id       BIGINT         NOT NULL COMMENT 'Spring Batch 실행 ID (같은 시각 서버 로그를 찾는 열쇠)',
    job_name               VARCHAR(100)   NOT NULL COMMENT 'settlementFirstConfirmJob 또는 settlementSecondConfirmJob',
    seller_id              BIGINT         NOT NULL COMMENT '판매자 ID',
    period_start           DATETIME       NOT NULL COMMENT '처리하던 정산 기간 시작',
    -- 예외 종류 + 우리 에러 코드만 (11-0 결정). DB 예외 원본 메시지에는 SQL 값이 섞일 수 있어 넣지 않는다 (CLAUDE.md)
    error_message          VARCHAR(1000)  NOT NULL COMMENT '예: BusinessException SETTLEMENT_ALREADY_EXISTS',
    created_at             DATETIME       NOT NULL,

    PRIMARY KEY (settlement_failure_id),

    INDEX idx_settlement_failure_job (job_execution_id),
    INDEX idx_settlement_failure_seller_period (seller_id, period_start),

    CONSTRAINT fk_settlement_failure_seller FOREIGN KEY (seller_id) REFERENCES seller (seller_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '정산 배치 실패 판매자 기록 (조회는 P2, FR-STL-12)';


-- ---------------------------------------------------------------------
-- V9에서 미뤄 둔 정산 항목의 외래 키 (10-0 결정 1)
-- 판매자 일치까지 함께 건다: 정산 항목의 판매자 = 그 항목이 들어간 정산의 판매자 (복합 외래 키)
-- settlement_id가 NULL인 항목(PAYABLE)은 외래 키 검사를 하지 않는다 (MySQL: 칸 하나라도 NULL이면 건너뜀)
-- 외래 키 칸의 인덱스는 이름을 정해 직접 만든다 (MySQL이 자동으로 만들면 이름이 외래 키 이름을 따라가서 찾기 어려움)
-- ---------------------------------------------------------------------
ALTER TABLE settlement_item
    ADD INDEX idx_settlement_item_settlement (settlement_id, seller_id),
    ADD INDEX idx_settlement_item_source_settlement (source_settlement_id, seller_id),
    ADD CONSTRAINT fk_settlement_item_settlement
        FOREIGN KEY (settlement_id, seller_id) REFERENCES settlement (settlement_id, seller_id),
    ADD CONSTRAINT fk_settlement_item_source_settlement
        FOREIGN KEY (source_settlement_id, seller_id) REFERENCES settlement (settlement_id, seller_id);