-- =====================================================================
-- V5: 카테고리, 상품, 상품 이미지 (#8 8-1)
--
-- 근거 문서: docs/erd.md 3장 "상품과 수수료율" (category, product, product_image)
--           설계 재검토 E-01(값 범위 CHECK), E-04(이미지 업로드와 연결), S-03(이미지 검증), S-08(입력값 범위)
-- 규칙:     docs/conventions.md 18장
--
-- fee_rate(수수료율)는 이 파일에 없다. 초기 요율을 넣으려면 created_by(관리자 FK) 문제를 먼저 정해야 해서,
-- 주문(#9)이나 수수료율 관리 기능에서 따로 만든다 (8-1 결정 필요 사항).
-- =====================================================================


-- ---------------------------------------------------------------------
-- category: 카테고리 (수수료율이 카테고리별로 다르다, POL-03)
-- P1에는 카테고리 관리 화면이 없어서, 정해진 3개를 여기서 넣는다.
-- ---------------------------------------------------------------------
CREATE TABLE category (
    category_id  BIGINT       NOT NULL AUTO_INCREMENT COMMENT '카테고리 ID',
    -- 코드는 프로그램이 쓰는 이름 (바뀌지 않음), name은 화면에 보이는 이름 (바뀔 수 있음)
    code         VARCHAR(30)  NOT NULL COMMENT '카테고리 코드 (CLOTHING, FOOD, ETC)',
    name         VARCHAR(50)  NOT NULL COMMENT '화면에 보이는 이름',

    PRIMARY KEY (category_id),
    CONSTRAINT uk_category_code UNIQUE (code)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '상품 카테고리';

-- [기본 데이터를 마이그레이션에 넣는 이유]
-- conventions.md 15장은 "데모 데이터는 마이그레이션에 넣지 않고 db/seed/에" 둔다.
-- 카테고리는 데모 데이터가 아니라 서비스가 돌아가는 데 꼭 필요한 기준 데이터다. 없으면 상품을 하나도 등록할 수 없다.
-- 서버를 새로 만들 때(NFR-AVL-04) 빠뜨리지 않게 테이블과 함께 만든다.
--
-- [ID를 직접 적는 이유]
-- api.md 예시(categoryId: 1)와 수수료율 초기값이 이 번호에 기대게 된다. AUTO_INCREMENT에 맡기면
-- 설정(auto_increment_increment)에 따라 1, 2, 3이 아닐 수도 있다.
INSERT INTO category (category_id, code, name) VALUES
    (1, 'CLOTHING', '의류'),
    (2, 'FOOD',     '식품'),
    (3, 'ETC',      '기타');


-- ---------------------------------------------------------------------
-- product: 상품
--
-- [지우지 않고 상태로 삭제] (ERD 0장)
-- 한 번이라도 팔린 상품은 order_item이 외래 키로 가리켜서 실제로 지울 수 없다.
-- 그래서 status = 'DELETED'로 바꾸고, 조회는 상태로 거른다.
-- ---------------------------------------------------------------------
CREATE TABLE product (
    product_id    BIGINT        NOT NULL AUTO_INCREMENT COMMENT '상품 ID',
    seller_id     BIGINT        NOT NULL COMMENT '판매자 ID',
    category_id   BIGINT        NOT NULL COMMENT '카테고리 ID',
    name          VARCHAR(100)  NOT NULL COMMENT '상품명',

    -- 금액은 원 단위 정수 (POL-02). Money 타입으로 읽고 쓴다 (conventions.md 3장)
    price         BIGINT        NOT NULL COMMENT '가격 (원). 100원 ~ 1억 원',
    shipping_fee  BIGINT        NOT NULL COMMENT '배송비 (원). 0원 ~ 10만 원',

    status        VARCHAR(30)   NOT NULL COMMENT 'ON_SALE, STOPPED, DELETED',
    deleted_at    DATETIME      NULL COMMENT '삭제 시각 (기록용. 조회는 status로 거름)',

    created_at    DATETIME      NOT NULL COMMENT '등록 시각',
    updated_at    DATETIME      NOT NULL COMMENT '마지막으로 바꾼 시각',

    PRIMARY KEY (product_id),

    -- 상품 목록 (GET /api/products?categoryId=&...) : 카테고리 + 판매 중
    -- InnoDB의 보조 인덱스에는 기본 키(product_id)가 맨 끝에 자동으로 붙는다.
    -- 그래서 이 인덱스는 실제로 (category_id, status, product_id) 순서라, "최신순(product_id DESC)"으로 정렬해도 인덱스를 탄다.
    INDEX idx_product_category_status (category_id, status),

    -- [복합 외래 키를 위한 유니크] product_id만으로도 유일하지만, product_image가
    -- (product_id, seller_id) 두 칸을 함께 가리키려면 그 두 칸에 유니크 인덱스가 있어야 한다 (MySQL 규칙).
    -- seller_id가 맨 뒤라 판매자별 조회에는 쓰이지 않는다. 판매자별 조회는 아래 외래 키의 인덱스가 맡는다.
    CONSTRAINT uk_product_id_seller UNIQUE (product_id, seller_id),

    -- 값 범위 (E-01, S-08, conventions.md 9장 입력값 범위). 요청 검증에서 먼저 막고, DB가 마지막으로 막는다
    CONSTRAINT ck_product_price        CHECK (price BETWEEN 100 AND 100000000),
    CONSTRAINT ck_product_shipping_fee CHECK (shipping_fee BETWEEN 0 AND 100000),
    CONSTRAINT ck_product_status       CHECK (status IN ('ON_SALE', 'STOPPED', 'DELETED')),
    CONSTRAINT ck_product_name         CHECK (CHAR_LENGTH(TRIM(name)) > 0),

    -- 삭제 상태와 삭제 시각은 항상 같이 움직인다.
    -- 읽는 법: "삭제됐으면 시각이 있고, 삭제 안 됐으면 시각이 없다"
    CONSTRAINT ck_product_deleted_at
        CHECK ((status = 'DELETED' AND deleted_at IS NOT NULL)
            OR (status <> 'DELETED' AND deleted_at IS NULL)),

    -- 외래 키 컬럼(seller_id)에는 인덱스가 자동으로 생긴다 → "내 상품 목록"(GET /api/seller/products)이 이걸 쓴다
    CONSTRAINT fk_product_seller   FOREIGN KEY (seller_id)   REFERENCES seller (seller_id),
    CONSTRAINT fk_product_category FOREIGN KEY (category_id) REFERENCES category (category_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '상품 (삭제는 status = DELETED)';


-- ---------------------------------------------------------------------
-- product_image: 상품 이미지
--
-- [업로드와 연결을 나눈다] (E-04)
--   1. 업로드:   파일 저장 + 행 생성. 올린 판매자(seller_id)만 있고 product_id는 NULL
--   2. 상품 등록: "내가 올렸고 아직 안 쓴" 이미지만 연결 (조건부 UPDATE, 8-3)
-- 업로드 기록이 없으면, 상품 등록 요청에 들어온 이미지가 그 판매자가 올린 것인지 확인할 방법이 없다.
--
-- [파일 경로만 저장한다]
-- 전체 URL(https://...)이 아니라 저장소 안의 경로(storage_key)만 둔다.
-- 저장소나 도메인이 바뀌어도 DB를 고칠 필요가 없다. 화면에 보낼 때 앞부분 주소를 붙인다.
-- ---------------------------------------------------------------------
CREATE TABLE product_image (
    product_image_id  BIGINT        NOT NULL AUTO_INCREMENT COMMENT '상품 이미지 ID',
    seller_id         BIGINT        NOT NULL COMMENT '올린 판매자 ID (E-04)',
    product_id        BIGINT        NULL COMMENT '연결된 상품 ID. 업로드 직후에는 NULL',

    -- 서버가 만든 무작위 경로만 쓴다 (예: products/2026/12/0b6f...e1.jpg). 사용자가 보낸 파일 이름은 쓰지 않는다 (S-03 4번)
    storage_key       VARCHAR(300)  NOT NULL COMMENT '저장소 안의 파일 경로 (서버가 만든 무작위 이름)',

    -- 파일 앞부분(매직 바이트)으로 확인한 실제 형식. 내려줄 때 이 값을 Content-Type으로 고정한다 (S-03 5번)
    content_type      VARCHAR(30)   NOT NULL COMMENT '확인한 실제 형식 (image/jpeg, image/png, image/webp)',

    -- 크기 상한(5MB)은 DB에 두지 않는다. 정책 값이라 설정(application.yml)에서 관리한다 (conventions.md 16장).
    -- DB에 두면 상한을 바꿀 때마다 마이그레이션이 필요하다. 0바이트 파일만 막는다
    size_bytes        INT           NOT NULL COMMENT '파일 크기 (바이트)',

    sort_order        INT           NULL COMMENT '보여주는 순서. 상품에 연결될 때 정함',
    is_main           BOOLEAN       NOT NULL DEFAULT FALSE COMMENT '대표 이미지 여부',

    created_at        DATETIME      NOT NULL COMMENT '업로드 시각',

    -- [대표 이미지는 상품마다 한 장] 생성 컬럼 + 유니크 (seller.active_business_number와 같은 방식)
    -- 대표면 product_id, 아니면 NULL → 유니크는 NULL끼리 중복으로 보지 않으므로 "대표끼리만" 겹치지 않는다
    main_product_id   BIGINT
        GENERATED ALWAYS AS (CASE WHEN is_main THEN product_id END) STORED
        COMMENT '대표 이미지면 product_id, 아니면 NULL. 유니크 검사용',

    PRIMARY KEY (product_image_id),

    CONSTRAINT uk_product_image_storage_key UNIQUE (storage_key),

    -- 한 상품 안에서 순서가 겹치지 않는다. 연결 전(product_id NULL)인 이미지끼리는 검사하지 않는다
    CONSTRAINT uk_product_image_sort UNIQUE (product_id, sort_order),
    CONSTRAINT uk_product_image_main UNIQUE (main_product_id),

    -- 허용 형식만 (S-03 2, 3번). SVG·GIF·HTML은 앱이 먼저 막고, 여기는 마지막 방어선
    CONSTRAINT ck_product_image_content_type
        CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp')),
    CONSTRAINT ck_product_image_size CHECK (size_bytes > 0),

    -- 연결 상태가 앞뒤가 맞는다:
    --   연결 전: 상품 없음, 순서 없음, 대표 아님
    --   연결 후: 상품 있음, 순서 있음
    CONSTRAINT ck_product_image_link
        CHECK ((product_id IS NULL AND sort_order IS NULL AND is_main = FALSE)
            OR (product_id IS NOT NULL AND sort_order IS NOT NULL)),

    CONSTRAINT fk_product_image_seller FOREIGN KEY (seller_id) REFERENCES seller (seller_id),

    -- [복합 외래 키] 이미지의 (상품, 판매자)가 상품 테이블의 (상품, 판매자)와 같아야 한다.
    -- = 이미지를 올린 판매자와 상품의 판매자가 같아야 한다. 내 이미지를 남의 상품에 붙일 수 없다.
    -- product_id가 NULL(연결 전)이면 MySQL은 이 외래 키를 검사하지 않는다 (두 칸 중 하나라도 NULL이면 건너뜀).
    -- 이 외래 키가 product_id 하나만 가리키는 외래 키 역할도 한다 (없는 상품은 가리킬 수 없음).
    CONSTRAINT fk_product_image_product
        FOREIGN KEY (product_id, seller_id) REFERENCES product (product_id, seller_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '상품 이미지 (업로드 후 상품 등록 때 연결, E-04)';