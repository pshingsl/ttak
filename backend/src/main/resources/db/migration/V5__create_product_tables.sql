-- =====================================================================
-- V5: 카테고리, 상품, 상품 이미지 (#8 상품)
--
-- 근거 문서: docs/erd.md 3장 (category, product, product_image), 설계 재검토 E-01, E-04, S-03, S-08
-- 규칙:     docs/conventions.md 18장
--
-- 수수료율(fee_rate)은 여기 없다. 수수료율을 쓰는 기능(관리자 등록, 주문 시점 요율)을 만들 때 따로 추가한다.
-- =====================================================================


-- ---------------------------------------------------------------------
-- category: 상품 카테고리. 수수료율이 카테고리별로 정해진다 (POL-03)
-- P1에서는 관리자가 카테고리를 추가하는 기능이 없다. 아래 기본 3개를 마이그레이션으로 넣는다.
-- ---------------------------------------------------------------------
CREATE TABLE category (
    category_id  BIGINT       NOT NULL AUTO_INCREMENT COMMENT '카테고리 ID',
    -- 코드는 바뀌지 않는 이름. 코드와 설정에서 카테고리를 가리킬 때 ID 대신 이걸 쓴다 (ID는 환경마다 다를 수 있음)
    code         VARCHAR(30)  NOT NULL COMMENT '코드 (CLOTHING, FOOD, ETC)',
    name         VARCHAR(50)  NOT NULL COMMENT '화면에 보이는 이름',

    PRIMARY KEY (category_id),
    CONSTRAINT uk_category_code UNIQUE (code)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '상품 카테고리';

-- [기본 카테고리를 마이그레이션에 넣는 이유]
-- conventions.md 18장은 "데모 데이터는 마이그레이션에 넣지 않는다"고 했다. 카테고리는 데모 데이터가 아니라
-- 서비스가 돌아가는 데 꼭 필요한 기준 데이터다. 운영·로컬·테스트 어디서든 같아야 하고, 없으면 상품을 등록할 수 없다.
-- 데모 데이터(데모 계정, 데모 상품)는 매일 초기화되지만, 카테고리는 초기화 대상이 아니다.
INSERT INTO category (code, name) VALUES
    ('CLOTHING', '의류'),
    ('FOOD', '식품'),
    ('ETC', '기타');


-- ---------------------------------------------------------------------
-- product: 상품
-- 삭제해도 행을 지우지 않고 상태만 DELETED로 바꾼다.
-- 한 번이라도 팔린 상품은 주문 상품(order_item, #9)이 외래 키로 가리켜서 지울 수 없기 때문이다 (ERD 0장).
-- ---------------------------------------------------------------------
CREATE TABLE product (
    product_id    BIGINT        NOT NULL AUTO_INCREMENT COMMENT '상품 ID',
    seller_id     BIGINT        NOT NULL COMMENT '판매자 ID',
    category_id   BIGINT        NOT NULL COMMENT '카테고리 ID',
    name          VARCHAR(100)  NOT NULL COMMENT '상품명',

    -- 금액은 원 단위 정수 (conventions.md 3장). BIGINT: 1억 원도 넉넉히 담는다
    price         BIGINT        NOT NULL COMMENT '가격 (원)',
    shipping_fee  BIGINT        NOT NULL COMMENT '배송비 (원). 0이면 무료 배송',

    status        VARCHAR(30)   NOT NULL COMMENT 'ON_SALE, STOPPED, DELETED',
    deleted_at    DATETIME      NULL COMMENT '삭제 시각 (기록용. 조회는 status로 거름)',

    created_at    DATETIME      NOT NULL COMMENT '등록 시각',
    updated_at    DATETIME      NOT NULL COMMENT '마지막으로 바꾼 시각',

    PRIMARY KEY (product_id),

    -- 공개 상품 목록: "이 카테고리의 판매 중인 상품" (NFR-PERF-07, api.md 4.6)
    -- 순서가 중요하다: category_id = ? AND status = ? 를 둘 다 인덱스로 찾는다.
    -- 판매자 ID로 찾는 "내 상품 목록"은 아래 외래 키가 만드는 seller_id 인덱스를 쓴다.
    INDEX idx_product_category_status (category_id, status),

    -- 가격 100원 ~ 1억 원 (conventions.md 9장 입력값 범위, E-01, S-08)
    -- 100원 미만을 막는 이유: 수수료가 0원이 되는 1원짜리 상품으로 정산을 우회하는 것을 막는다
    CONSTRAINT ck_product_price CHECK (price BETWEEN 100 AND 100000000),
    CONSTRAINT ck_product_shipping_fee CHECK (shipping_fee BETWEEN 0 AND 100000),

    CONSTRAINT ck_product_status CHECK (status IN ('ON_SALE', 'STOPPED', 'DELETED')),

    -- 삭제 상태면 삭제 시각이 있어야 한다. 읽는 법: "삭제가 아니거나, 삭제 시각이 있어야 한다"
    CONSTRAINT ck_product_deleted_at CHECK (status <> 'DELETED' OR deleted_at IS NOT NULL),

    -- 공백만 있는 상품명은 목록에서 빈 칸으로 보인다. 요청 검증(@NotBlank)이 먼저 막고, 이건 마지막 방어선이다
    CONSTRAINT ck_product_name CHECK (CHAR_LENGTH(TRIM(name)) > 0),

    CONSTRAINT fk_product_seller FOREIGN KEY (seller_id) REFERENCES seller (seller_id),
    CONSTRAINT fk_product_category FOREIGN KEY (category_id) REFERENCES category (category_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '상품 (삭제는 상태로만)';


-- ---------------------------------------------------------------------
-- product_image: 상품 이미지 (E-04, S-03)
--
-- [업로드와 연결을 나눈 이유] (E-04)
-- 1. 업로드할 때: 파일을 저장하고 이 행을 만든다. 올린 판매자(seller_id)를 기록하고, 상품은 아직 없다(product_id NULL).
-- 2. 상품 등록할 때: "내가 올렸고 아직 아무 상품에도 안 쓴" 이미지만 연결한다 (UPDATE ... WHERE seller_id = 나 AND product_id IS NULL).
-- 업로드 기록이 없으면, 상품 등록 요청에 남이 올린 이미지 ID를 넣어도 막을 방법이 없다.
-- ---------------------------------------------------------------------
CREATE TABLE product_image (
    product_image_id  BIGINT        NOT NULL AUTO_INCREMENT COMMENT '상품 이미지 ID',

    -- 올린 판매자. 상품에 연결할 때 "내가 올린 이미지인지" 확인하는 기준이다 (E-04)
    seller_id         BIGINT        NOT NULL COMMENT '올린 판매자 ID',

    -- 연결된 상품. 업로드 직후에는 NULL
    product_id        BIGINT        NULL COMMENT '연결된 상품 ID. 업로드 직후에는 NULL',

    -- 저장소 안의 경로. 예: products/2026/12/0b6f...e1.jpg
    -- 서버가 만든 무작위 이름만 쓴다. 사용자가 보낸 파일 이름은 쓰지 않는다 (../ 경로 조작 방지, S-03)
    -- 전체 URL은 저장하지 않는다. 저장소나 도메인이 바뀌어도 DB를 고치지 않게, 응답할 때 앞부분 주소를 붙인다
    storage_key       VARCHAR(300)  NOT NULL COMMENT '저장소 안의 파일 경로 (서버가 만든 무작위 이름)',

    -- 파일 앞부분(매직 바이트)으로 확인한 실제 형식. 확장자나 요청의 Content-Type이 아니다 (S-03)
    -- 내려줄 때 이 값을 Content-Type으로 그대로 쓴다
    content_type      VARCHAR(30)   NOT NULL COMMENT '확인한 실제 형식: image/jpeg, image/png, image/webp',

    size_bytes        INT           NOT NULL COMMENT '파일 크기 (바이트)',

    -- 상품 안에서 보여주는 순서. 연결할 때 정한다. P1은 대표 이미지 한 장이라 항상 0
    sort_order        INT           NULL COMMENT '보여주는 순서. 상품에 연결될 때 정함',
    is_main           BOOLEAN       NOT NULL DEFAULT FALSE COMMENT '대표 이미지 여부',

    created_at        DATETIME      NOT NULL COMMENT '업로드 시각',

    -- [생성 컬럼: 대표 이미지는 상품마다 하나] (E-02 사업자번호와 같은 방식)
    -- 대표면 product_id, 아니면 NULL. 여기에 UNIQUE를 걸면 같은 상품의 대표 이미지가 둘이 될 수 없다.
    -- 대표가 아닌 이미지는 모두 NULL이라 UNIQUE에 걸리지 않는다.
    main_product_id   BIGINT
        GENERATED ALWAYS AS (CASE WHEN is_main THEN product_id END) STORED
        COMMENT '대표 이미지면 상품 ID, 아니면 NULL. 상품당 대표 하나 검사용',

    PRIMARY KEY (product_image_id),

    CONSTRAINT uk_product_image_storage_key UNIQUE (storage_key),
    -- 같은 상품 안에서 순서가 겹치지 않게. 연결 전(product_id NULL)인 이미지는 NULL이라 걸리지 않는다
    CONSTRAINT uk_product_image_sort UNIQUE (product_id, sort_order),
    CONSTRAINT uk_product_image_main UNIQUE (main_product_id),

    -- SVG(스크립트를 넣을 수 있음), GIF, HTML 등은 DB도 거부한다 (S-03). 업로드 검증(8-2)이 먼저 막는다
    CONSTRAINT ck_product_image_content_type
        CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp')),

    -- 0바이트 파일은 이미지가 아니다. 5MB 상한은 업로드 설정과 검증(8-2)에서 막는다
    CONSTRAINT ck_product_image_size CHECK (size_bytes > 0),

    -- 상품에 연결되지 않은 이미지는 순서도 대표 여부도 가질 수 없다.
    -- 읽는 법: "상품에 연결됐거나, (순서가 없고 대표도 아니어야) 한다"
    CONSTRAINT ck_product_image_link
        CHECK (product_id IS NOT NULL OR (sort_order IS NULL AND is_main = FALSE)),

    CONSTRAINT fk_product_image_seller FOREIGN KEY (seller_id) REFERENCES seller (seller_id),
    CONSTRAINT fk_product_image_product FOREIGN KEY (product_id) REFERENCES product (product_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '상품 이미지 (업로드 때 생성, 상품 등록 때 연결)';