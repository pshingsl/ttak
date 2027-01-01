-- =====================================================================
-- V13: 관리자 Refresh Token (FR-AUTH-04, NFR-SEC-02, F-0 결정 C, 2027-01-01 결정)
--
-- 지금까지 관리자는 Access Token(30분)만 받아서, 30분마다 또는 새로고침할 때마다 다시 로그인했다.
-- 관리자 화면(F-3)을 쓰려면 로그인이 유지돼야 해서, 회원처럼 HttpOnly 쿠키의 Refresh Token을 준다.
-- (V2의 refresh_token 주석 "관리자는 Refresh Token을 쓰지 않는다"는 이 파일로 바뀐다. 적용된 V2는 고치지 않는다)
--
-- [회원 테이블(refresh_token)에 칸을 더하지 않고 새 테이블로 나눈 이유] (2027-01-01 결정)
--   1. 주인 테이블이 다르다: admin_id NOT NULL + 외래 키로, 주인 없는 토큰을 DB가 받지 않는다.
--      한 테이블에 두면 member_id·admin_id 둘 다 NULL 가능 + "둘 중 하나만" CHECK가 필요하고,
--      그 테이블을 읽는 모든 SQL이 "어느 쪽 토큰인지"를 신경 써야 한다.
--   2. 규칙이 다르다: 회원은 재발급할 때마다 14일이 다시 늘어나고, 관리자는 로그인부터 8시간에서 늘어나지 않는다.
--   3. 회원 로그인 코드·테스트를 건드리지 않는다.
--
-- [만료 시각을 물려받는다] 재발급한 새 토큰의 expires_at은 이전 토큰의 값을 그대로 쓴다 (늘어나지 않음).
-- 그래서 "처음 로그인 시각" 칸을 따로 두지 않아도, 같은 묶음(family_id)의 토큰은 모두 같은 시각에 끝난다.
--
-- [NULL 가능 칸 × 연산자 점검]
--   replaced_at NULL: markReplaced의 "replaced_at IS NULL"(아직 교체 안 됨)에만 쓴다. = 비교에 쓰지 않는다.
--   revoked_at  NULL: markReplaced·revokeFamily의 "revoked_at IS NULL"(아직 유효)에만 쓴다. = 비교에 쓰지 않는다.
--   나머지 칸은 모두 NOT NULL이라, WHERE token_hash = ?, family_id = ?의 = 비교는 NULL을 만나지 않는다.
-- =====================================================================

CREATE TABLE admin_refresh_token (
    admin_refresh_token_id BIGINT      NOT NULL AUTO_INCREMENT COMMENT '관리자 Refresh Token ID',

    -- 이 토큰의 주인. 아래 외래 키 때문에 admin 테이블에 있는 관리자 ID만 들어갈 수 있다.
    admin_id               BIGINT      NOT NULL COMMENT '관리자 ID',

    -- 원문은 저장하지 않는다 (회원과 같은 방식: SHA-256 16진수 64자)
    token_hash             VARCHAR(64) NOT NULL COMMENT '토큰의 SHA-256 해시 (원문은 저장하지 않음)',

    -- 로그인 묶음 ID (S-06). 로그인할 때마다 새 UUID, 재발급한 토큰은 같은 값을 물려받는다
    family_id              VARCHAR(36) NOT NULL COMMENT '로그인 묶음 ID (UUID)',

    -- 로그인한 때 + 8시간. 재발급해도 이 값을 물려받아 늘어나지 않는다 (ttak.admin-refresh-token.ttl)
    expires_at             DATETIME    NOT NULL COMMENT '만료 시각. 로그인부터 8시간, 재발급해도 그대로',

    replaced_at            DATETIME    NULL     COMMENT '재발급으로 교체된 시각',
    revoked_at             DATETIME    NULL     COMMENT '무효화한 시각 (로그아웃, 재사용 탐지)',
    created_at             DATETIME    NOT NULL COMMENT '발급 시각',

    PRIMARY KEY (admin_refresh_token_id),

    -- 이 칸으로 토큰을 찾는다. UNIQUE가 검색용 인덱스 역할도 한다
    CONSTRAINT uk_admin_refresh_token_hash UNIQUE (token_hash),

    -- 재사용이 감지되면 같은 묶음을 한 번에 무효화한다. 그 검색용
    INDEX idx_admin_refresh_token_family_id (family_id),

    -- 관리자는 지우지 않으므로 기본(RESTRICT) 그대로 둔다. MySQL이 admin_id에 인덱스를 자동으로 만든다
    CONSTRAINT fk_admin_refresh_token_admin FOREIGN KEY (admin_id) REFERENCES admin (admin_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '관리자 Refresh Token';