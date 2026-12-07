-- =====================================================================
-- V2: 회원, 관리자, Refresh Token 테이블 (#6 인증)
--
-- 근거 문서: docs/erd.md 2장 "회원과 판매자"
-- 규칙:     docs/conventions.md 18장 (이름, 엔진, 문자셋, COMMENT)
--
-- [Flyway 기초]
-- - 서버가 켜질 때 Flyway가 db/migration 폴더의 파일을 V1, V2, V3... 순서로 실행한다.
-- - 실행한 파일은 flyway_schema_history 테이블에 기록되고, 다음부터는 다시 실행하지 않는다.
-- - 그래서 한 번 배포된 파일은 절대 고치지 않는다. 바꿀 게 생기면 V3 파일을 새로 만든다.
--   (고치면 Flyway가 "파일 내용이 기록과 다르다"며 서버를 켜지 않는다)
--
-- [이 파일에서 시각 컬럼에 기본값(DEFAULT NOW())을 넣지 않은 이유]
-- - 시각은 앱이 Clock 빈으로 구해서 넣는다 (conventions.md 4장).
-- - DB의 NOW()를 쓰면 테스트에서 시각을 고정할 수 없고,
--   DB 서버의 시간대 설정에 따라 9시간이 어긋날 수도 있다.
-- =====================================================================


-- ---------------------------------------------------------------------
-- member: 회원 (구매자. 판매자가 되어도 회원 정보는 여기에 그대로 있다)
-- 판매자 정보(사업자번호, 계좌)는 #7에서 만드는 seller 테이블에 따로 둔다.
-- ---------------------------------------------------------------------
create TABLE member (
    member_id       BIGINT        NOT NULL AUTO_INCREMENT comment '회원 ID',
    kakao_id        VARCHAR(50)   NULL comment '카카오 회원 번호. 카카오로 가입했을 때만',

    -- 아이디. 아이디·비밀번호로 가입한 회원과 데모 계정만 값이 있다 (FR-AUTH-06, 07).
    -- 30자: 가입 규칙은 4~20자지만(API 4.1-1), 규칙이 조금 바뀌어도 테이블을 고치지 않게 여유를 둔다.
    login_id        VARCHAR(30)   NULL comment '아이디. 아이디로 가입했거나 데모 계정일 때만',

    -- 비밀번호 해시. 비밀번호 원문은 어디에도 저장하지 않는다 (NFR-SEC-04).
    -- BCrypt 해시는 항상 60자라서 100자면 충분하다. 다른 방식으로 바꿀 때를 대비해 여유를 둔다.
    password_hash   VARCHAR(100)  NULL comment 'BCrypt 해시. login_id가 있을 때만',

    nickname        VARCHAR(50)   NOT NULL comment '닉네임',

    -- 카카오 동의 항목에서 이메일을 받지 않을 수도 있어서 NULL 허용.
    email           VARCHAR(100)  NULL comment '이메일. 없을 수 있음',

    -- 상태. MySQL의 ENUM 대신 VARCHAR를 쓴다 (ERD 0장).
    -- ENUM은 값을 하나 추가할 때마다 테이블을 바꿔야 하고, Oracle에는 ENUM이 없다.
    status          VARCHAR(30)   NOT NULL comment 'ACTIVE, WITHDRAWN',

    last_login_at   DATETIME      NULL comment '마지막 로그인 시각',

    -- 탈퇴해도 행을 지우지 않는다. 주문·결제 기록이 이 회원을 가리키고 있기 때문이다 (ERD 0장 "삭제 방식").
    withdrawn_at    DATETIME      NULL comment '탈퇴 시각',

    created_at      DATETIME      NOT NULL comment '만든 시각',
    updated_at      DATETIME      NOT NULL comment '마지막으로 바꾼 시각',

    PRIMARY KEY (member_id),

    -- [UNIQUE: 같은 값이 두 번 들어가지 못하게 막는다]
    -- 같은 카카오 계정, 같은 아이디로 두 번 가입되는 것을 DB가 막는다.
    -- 중요한 점: MySQL의 UNIQUE는 NULL끼리는 중복으로 보지 않는다.
    --   → 카카오로 가입한 회원 100명은 모두 login_id가 NULL이지만 문제없이 들어간다.
    -- 이름(uk_member_login_id)은 GlobalExceptionHandler가 오류 메시지에서 꺼내
    -- LOGIN_ID_DUPLICATED(409)로 바꾸는 데 쓴다 (6-3). 그래서 이름을 바꾸면 안 된다.
    CONSTRAINT uk_member_kakao_id UNIQUE (kakao_id),
    CONSTRAINT uk_member_login_id UNIQUE (login_id),

    -- [CHECK: 행 하나 안에서 지켜야 할 규칙을 DB가 검사한다] (MySQL 8.0.16부터 실제로 검사함)
    -- 로그인 방법이 하나도 없는 회원은 만들 수 없다. 이런 회원은 영원히 로그인할 수 없다.
    CONSTRAINT ck_member_login_method CHECK (kakao_id IS NOT NULL OR login_id IS NOT NULL),

    -- 아이디가 있으면 비밀번호 해시도 반드시 있어야 한다.
    -- 이게 없으면 "비밀번호 없이 아이디만 있는 회원"이 생겨서, 로그인 코드가 실수하면 비밀번호 확인 없이 통과할 수 있다.
    -- 읽는 법: "login_id가 NULL이거나(=아이디 회원이 아니거나), password_hash가 있어야 한다"
    CONSTRAINT ck_member_password CHECK (login_id IS NULL OR password_hash IS NOT NULL)

) ENGINE = InnoDB                    -- 트랜잭션과 외래 키를 지원하는 MySQL 기본 엔진. 서버 설정에 기대지 않고 명시한다
  DEFAULT CHARSET = utf8mb4          -- 한글과 이모지까지 저장 가능 (utf8은 이모지를 못 담음)
  COLLATE = utf8mb4_0900_ai_ci       -- 비교 규칙. ci = 대소문자 구분 안 함 → 'TestUser'와 'testuser'는 같은 아이디로 취급
  comment = '회원';


-- ---------------------------------------------------------------------
-- admin: 관리자
-- 회원가입으로는 만들 수 없다 (FR-AUTH-04).
-- 서버가 켜질 때 환경변수 ADMIN_LOGIN_ID, ADMIN_PASSWORD로 만든다 (conventions.md 16장, 6-5).
-- member와 테이블을 나눈 이유: 관리자는 카카오 로그인, 주문, 판매자 신청을 하지 않는다.
--   한 테이블에 두면 "관리자인데 주문이 있는" 이상한 데이터를 막을 방법이 필요해진다.
-- ---------------------------------------------------------------------
create TABLE admin (
    admin_id        BIGINT        NOT NULL AUTO_INCREMENT comment '관리자 ID',
    login_id        VARCHAR(50)   NOT NULL comment '관리자 아이디. 공개하지 않음',
    password_hash   VARCHAR(100)  NOT NULL comment 'BCrypt 해시',
    name            VARCHAR(50)   NOT NULL comment '이름 (작업 기록에 표시)',
    created_at      DATETIME      NOT NULL comment '만든 시각',

    PRIMARY KEY (admin_id),
    CONSTRAINT uk_admin_login_id UNIQUE (login_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  comment = '관리자';


-- ---------------------------------------------------------------------
-- refresh_token: 회원의 Refresh Token
-- Access Token(30분)이 만료되면 이 토큰으로 새 Access Token을 받는다 (FR-AUTH-02).
-- 관리자는 Refresh Token을 쓰지 않는다. 30분마다 다시 로그인한다 (#6 결정).
--
-- [토큰 원문을 저장하지 않는 이유]
-- DB가 유출되어도 토큰을 쓸 수 없게, SHA-256 해시만 저장한다.
-- 요청이 오면 받은 토큰을 같은 방식으로 해시해서 이 테이블에서 찾는다.
-- (비밀번호는 BCrypt처럼 일부러 느린 해시를 쓰지만, 토큰은 충분히 긴 무작위 값이라 빠른 SHA-256으로 충분하다)
-- ---------------------------------------------------------------------
create TABLE refresh_token (
    refresh_token_id  BIGINT       NOT NULL AUTO_INCREMENT comment 'Refresh Token ID',

    -- 이 토큰의 주인. 아래 외래 키 때문에 member 테이블에 있는 회원 ID만 들어갈 수 있다.
    member_id         BIGINT       NOT NULL comment '회원 ID',

    -- SHA-256 해시를 16진수 글자로 쓰면 정확히 64자다.
    token_hash        VARCHAR(64)  NOT NULL comment '토큰의 SHA-256 해시 (원문은 저장하지 않음)',

    -- 로그인 묶음 ID (S-06). 로그인할 때마다 새 UUID를 만들고, 재발급한 토큰은 같은 값을 물려받는다.
    -- UUID는 '550e8400-e29b-41d4-a716-446655440000'처럼 하이픈 포함 36자다.
    -- 토큰 재사용이 감지되면 같은 family_id의 토큰을 한 번에 모두 무효화한다.
    family_id         VARCHAR(36)  NOT NULL comment '로그인 묶음 ID (UUID)',

    expires_at        DATETIME     NOT NULL comment '만료 시각. 발급 후 14일 (NFR-SEC-02)',

    -- 재발급으로 새 토큰에 자리를 넘긴 시각 (S-06).
    -- 이 값이 있는 토큰이 다시 오면 "이미 바뀐 토큰"이다. 10초가 넘었으면 도난으로 본다.
    -- DATETIME은 초 단위까지만 저장한다(밀리초는 버림). 10초 판단에는 초 단위면 충분하다.
    replaced_at       DATETIME     NULL comment '재발급으로 교체된 시각',

    -- 로그아웃(FR-AUTH-03)이나 재사용 탐지로 무효화한 시각.
    revoked_at        DATETIME     NULL comment '무효화한 시각',

    created_at        DATETIME     NOT NULL comment '발급 시각',

    PRIMARY KEY (refresh_token_id),

    -- 같은 해시가 두 번 들어가지 않게. 이 컬럼으로 토큰을 찾기 때문에 UNIQUE가 곧 검색용 인덱스 역할도 한다.
    CONSTRAINT uk_refresh_token_hash UNIQUE (token_hash),

    -- [INDEX: 책의 찾아보기처럼, 이 컬럼으로 빨리 찾게 해 준다]
    -- 재사용이 감지되면 "family_id가 같은 토큰 전부"를 찾아서 무효화한다. 그 검색용.
    INDEX idx_refresh_token_family_id (family_id),

    -- [FOREIGN KEY: 다른 테이블에 실제로 있는 값만 넣을 수 있게 막는다]
    -- 없는 회원(member_id = 999999)의 토큰은 저장되지 않는다.
    -- ON DELETE를 적지 않으면 기본값은 RESTRICT: 토큰이 남아 있는 회원은 지울 수 없다.
    -- 회원은 원래 지우지 않고 상태만 WITHDRAWN으로 바꾸므로(ERD 0장) 이 동작이 맞다.
    -- MySQL은 외래 키 컬럼(member_id)에 인덱스를 자동으로 만든다.
    CONSTRAINT fk_refresh_token_member FOREIGN KEY (member_id) REFERENCES member (member_id)

) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  comment = '회원 Refresh Token';