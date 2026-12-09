-- =====================================================================
-- V8: 결제, 판매자별 주문, 주문 상품 (#9 9-1)
--
-- 근거 문서: docs/erd.md 4장, docs/state-machines.md 1~3장 (T-01 ~ T-26)
--           POL-01(주문 구조), POL-05(주문 시점 요율), POL-07(배송비), POL-09(구매 확정), POL-39(Toss 응답 없음)
--
-- [세 테이블을 한 파일에 둔 이유]
-- 주문 생성(9-3)이 세 테이블을 한 트랜잭션에서 함께 만들고, 결제 승인(9-5)이 함께 바꾼다.
-- 서로 외래 키로 이어져 있어서 하나만 있으면 쓸모가 없다. "한 가지 목적 = 주문 기록"이다.
--
-- [이 테이블들은 돈의 기록이라 지우지 않는다]
-- 실패·취소도 상태로 남긴다. 정산(#10~)과 대사(Toss와 맞추기)가 이 기록을 본다.
-- =====================================================================


-- ---------------------------------------------------------------------
-- payment: 결제 1건 (구매자가 Toss 결제창에서 한 번 결제한 단위)
--
-- 상태 (state-machines.md 1장)
--   (주문서 생성) → READY ─┬→ APPROVED ─→ PARTIAL_CANCELED ─→ CANCELED   (P2 환불)
--                          └→ FAILED (Toss가 명확히 실패)
--   Toss가 응답하지 않으면 READY 그대로 (POL-39). 다시 요청이 오면 Toss 조회로 먼저 확인한다
-- ---------------------------------------------------------------------
CREATE TABLE payment (
    payment_id       BIGINT        NOT NULL AUTO_INCREMENT COMMENT '결제 ID',

    -- Toss에 보내는 orderId. 서버가 만든다 (9-3). 프론트가 정한 값을 쓰지 않는다
    -- 유니크: 같은 주문번호로 결제가 두 번 승인되는 것을 막는 마지막 방어선 (ERD)
    order_no         VARCHAR(64)   NOT NULL COMMENT 'Toss orderId (서버가 만듦)',

    member_id        BIGINT        NOT NULL COMMENT '구매자 회원 ID',

    -- 서버가 상품 가격으로 계산한 결제 금액 (FR-ORD-04). = 판매자별 주문들의 (상품 금액 + 배송비) 합계
    -- 결제 승인 때 프론트가 보낸 금액과 이 값을 비교한다 (다르면 409)
    total_amount     BIGINT        NOT NULL COMMENT '결제 금액 (서버 계산)',

    -- 배송지: 결제 1건에 하나 (ERD 0.4). 개인정보라 로그에 남기지 않는다 (conventions.md 10장)
    receiver_name    VARCHAR(50)   NOT NULL COMMENT '받는 사람',
    receiver_phone   VARCHAR(20)   NOT NULL COMMENT '받는 사람 연락처',
    zip_code         VARCHAR(10)   NOT NULL COMMENT '우편번호',
    address          VARCHAR(200)  NOT NULL COMMENT '기본 주소',
    address_detail   VARCHAR(200)  NULL COMMENT '상세 주소',

    -- Toss paymentKey. 승인 요청 "직전"에 저장한다 (POL-39).
    -- 값이 있다 = 승인을 요청한 적이 있다 → 다시 요청이 오면 승인 대신 Toss 조회부터 한다
    -- 유니크: 하나의 Toss 결제가 우리 결제 두 건에 붙는 것을 막는다
    pg_payment_key   VARCHAR(200)  NULL COMMENT 'Toss paymentKey (승인 요청 직전에 저장, POL-39)',

    status           VARCHAR(30)   NOT NULL COMMENT 'READY, APPROVED, FAILED, PARTIAL_CANCELED, CANCELED',

    -- Toss 응답의 approvedAt을 그대로 저장한다 (서버 시각 아님). Toss 거래 조회와 날짜가 맞아야 대사가 된다 (POL-25)
    approved_at      DATETIME      NULL COMMENT 'Toss 승인 시각 (Toss 응답 값)',

    -- Toss 실패 코드 (예: REJECT_CARD_COMPANY). 구매자 문의 때 실패 이유를 보려고 (ERD에 없던 칸, 9-1에서 추가)
    -- Toss 실패 "메시지"는 저장하지 않는다: 카드사 안내 문구 등 길고 바뀌는 글이라 코드만 둔다
    failure_code     VARCHAR(100)  NULL COMMENT 'Toss 실패 코드 (FAILED일 때)',

    created_at       DATETIME      NOT NULL COMMENT '주문서 생성 시각',
    updated_at       DATETIME      NOT NULL COMMENT '마지막으로 바꾼 시각',

    PRIMARY KEY (payment_id),

    CONSTRAINT uk_payment_order_no       UNIQUE (order_no),
    CONSTRAINT uk_payment_pg_payment_key UNIQUE (pg_payment_key),   -- NULL끼리는 중복으로 보지 않는다

    -- 내 주문 목록 (9-6): 회원별, 최신순. 회원 외래 키의 인덱스도 이것이 맡는다
    INDEX idx_payment_member_created (member_id, created_at),

    -- Toss orderId 규칙: 영문 대소문자, 숫자, -, _ 로 6~64자. 어기면 Toss가 결제창에서 거부한다
    CONSTRAINT ck_payment_order_no CHECK (REGEXP_LIKE(order_no, '^[A-Za-z0-9_-]{6,64}$')),

    CONSTRAINT ck_payment_total_amount CHECK (total_amount > 0),

    CONSTRAINT ck_payment_status
        CHECK (status IN ('READY', 'APPROVED', 'FAILED', 'PARTIAL_CANCELED', 'CANCELED')),

    -- 승인을 거친 상태(승인, 일부 취소, 전체 취소)면 승인 시각과 Toss 결제 번호가 반드시 있다.
    -- "승인됐는데 Toss 쪽 번호가 없는" 결제는 대사(Toss와 맞추기)를 할 수 없다
    CONSTRAINT ck_payment_approved
        CHECK (status NOT IN ('APPROVED', 'PARTIAL_CANCELED', 'CANCELED')
            OR (approved_at IS NOT NULL AND pg_payment_key IS NOT NULL)),

    CONSTRAINT fk_payment_member FOREIGN KEY (member_id) REFERENCES member (member_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '결제 1건 (여러 판매자 상품 포함, POL-01)';


-- ---------------------------------------------------------------------
-- seller_order: 판매자별 주문 (배송과 배송비의 단위, POL-07)
--
-- 상태 (state-machines.md 2장)
--   (주문서 생성) → PAYMENT_PENDING ─┬→ PAID → SHIPPED → DELIVERED
--                                    └→ CANCELED (결제 실패)
-- ---------------------------------------------------------------------
CREATE TABLE seller_order (
    seller_order_id    BIGINT       NOT NULL AUTO_INCREMENT COMMENT '판매자별 주문 ID',
    payment_id         BIGINT       NOT NULL COMMENT '결제 ID',
    seller_id          BIGINT       NOT NULL COMMENT '판매자 ID',

    item_amount        BIGINT       NOT NULL COMMENT '이 판매자 상품 금액 합계',

    -- 주문 시점 배송비 (상품의 배송비를 복사). 상품 배송비가 나중에 바뀌어도 이 주문은 그대로
    shipping_fee       BIGINT       NOT NULL COMMENT '배송비 (주문 시점)',

    status             VARCHAR(30)  NOT NULL COMMENT 'PAYMENT_PENDING, PAID, SHIPPED, DELIVERED, CANCELED',

    courier            VARCHAR(30)  NULL COMMENT '택배사 (FR-DLV-01)',
    tracking_no        VARCHAR(50)  NULL COMMENT '송장번호',
    shipped_at         DATETIME     NULL COMMENT '발송 시각',

    -- 자동 구매 확정의 기준 (POL-09: 배송 완료 날짜 + 7일 00:00)
    delivered_at       DATETIME     NULL COMMENT '배송 완료 시각',
    -- 배송 완료를 누가 처리했나. 관리자면 작업 기록에 관리자 ID가 남는다 (E-05)
    delivered_by_type  VARCHAR(30)  NULL COMMENT 'SELLER, ADMIN',

    created_at         DATETIME     NOT NULL,
    updated_at         DATETIME     NOT NULL,

    PRIMARY KEY (seller_order_id),

    -- 한 결제 안에서 판매자마다 판매자별 주문은 하나. 주문 생성(9-3)이 판매자로 묶을 때 실수하면 여기서 막힌다.
    -- payment_id가 맨 앞이라 결제 외래 키의 인덱스도 이것이 맡는다
    CONSTRAINT uk_seller_order_payment_seller UNIQUE (payment_id, seller_id),

    -- [9-1 약점 2 (나)] order_item의 복합 외래 키가 가리킬 짝 (판매자별 주문 ID, 판매자 ID).
    -- seller_order_id는 기본 키라 혼자서도 이미 하나뿐이다. 그래서 "중복 금지"라는 새 규칙이 생기는 건 아니다.
    -- 외래 키가 이 "짝"을 빠르게 찾으려면 짝으로 된 유니크 인덱스가 필요해서 둔다.
    -- (V5 product의 uk_product_id_seller와 같은 이유)
    CONSTRAINT uk_seller_order_id_seller UNIQUE (seller_order_id, seller_id),

    -- 판매자 주문 관리 화면 (FR-DLV-03): "내 PAID 주문". 판매자 외래 키의 인덱스도 이것이 맡는다
    INDEX idx_seller_order_seller_status (seller_id, status),

    CONSTRAINT ck_seller_order_item_amount  CHECK (item_amount > 0),
    -- 범위(0 ~ 10만)는 상품 등록 때 검사했다. 여기는 기록이라, 나중에 정책이 바뀌어도 옛 주문이 막히지 않게 0 이상만
    CONSTRAINT ck_seller_order_shipping_fee CHECK (shipping_fee >= 0),

    CONSTRAINT ck_seller_order_status
        CHECK (status IN ('PAYMENT_PENDING', 'PAID', 'SHIPPED', 'DELIVERED', 'CANCELED')),

    CONSTRAINT ck_seller_order_delivered_by
        CHECK (delivered_by_type IS NULL OR delivered_by_type IN ('SELLER', 'ADMIN')),

    -- 발송했거나 배송 완료면, 택배사·송장번호·발송 시각이 있다 (T-13)
    CONSTRAINT ck_seller_order_shipped
        CHECK (status NOT IN ('SHIPPED', 'DELIVERED')
            OR (courier IS NOT NULL AND tracking_no IS NOT NULL AND shipped_at IS NOT NULL)),

    -- 배송 완료면 완료 시각과 처리자가 있다 (T-14). 완료 시각이 없으면 자동 구매 확정 날짜를 계산할 수 없다
    CONSTRAINT ck_seller_order_delivered
        CHECK (status <> 'DELIVERED' OR (delivered_at IS NOT NULL AND delivered_by_type IS NOT NULL)),

    CONSTRAINT fk_seller_order_payment FOREIGN KEY (payment_id) REFERENCES payment (payment_id),
    CONSTRAINT fk_seller_order_seller  FOREIGN KEY (seller_id)  REFERENCES seller (seller_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '판매자별 주문 (배송·배송비 단위, POL-07)';


-- ---------------------------------------------------------------------
-- order_item: 주문 상품 (수수료 계산, 구매 확정, 환불의 단위)
--
-- [주문 시점 값을 복사해 둔다] (POL-05)
-- 상품명, 가격, 카테고리, 요율을 주문할 때 복사한다. 판매자가 상품을 고치거나 관리자가 요율을 바꿔도
-- 이미 들어간 주문의 정산은 바뀌지 않는다. 정산은 이 테이블만 보고 product·fee_rate를 다시 보지 않는다.
--
-- [판매자 ID도 복사해 둔다] (9-1 약점 2 (나))
-- "판매자 A의 판매자별 주문 안에 판매자 B의 상품"이 들어가면 A가 B의 대금을 정산받는다.
-- seller_id 칸 하나를 복합 외래 키 두 개가 함께 써서 "상품의 판매자 = 판매자별 주문의 판매자"를 DB가 확인한다.
--
-- 상태 (state-machines.md 3장)
--   ORDERED ─→ CONFIRMED (구매자 확정 또는 자동 확정, 이때 정산 항목 생성)
--   (P2 환불: ORDERED ↔ REFUND_REQUESTED → REFUNDED)
-- ---------------------------------------------------------------------
CREATE TABLE order_item (
    order_item_id         BIGINT        NOT NULL AUTO_INCREMENT COMMENT '주문 상품 ID',
    seller_order_id       BIGINT        NOT NULL COMMENT '판매자별 주문 ID',
    product_id            BIGINT        NOT NULL COMMENT '상품 ID',

    -- [9-1 약점 2 (나)] 이 상품의 판매자. product와 seller_order에 이미 있는 값을 한 번 더 저장한다.
    -- 같은 값을 두 번 저장하면 보통 "둘이 달라지는" 위험이 생기지만, 여기서는 아래 외래 키 두 개가
    -- 다른 값을 넣지 못하게 막아서 그 위험이 없다. 오히려 "달라지지 않음"을 DB가 보장하는 장치다.
    -- 9-3 주문 생성은 이 값을 상품 테이블의 seller_id로 채운다
    seller_id             BIGINT        NOT NULL COMMENT '판매자 ID (상품·판매자별 주문과 같음을 외래 키가 확인)',

    product_name          VARCHAR(100)  NOT NULL COMMENT '주문 시점 상품명',
    unit_price            BIGINT        NOT NULL COMMENT '주문 시점 가격',
    quantity              INT           NOT NULL COMMENT '수량 (1 ~ 99)',
    amount                BIGINT        NOT NULL COMMENT 'unit_price × quantity',

    -- 주문 시점 카테고리와 요율 (POL-05). 수수료 = amount × fee_rate_bps / 10000 (원 미만 버림, POL-04)
    -- category_id에 외래 키를 걸지 않는다: 주문 시점 값을 그대로 보관하는 기록이라 (ERD)
    category_id           BIGINT        NOT NULL COMMENT '주문 시점 카테고리 ID (외래 키 없음)',
    fee_rate_bps          INT           NOT NULL COMMENT '주문 시점 수수료율 (1% = 100)',

    status                VARCHAR(30)   NOT NULL COMMENT 'ORDERED, CONFIRMED, REFUND_REQUESTED, REFUNDED',

    auto_confirm_at       DATETIME      NULL COMMENT '자동 구매 확정 예정 시각 (배송 완료 때 계산, POL-09)',
    -- 규칙상 확정 시각: 직접 확정 = 누른 시각, 자동 확정 = auto_confirm_at. 정산 기간은 이 값으로 나눈다 (POL-16)
    confirmed_at          DATETIME      NULL COMMENT '규칙상 확정 시각 (POL-09)',
    confirm_processed_at  DATETIME      NULL COMMENT '실제로 처리된 시각',
    confirm_type          VARCHAR(30)   NULL COMMENT 'MANUAL, AUTO',

    created_at            DATETIME      NOT NULL,
    updated_at            DATETIME      NOT NULL,

    PRIMARY KEY (order_item_id),

    -- 자동 구매 확정 배치 (NFR-PERF-04): "ORDERED이고 확정할 때가 된 것"
    INDEX idx_order_item_status_auto_confirm (status, auto_confirm_at),

    CONSTRAINT ck_order_item_unit_price CHECK (unit_price > 0),
    CONSTRAINT ck_order_item_quantity   CHECK (quantity BETWEEN 1 AND 99),

    -- 금액은 항상 가격 × 수량 (E-01). 계산 실수를 DB가 마지막으로 막는다
    CONSTRAINT ck_order_item_amount CHECK (amount = unit_price * quantity),

    -- 요율로 말이 되는 범위만. 정책 상한(30%)은 앱 (9-0과 같은 판단)
    CONSTRAINT ck_order_item_fee_rate CHECK (fee_rate_bps BETWEEN 1 AND 10000),

    CONSTRAINT ck_order_item_status
        CHECK (status IN ('ORDERED', 'CONFIRMED', 'REFUND_REQUESTED', 'REFUNDED')),

    CONSTRAINT ck_order_item_confirm_type CHECK (confirm_type IS NULL OR confirm_type IN ('MANUAL', 'AUTO')),

    -- 확정 상태면 확정 시각·처리 시각·방식이 모두 있다. 확정 시각이 없으면 정산 기간에 넣을 수 없다
    CONSTRAINT ck_order_item_confirmed
        CHECK (status <> 'CONFIRMED'
            OR (confirmed_at IS NOT NULL AND confirm_processed_at IS NOT NULL AND confirm_type IS NOT NULL)),

    -- [9-1 약점 2 (나)] 복합 외래 키 ①: (판매자별 주문 ID, 판매자 ID) 짝이 seller_order에 있어야 한다
    --   → 이 주문 상품의 판매자 = 판매자별 주문의 판매자
    --   가리키는 곳: seller_order의 uk_seller_order_id_seller
    --   외래 키 칸 (seller_order_id, seller_id)에 인덱스가 자동으로 생긴다 → "이 판매자별 주문의 상품들" 조회에도 쓰인다
    CONSTRAINT fk_order_item_seller_order
        FOREIGN KEY (seller_order_id, seller_id) REFERENCES seller_order (seller_order_id, seller_id),

    -- [9-1 약점 2 (나)] 복합 외래 키 ②: (상품 ID, 판매자 ID) 짝이 product에 있어야 한다
    --   → 이 주문 상품의 판매자 = 상품의 판매자
    --   가리키는 곳: V5 product의 uk_product_id_seller (8-1 상품 이미지와 같은 짝)
    --   그리고 한 번이라도 팔린 상품은 지울 수 없게 된다 (그래서 상품 삭제는 상태로, ERD)
    CONSTRAINT fk_order_item_product
        FOREIGN KEY (product_id, seller_id) REFERENCES product (product_id, seller_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '주문 상품 (주문 시점 이름·가격·카테고리·요율·판매자 복사, POL-05)';