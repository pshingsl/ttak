-- =====================================================================
-- V9: 정산 항목 (#10 10-0)
--
-- 근거 문서: docs/erd.md 5장 settlement_item, docs/state-machines.md 4장 (T-30 ~ T-32)
--           POL-04(수수료, 원 미만 버림), POL-07(배송비 항목), POL-14(정산 기준 시각), POL-16
--
-- [왜 #10에 만드나]
-- 구매 확정(10-4)이 같은 트랜잭션에서 정산 항목을 만든다 (T-30). 정산(settlement)은 #11에서 만든다.
--
-- [정산의 원장] 한 번 만든 행의 금액은 고치지 않는다. 바뀔 일이 생기면 새 행(환불 차감, 조정)을 추가한다.
-- 상태만 PAYABLE → SETTLED(1차 확정) 또는 REFUND_RESERVED(관리자 환불, P2)로 바뀐다.
--
-- [아직 외래 키가 없는 칸] (10-0 결정 1)
--   settlement_id, source_settlement_id → #11 V10에서 settlement를 만든 뒤 ALTER로 건다
--   adjustment_id                       → P2 조정 테이블을 만들 때
--   #10 동안 이 칸들은 항상 NULL이다 (구매 확정은 SALE, SHIPPING_FEE만 만든다)
-- =====================================================================


-- ---------------------------------------------------------------------
-- 판매자 일치를 위한 짝 (10-0 결정 2)
-- 정산 항목의 (order_item_id, seller_id)가 가리킬 대상. order_item_id는 기본 키라 혼자서도 하나뿐이고,
-- "중복 금지"라는 새 규칙이 생기는 것은 아니다. 외래 키가 이 짝을 찾으려면 짝으로 된 유니크 인덱스가 필요하다
-- (V8 seller_order의 uk_seller_order_id_seller와 같은 이유)
-- ---------------------------------------------------------------------
ALTER TABLE order_item
    ADD CONSTRAINT uk_order_item_id_seller UNIQUE (order_item_id, seller_id);


CREATE TABLE settlement_item (
    settlement_item_id    BIGINT       NOT NULL AUTO_INCREMENT COMMENT '정산 항목 ID',
    seller_id             BIGINT       NOT NULL COMMENT '판매자 ID',
    item_type             VARCHAR(30)  NOT NULL COMMENT 'SALE, SHIPPING_FEE, REFUND_DEDUCTION, SHIPPING_FEE_REFUND, ADJUSTMENT, CARRY_OVER',

    -- 연결 칸: 종류마다 정확히 하나만 값이 있다 (ck_settlement_item_link)
    order_item_id         BIGINT       NULL COMMENT 'SALE, REFUND_DEDUCTION',
    seller_order_id       BIGINT       NULL COMMENT 'SHIPPING_FEE, SHIPPING_FEE_REFUND',
    adjustment_id         BIGINT       NULL COMMENT 'ADJUSTMENT (P2, 외래 키는 P2)',
    source_settlement_id  BIGINT       NULL COMMENT 'CARRY_OVER: 어느 정산에서 넘어왔나 (외래 키는 #11)',

    -- 금액 (POL-04). 차감 항목은 음수. 정산 금액 = 판매 금액 - 수수료 - 수수료 부가세
    sale_amount           BIGINT       NOT NULL COMMENT '판매 금액 (차감이면 음수)',
    fee_amount            BIGINT       NOT NULL COMMENT '수수료 (원 미만 버림, POL-04)',
    fee_vat_amount        BIGINT       NOT NULL COMMENT '수수료 부가세 (처음 0, POL-06)',
    settle_amount         BIGINT       NOT NULL COMMENT '정산 금액 = sale - fee - vat (음수 가능)',
    fee_rate_bps          INT          NULL COMMENT '계산에 쓴 요율 = 주문 상품의 주문 시점 요율 (POL-05). 요율로 계산한 항목만',

    -- 정산 기준 시각 (POL-14). SALE은 구매 확정의 규칙상 시각(order_item.confirmed_at)
    confirmed_at          DATETIME     NOT NULL COMMENT '정산 기준 시각',
    origin_period_start   DATETIME     NOT NULL COMMENT '원래 속한 정산 기간의 시작 (POL-14)',

    status                VARCHAR(30)  NOT NULL COMMENT 'PAYABLE, REFUND_RESERVED, SETTLED',
    settlement_id         BIGINT       NULL COMMENT '들어간 정산 (SETTLED일 때, 외래 키는 #11)',

    created_at            DATETIME     NOT NULL,
    updated_at            DATETIME     NOT NULL,

    PRIMARY KEY (settlement_item_id),

    -- 같은 주문 상품의 판매 항목은 하나 (구매 확정이 두 번 와도). NULL끼리는 중복으로 보지 않아 다른 종류에는 영향 없음 (ERD)
    CONSTRAINT uk_settlement_item_order_item_type   UNIQUE (order_item_id, item_type),
    -- 같은 판매자별 주문의 배송비 항목은 하나. 두 상품이 동시에 확정돼도 하나만 남는다 (POL-07)
    CONSTRAINT uk_settlement_item_seller_order_type UNIQUE (seller_order_id, item_type),

    -- 1차 확정 배치: "마감 이전이고 아직 정산되지 않은 항목"을 판매자별로 (POL-16, NFR-PERF-01)
    INDEX idx_settlement_item_status_confirmed_seller (status, confirmed_at, seller_id),
    -- 판매자별 미수금·다음 정산 예정 금액 (ERD "미수금 계산"). 판매자 외래 키의 인덱스도 이것이 맡는다
    INDEX idx_settlement_item_seller_status (seller_id, status),

    CONSTRAINT ck_settlement_item_type
        CHECK (item_type IN ('SALE', 'SHIPPING_FEE', 'REFUND_DEDUCTION', 'SHIPPING_FEE_REFUND', 'ADJUSTMENT', 'CARRY_OVER')),

    CONSTRAINT ck_settlement_item_status
        CHECK (status IN ('PAYABLE', 'REFUND_RESERVED', 'SETTLED')),

    -- 종류마다 정확히 하나의 연결 칸 (ERD "항목 종류" 표). 판매 항목에 배송비 칸이 같이 채워지는 실수를 막는다
    CONSTRAINT ck_settlement_item_link CHECK (
           (item_type IN ('SALE', 'REFUND_DEDUCTION')
                AND order_item_id IS NOT NULL AND seller_order_id IS NULL
                AND adjustment_id IS NULL AND source_settlement_id IS NULL)
        OR (item_type IN ('SHIPPING_FEE', 'SHIPPING_FEE_REFUND')
                AND seller_order_id IS NOT NULL AND order_item_id IS NULL
                AND adjustment_id IS NULL AND source_settlement_id IS NULL)
        OR (item_type = 'ADJUSTMENT'
                AND adjustment_id IS NOT NULL AND order_item_id IS NULL
                AND seller_order_id IS NULL AND source_settlement_id IS NULL)
        OR (item_type = 'CARRY_OVER'
                AND source_settlement_id IS NOT NULL AND order_item_id IS NULL
                AND seller_order_id IS NULL AND adjustment_id IS NULL)
    ),

    -- 요율로 수수료를 계산한 항목만 요율이 있다 (ERD, POL-05, POL-07). 값은 1 ~ 10000 (9-0과 같은 판단)
    -- [주의] CHECK는 결과가 "알 수 없음(NULL)"이면 통과시킨다. NULL BETWEEN 1 AND 10000은 알 수 없음이라
    --        IS NOT NULL을 따로 적지 않으면 요율 없는 판매 항목이 저장된다 (#10 10-0 테스트로 발견)
    CONSTRAINT ck_settlement_item_fee_rate CHECK (
           (item_type IN ('SALE', 'REFUND_DEDUCTION') AND fee_rate_bps IS NOT NULL AND fee_rate_bps BETWEEN 1 AND 10000)
        OR (item_type IN ('SHIPPING_FEE', 'SHIPPING_FEE_REFUND', 'ADJUSTMENT', 'CARRY_OVER') AND fee_rate_bps IS NULL)
    ),

    -- 정산 금액 = 판매 금액 - 수수료 - 부가세. 계산 실수를 DB가 마지막으로 막는다
    CONSTRAINT ck_settlement_item_settle_amount
        CHECK (settle_amount = sale_amount - fee_amount - fee_vat_amount),

    -- 부호: 판매·배송비는 판매 금액 양수·수수료 0 이상, 환불 차감은 반대. 조정·이월은 #11·P2에서 정한다
    CONSTRAINT ck_settlement_item_sign CHECK (
           (item_type IN ('SALE', 'SHIPPING_FEE')
                AND sale_amount > 0 AND fee_amount >= 0 AND fee_vat_amount >= 0)
        OR (item_type IN ('REFUND_DEDUCTION', 'SHIPPING_FEE_REFUND')
                AND sale_amount < 0 AND fee_amount <= 0 AND fee_vat_amount <= 0)
        OR (item_type IN ('ADJUSTMENT', 'CARRY_OVER'))
    ),

    -- 배송비에는 수수료가 붙지 않는다 (POL-07)
    CONSTRAINT ck_settlement_item_shipping_no_fee CHECK (
        item_type NOT IN ('SHIPPING_FEE', 'SHIPPING_FEE_REFUND') OR (fee_amount = 0 AND fee_vat_amount = 0)
    ),

    -- 정산에 들어갔으면(SETTLED) 어느 정산인지 있고, 아니면 없다 (T-31)
    CONSTRAINT ck_settlement_item_settled CHECK (
           (status = 'SETTLED' AND settlement_id IS NOT NULL)
        OR (status <> 'SETTLED' AND settlement_id IS NULL)
    ),

    CONSTRAINT fk_settlement_item_seller FOREIGN KEY (seller_id) REFERENCES seller (seller_id),

    -- 판매자 일치 (10-0 결정 2): 정산 항목의 판매자 = 그 주문 상품의 판매자
    -- order_item_id가 NULL인 행(배송비 등)은 외래 키 검사를 하지 않는다 (MySQL: 칸 하나라도 NULL이면 건너뜀)
    CONSTRAINT fk_settlement_item_order_item
        FOREIGN KEY (order_item_id, seller_id) REFERENCES order_item (order_item_id, seller_id),
    -- 정산 항목의 판매자 = 그 판매자별 주문의 판매자 (V8 uk_seller_order_id_seller를 가리킴)
    CONSTRAINT fk_settlement_item_seller_order
        FOREIGN KEY (seller_order_id, seller_id) REFERENCES seller_order (seller_order_id, seller_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '정산 항목 (정산의 원장. 금액은 고치지 않고 새 행으로)';