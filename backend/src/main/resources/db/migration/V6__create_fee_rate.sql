-- =====================================================================
-- V6: 카테고리별 수수료율 (#9 9-0)
--
-- 근거 문서: docs/erd.md 3장 fee_rate, POL-03(요율 이력), POL-05(주문 시점 요율), 설계 재검토 E-05
-- 결정:     8-1 약점 1 (가) created_by NULL 허용 + 초기 요율을 마이그레이션에 (2026-12-08)
--           9-0 "설계 완성": 관리자 등록(9-7)·예약 취소(P2)까지 생각해 칸을 모두 만든다 → 나중에 마이그레이션 없음
-- =====================================================================

-- ---------------------------------------------------------------------
-- fee_rate: 카테고리별 수수료율 "이력"
--
-- [끝을 저장하지 않는다] (POL-03)
-- 한 요율의 끝 = 같은 카테고리의 다음 요율의 시작. 끝을 저장해 두면, 예약 요율을 취소할 때
-- 앞 요율의 끝까지 되돌려야 한다. 계산으로 대신하면 취소는 상태만 바꾸면 끝난다.
--
--   의류:  [1200, 2026-01-01부터] ─── [1000, 2027-01-01부터] ───→
--          2026-06-01 주문 → 1200       2027-03-01 주문 → 1000
--
-- [지우지 않는다]
-- 이미 들어간 주문은 그 시점 요율을 order_item에 복사해 두므로(POL-05) 이 테이블을 다시 보지 않는다.
-- 그래도 "언제 몇 %였나"는 기록으로 남아야 해서, 취소도 상태만 CANCELED로 바꾼다 (FR-ADM-06, P2).
-- ---------------------------------------------------------------------
CREATE TABLE fee_rate (
    fee_rate_id   BIGINT       NOT NULL AUTO_INCREMENT COMMENT '수수료율 ID',
    category_id   BIGINT       NOT NULL COMMENT '카테고리 ID',

    -- 1% = 100 (POL-03). 12%는 1200. FeeRate 값 객체로 읽고 쓴다 (FeeRateTypeHandler)
    rate_bps      INT          NOT NULL COMMENT '요율 (1% = 100)',

    -- 적용 시작 (이 시각 포함). 관리자 등록은 "지금 이후"만 (POL-03). 초기 요율만 과거 시각
    valid_from    DATETIME     NOT NULL COMMENT '적용 시작 (포함)',

    status        VARCHAR(30)  NOT NULL COMMENT 'ACTIVE, CANCELED',

    -- 등록한 관리자. NULL = 이 파일이 넣은 초기 요율 (8-1 약점 1 결정 (가))
    -- 관리자는 서버가 켜진 뒤에 만들어져서(AdminAccountInitializer), 마이그레이션 시점에는 넣을 관리자가 없다
    created_by    BIGINT       NULL COMMENT '등록한 관리자 ID. NULL = 마이그레이션의 초기 요율',
    created_at    DATETIME     NOT NULL COMMENT '등록 시각',

    -- 예약 취소 (FR-ADM-06, P2). 칸은 지금 만들어 둔다 (나중에 마이그레이션이 필요 없게)
    canceled_by   BIGINT       NULL COMMENT '취소한 관리자 ID',
    canceled_at   DATETIME     NULL COMMENT '취소 시각',

    -- [취소되지 않은 요율끼리만 시작일이 겹치지 않게] 생성 컬럼 + 유니크 (seller, product_image와 같은 방식)
    -- ACTIVE면 valid_from, 취소면 NULL → 유니크는 NULL끼리 중복으로 보지 않는다.
    -- 그래서 "8%를 80%로 잘못 입력 → 취소 → 같은 시작일로 8% 다시 등록"이 된다.
    active_valid_from DATETIME
        GENERATED ALWAYS AS (CASE WHEN status = 'ACTIVE' THEN valid_from END) STORED
        COMMENT 'ACTIVE일 때만 valid_from, 아니면 NULL. 유니크 검사용',

    PRIMARY KEY (fee_rate_id),

    -- 같은 카테고리, 같은 시작일의 ACTIVE 요율은 하나 → FEE_RATE_START_DUPLICATED (9-7에서 제약 이름 매핑)
    -- category_id가 맨 앞이라 아래 카테고리 외래 키의 인덱스 역할도 한다
    CONSTRAINT uk_fee_rate_active UNIQUE (category_id, active_valid_from),

    -- 주문 시점 요율 찾기 (FeeRateMapper.findRateAt): 카테고리 + ACTIVE + valid_from ≤ 주문 시각, 가장 늦은 것.
    -- 세 칸이 모두 인덱스에 있어서, 인덱스를 거꾸로 한 칸만 읽으면 답이 나온다
    INDEX idx_fee_rate_lookup (category_id, status, valid_from),

    -- 요율로 말이 되는 범위만 (0% 초과 100% 이하, FeeRate 값 객체와 같음).
    -- 정책 상한(30%)은 DB에 두지 않는다: 정책 숫자는 설정에 있고(ttak.policy.fee-rate-max-bps),
    -- DB에 두면 정책이 바뀔 때마다 마이그레이션이 필요하다 (8-2 이미지 5MB와 같은 판단)
    CONSTRAINT ck_fee_rate_bps CHECK (rate_bps BETWEEN 1 AND 10000),

    CONSTRAINT ck_fee_rate_status CHECK (status IN ('ACTIVE', 'CANCELED')),

    -- 관리자 없는 요율은 "서비스 시작 전" 초기 요율뿐 (8-1 약점 1 결정).
    -- 앱이 등록하는 요율은 항상 미래 시작이라(POL-03) 이 날짜보다 늦고, 그러면 반드시 관리자가 있어야 한다.
    -- 앱이 실수로 created_by를 빠뜨리면 여기서 막힌다
    CONSTRAINT ck_fee_rate_created_by CHECK (created_by IS NOT NULL OR valid_from < '2026-12-01 00:00:00'),

    -- 취소 상태와 취소 기록은 같이 움직인다 (product의 ck_product_deleted_at과 같은 방식)
    CONSTRAINT ck_fee_rate_canceled
        CHECK ((status = 'CANCELED' AND canceled_at IS NOT NULL AND canceled_by IS NOT NULL)
            OR (status = 'ACTIVE' AND canceled_at IS NULL AND canceled_by IS NULL)),

    CONSTRAINT fk_fee_rate_category    FOREIGN KEY (category_id) REFERENCES category (category_id),
    CONSTRAINT fk_fee_rate_created_by  FOREIGN KEY (created_by)  REFERENCES admin (admin_id),
    CONSTRAINT fk_fee_rate_canceled_by FOREIGN KEY (canceled_by) REFERENCES admin (admin_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '카테고리별 수수료율 이력 (끝은 다음 요율의 시작, POL-03)';


-- [초기 요율] POL-03 처음 값: 의류 12%, 식품 8%, 기타 10%
-- 기준 데이터라 마이그레이션에 둔다 (conventions.md 18장 "기준 데이터"). 없으면 주문을 하나도 만들 수 없다.
-- 시작은 서비스 시작 전 과거 시각: "처음부터 유효". created_by는 NULL (ck_fee_rate_created_by가 허용하는 유일한 경우)
-- category_id 1, 2, 3은 V5에서 직접 정한 번호다
INSERT INTO fee_rate (category_id, rate_bps, valid_from, status, created_by, created_at) VALUES
    (1, 1200, '2026-01-01 00:00:00', 'ACTIVE', NULL, '2026-01-01 00:00:00'),
    (2,  800, '2026-01-01 00:00:00', 'ACTIVE', NULL, '2026-01-01 00:00:00'),
    (3, 1000, '2026-01-01 00:00:00', 'ACTIVE', NULL, '2026-01-01 00:00:00');