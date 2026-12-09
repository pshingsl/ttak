-- =====================================================================
-- V7: 장바구니 (#9 9-1)
--
-- 근거 문서: docs/erd.md 3장 cart_item, FR-ORD-01, POL-38(자기 상품 금지), 설계 재검토 E-01(수량 범위)
--
-- [장바구니는 "가격"을 저장하지 않는다]
-- 담을 때의 가격을 저장하면, 판매자가 가격을 바꾼 뒤 옛 가격으로 주문하는 길이 생긴다.
-- 주문을 만들 때(9-3) 서버가 상품 테이블의 "지금 가격"으로 다시 계산한다 (FR-ORD-04).
-- =====================================================================

CREATE TABLE cart_item (
    cart_item_id  BIGINT    NOT NULL AUTO_INCREMENT COMMENT '장바구니 항목 ID',
    member_id     BIGINT    NOT NULL COMMENT '담은 회원 ID',
    product_id    BIGINT    NOT NULL COMMENT '상품 ID',
    quantity      INT       NOT NULL COMMENT '수량 (1 ~ 99)',
    created_at    DATETIME  NOT NULL COMMENT '처음 담은 시각',

    PRIMARY KEY (cart_item_id),

    -- 같은 회원이 같은 상품을 또 담으면 새 행이 아니라 수량만 늘린다 (ERD).
    -- 동시에 두 번 "담기"를 눌러도 행이 두 개 생기지 않게 DB가 막는다 (9-2에서 INSERT ... ON DUPLICATE KEY 또는 조회 후 처리).
    -- member_id가 맨 앞이라 "내 장바구니 조회"와 회원 외래 키의 인덱스도 이것이 맡는다
    CONSTRAINT uk_cart_item_member_product UNIQUE (member_id, product_id),

    -- 수량 범위 (E-01, conventions.md 9장 입력값 범위). 요청 검증이 먼저 막고 DB가 마지막으로 막는다
    CONSTRAINT ck_cart_item_quantity CHECK (quantity BETWEEN 1 AND 99),

    CONSTRAINT fk_cart_item_member  FOREIGN KEY (member_id)  REFERENCES member (member_id),
    -- 상품 외래 키: 판매자가 상품을 "삭제"해도 행은 지우지 않으므로(status = DELETED) 외래 키가 걸리지 않는다.
    -- 그래서 장바구니에 삭제된 상품이 남을 수 있고, 9-2 조회에서 "판매 중 아님"으로 표시한다 (8-4 약점 2)
    CONSTRAINT fk_cart_item_product FOREIGN KEY (product_id) REFERENCES product (product_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '장바구니 (가격은 저장하지 않고 주문 때 다시 계산)';