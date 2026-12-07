-- =====================================================================
-- V3: 판매자, 정산 계좌 테이블 (#7 판매자 등록과 승인)
--
-- 근거 문서: docs/erd.md 2장 "회원과 판매자" (seller, seller_account)
--           docs/state-machines.md "판매자" (T-70 ~ T-75)
-- 규칙:     docs/conventions.md 18장 (이름, 엔진, 문자셋, COMMENT), 20장 (계좌번호 암호화)
--
-- [이 파일에서 지키는 것]
-- - 시각 컬럼에 DEFAULT NOW()를 쓰지 않는다. 앱이 Clock으로 넣는다 (V2 주석과 같은 이유)
-- - 상태는 ENUM이 아니라 VARCHAR + CHECK (ERD 0장)
-- =====================================================================


-- ---------------------------------------------------------------------
-- seller: 판매자
-- 회원(member)이 판매자 신청을 하면 한 행이 생긴다. 회원 정보는 member에 그대로 있고,
-- 여기에는 "판매자로서의 정보"(사업자번호, 상태, 승인 기록)만 둔다.
--
-- 상태 흐름 (state-machines.md)
--   (신청) → PENDING → APPROVED ↔ STOPPED → WITHDRAWN
--              ↓  ↑
--           REJECTED  (반려 후 다시 신청하면 같은 행이 PENDING으로 돌아간다, T-73)
-- ---------------------------------------------------------------------
CREATE TABLE seller (
    seller_id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '판매자 ID',

    -- 회원 한 명은 판매자 하나만 될 수 있다. 아래 uk_seller_member가 막는다.
    -- 반려된 사람이 다시 신청해도 새 행을 만들지 않고 이 행을 고친다 (T-73).
    member_id           BIGINT        NOT NULL COMMENT '회원 ID. 회원 한 명은 판매자 하나',

    -- 사업자번호는 숫자 10자리. 하이픈(123-45-67890)은 앱이 빼고 저장한다.
    -- 진짜 사업자인지는 확인하지 않는다 (외부 연동 없음, POL-26).
    business_number     VARCHAR(10)   NOT NULL COMMENT '사업자번호 숫자 10자리. 형식만 검사 (POL-26)',
    business_name       VARCHAR(100)  NOT NULL COMMENT '상호',

    status              VARCHAR(30)   NOT NULL COMMENT 'PENDING, APPROVED, REJECTED, STOPPED, WITHDRAWN',

    -- 관리자 지정 지급 보류 (POL-24). 기능은 P2지만, 2차 확정 배치가 이 컬럼을 보므로 테이블은 지금 만든다.
    -- 참·거짓 컬럼은 되도록 만들지 않는 규칙(18장)이 있지만, 보류는 상태(status)와 따로 움직여서 예외로 둔다.
    --   예: 판매 중(APPROVED)이면서 보류일 수도 있고, 판매 중지(STOPPED)이면서 보류일 수도 있다.
    payout_hold         BOOLEAN       NOT NULL DEFAULT FALSE COMMENT '지급 보류 여부 (POL-24, P2)',
    payout_hold_reason  VARCHAR(200)  NULL COMMENT '지급 보류 사유',

    -- 처음 승인된 시각. 판매 중지(STOPPED)가 되어도 지우지 않는다.
    approved_at         DATETIME      NULL COMMENT '승인 시각',

    -- 반려 사유. 신청자 화면에 보여준다 (FR-SEL-03, GET /api/seller-applications/me).
    -- 다시 신청하면 NULL로 비운다. 반려 이력은 admin_audit_log(V4)에 남는다.
    reject_reason       VARCHAR(500)  NULL COMMENT '반려 사유. 다시 신청하면 NULL로 비움',

    -- 마지막으로 승인·반려한 관리자와 시각. "마지막" 하나만 둔다. 전체 이력은 admin_audit_log에 있다.
    reviewed_by         BIGINT        NULL COMMENT '마지막으로 승인·반려한 관리자 ID',
    reviewed_at         DATETIME      NULL COMMENT '마지막 승인·반려 시각',

    created_at          DATETIME      NOT NULL COMMENT '처음 신청한 시각',
    updated_at          DATETIME      NOT NULL COMMENT '마지막으로 바꾼 시각',

    -- [생성 컬럼: 다른 컬럼으로 계산해서 DB가 알아서 채우는 컬럼] (설계 재검토 E-02)
    -- 승인 대기·승인·판매 중지일 때만 사업자번호, 반려·탈퇴면 NULL.
    -- 이 컬럼에 UNIQUE를 걸면 "살아 있는 판매자끼리만" 사업자번호가 겹치지 않게 된다.
    --   (UNIQUE는 NULL끼리는 중복으로 보지 않으므로, 반려된 사람들의 번호는 막지 않는다)
    -- 왜 필요한가: business_number 전체에 UNIQUE를 걸면, 남의 사업자번호로 먼저 신청해서
    --   반려당해도 그 번호를 계속 잡고 있어서 진짜 주인이 신청하지 못한다.
    -- STORED: 계산 결과를 디스크에 저장한다. UNIQUE 인덱스를 걸려면 저장해 둬야 한다.
    -- 앱은 이 컬럼에 값을 넣지 않는다 (넣으려고 하면 MySQL이 거부한다).
    active_business_number VARCHAR(10)
        GENERATED ALWAYS AS (
            CASE WHEN status IN ('PENDING', 'APPROVED', 'STOPPED') THEN business_number END
        ) STORED
        COMMENT '살아 있는 판매자의 사업자번호 (반려·탈퇴면 NULL). 유니크 검사용 (E-02)',

    PRIMARY KEY (seller_id),

    -- 이름은 GlobalExceptionHandler의 제약 이름 → 에러 코드 매핑에 쓴다 (7-3).
    --   uk_seller_member                 → SELLER_ALREADY_APPLIED (409)
    --   uk_seller_active_business_number → BUSINESS_NUMBER_DUPLICATED (409)
    -- 그래서 이름을 바꾸면 안 된다.
    CONSTRAINT uk_seller_member UNIQUE (member_id),
    CONSTRAINT uk_seller_active_business_number UNIQUE (active_business_number),

    -- 상태 값 오타를 막는다. 'APPROVE'처럼 잘못 쓴 상태는 어떤 조회에도 걸리지 않아서 데이터가 사라진 것처럼 보인다.
    CONSTRAINT ck_seller_status
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'STOPPED', 'WITHDRAWN')),

    -- 숫자 10자리만. REGEXP_LIKE: 정규식에 맞으면 1.
    --   ^ = 처음, [0-9]{10} = 숫자 10개, $ = 끝 → "처음부터 끝까지 숫자 정확히 10개"
    -- 앱의 요청 검증(7-3)에서 먼저 막고, 이건 그걸 거치지 않은 경로(직접 SQL 등)를 막는 마지막 방어선이다.
    CONSTRAINT ck_seller_business_number
        CHECK (REGEXP_LIKE(business_number, '^[0-9]{10}$')),

    -- 반려 상태면 사유가 반드시 있어야 한다 (FR-SEL-03). 공백만 있는 사유도 막는다.
    -- 읽는 법: "반려가 아니거나, 사유가 비어 있지 않아야 한다"
    CONSTRAINT ck_seller_reject_reason
        CHECK (status <> 'REJECTED'
               OR (reject_reason IS NOT NULL AND CHAR_LENGTH(TRIM(reject_reason)) > 0)),

    -- 승인됐거나 판매 중지(= 한 번은 승인됐음)면 승인 시각이 있어야 한다.
    CONSTRAINT ck_seller_approved_at
        CHECK (status NOT IN ('APPROVED', 'STOPPED') OR approved_at IS NOT NULL),

    CONSTRAINT fk_seller_member FOREIGN KEY (member_id) REFERENCES member (member_id),

    -- 주의: 이 외래 키가 생기면, 한 번이라도 승인·반려를 한 관리자 행은 지울 수 없다.
    -- conventions.md 16장의 "관리자 행을 지우고 재시작" 비밀번호 변경 방법이 이때부터 막힌다 (7-4에서 다시 정함).
    CONSTRAINT fk_seller_admin FOREIGN KEY (reviewed_by) REFERENCES admin (admin_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '판매자';


-- ---------------------------------------------------------------------
-- seller_account: 판매자 정산 계좌
--
-- [계좌를 바꿀 때 기존 행을 고치지 않고 새 행을 추가한다]
-- "3월 정산은 어느 계좌로 보냈나"를 나중에도 알 수 있게 이력을 남긴다.
-- (실제로 지급한 계좌는 2차 확정 때 settlement에 복사해서 고정한다, POL-17)
--
-- [현재 계좌는 판매자마다 하나] active_flag + UNIQUE 트릭
--   현재 계좌: active_flag = 1      이전 계좌: active_flag = NULL
--   UNIQUE (seller_id, active_flag)
--     → (10, 1)이 두 번 들어가면 막힌다 = 현재 계좌는 하나뿐
--     → (10, NULL)은 여러 번 들어가도 된다 = 이전 계좌는 몇 개든 괜찮다 (UNIQUE는 NULL끼리 중복으로 보지 않음)
-- ---------------------------------------------------------------------
CREATE TABLE seller_account (
    seller_account_id      BIGINT         NOT NULL AUTO_INCREMENT COMMENT '정산 계좌 ID',
    seller_id              BIGINT         NOT NULL COMMENT '판매자 ID',

    -- 은행 코드 (예: 004 국민). 금융결제원 은행 코드 3자리지만 여유를 둔다.
    bank_code              VARCHAR(10)    NOT NULL COMMENT '은행 코드',

    -- 계좌번호 암호문 (conventions.md 20장, POL-37, NFR-SEC-05)
    -- 형식: [키 버전 1바이트][IV 12바이트][암호문 + 인증 태그 16바이트]
    -- VARBINARY: 글자가 아니라 바이트를 그대로 저장한다. 암호문은 글자로 읽을 수 없는 바이트라서.
    --   VARCHAR에 넣으면 문자셋 변환 중에 바이트가 깨질 수 있다.
    -- 원문 계좌번호는 이 테이블 어디에도 없다. 풀려면 서버의 키(.env)가 필요하다.
    account_number_enc     VARBINARY(255) NOT NULL COMMENT '계좌번호 AES-256-GCM 암호문. [키 버전 1][IV 12][암호문+태그]',

    -- 화면 표시용 가린 값 (예: 110-***-***789). 원문을 풀지 않고 화면에 보여주려고 따로 저장한다.
    account_number_masked  VARCHAR(30)    NOT NULL COMMENT '화면 표시용 가린 계좌번호',
    account_holder         VARCHAR(50)    NOT NULL COMMENT '예금주',

    -- 현재 계좌면 1, 이전 계좌면 NULL. 0은 쓰지 않는다 (아래 CHECK).
    active_flag            TINYINT        NULL COMMENT '현재 계좌면 1, 이전 계좌면 NULL',

    created_at             DATETIME       NOT NULL COMMENT '등록 시각',

    PRIMARY KEY (seller_account_id),

    -- 판매자마다 현재 계좌는 하나. 이 인덱스는 seller_id가 맨 앞이라 아래 외래 키의 인덱스 역할도 한다.
    CONSTRAINT uk_seller_account_active UNIQUE (seller_id, active_flag),

    -- 0을 막는 이유: 0은 NULL이 아니라서, "이전 계좌"를 0으로 두 개 만들면 (10, 0)이 겹쳐 UNIQUE에 걸린다.
    -- 1과 NULL만 쓰기로 DB에서 정해 둔다.
    CONSTRAINT ck_seller_account_active_flag CHECK (active_flag IS NULL OR active_flag = 1),

    -- 암호화하지 않은 계좌번호를 실수로 넣는 것을 막는다.
    -- 암호문은 최소 30바이트다: 키 버전 1 + IV 12 + 암호문 1 이상 + 태그 16.
    -- 계좌번호 원문은 길어야 16바이트 정도라서, 암호화를 깜빡하고 원문을 넣으면 여기서 막힌다.
    -- (30바이트가 넘는 원문은 못 막는다. 진짜 보장은 AccountNumberCipher 테스트가 한다, 7-2)
    CONSTRAINT ck_seller_account_enc_length CHECK (LENGTH(account_number_enc) >= 30),

    CONSTRAINT fk_seller_account_seller FOREIGN KEY (seller_id) REFERENCES seller (seller_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '판매자 정산 계좌 (변경 시 새 행 추가)';