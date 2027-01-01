# ERD

정책([policies.md](policies.md))과 요구사항([requirements.md](requirements.md))을 바탕으로 만든 테이블 설계입니다.
컬럼이나 제약 조건이 어떤 정책·요구사항 때문에 있는지 함께 적었습니다.

## 변경 이력

| 버전 | 날짜 | 내용 |
|---|---|---|
| 0.1 | 2026-11-26 | 첫 초안 |
| 0.2 | 2026-11-26 | 로그인 수단 분리(`member_login`), 상품 이미지 테이블, 삭제 방식, 배송비 항목 생성 규칙, `seller_balance` 제거(미수금은 계산) |
| 0.3 | 2026-11-26 | `member_login`을 없애고 로그인 정보를 `member`에 통합. CHECK 제약 2개 추가. `is_demo` 제거 (데모 계정은 일반 회원과 같게 시드 SQL로 생성) |
| 0.4 | 2026-11-26 | `payment`에 배송지 컬럼 추가 (API 설계 중 발견) |
| 0.5 | 2026-11-26 | `fee_rate`의 `valid_to` 제거, 취소 상태와 생성 컬럼 유니크 추가 |
| 0.6 | 2026-11-28 | `seller_order`에 결제 전 상태 `PAYMENT_PENDING` 추가, `pg_payment_key` 저장 시점 변경 (상태 전이표 작성 중 발견). 배치 메타 테이블은 Flyway로 생성 |
| 0.7 | 2026-11-28 | 금액·수량·요율 `CHECK` 제약 추가(E-01), 이미지를 업로드 시점에 판매자와 함께 기록(E-04), 사업자번호는 승인 대기·승인된 판매자끼리만 유니크(E-02), 정산 합계 저장을 0장 규칙의 예외로 명시(E-03), 반려 사유·검토자 컬럼, 배송 완료 처리자, 작업 기록 P1 (E-05), 암호문 저장 형식(E-06), 가격·배송비 상한(S-08), Refresh Token 로그인 묶음과 재사용 탐지(S-06), 데모 데이터 초기화를 삭제 원칙의 유일한 예외로 명시(S-10) (설계 재검토 1차). Toss 시각 저장(`payment.approved_at`, `pg_cancel.pg_canceled_at`), `pg_transaction.status` 설명 (Toss 테스트 확인 결과) |
| 0.8 | 2026-12-03 | NULL을 허용하는 금액·요율 컬럼에 언제 NULL인지 정하는 `CHECK` 추가: `settlement_item.fee_rate_bps`, `reconciliation_result.our_amount`·`pg_amount` (#5 묶음 2-B 검토) |
| 0.9 | 2026-12-07 | `refresh_token`: 관리자는 Refresh Token을 쓰지 않음을 명시 (#6 6-1), `expires_at`: 재발급한 토큰도 그때부터 14일 (사용할 때마다 연장, #6 6-4) |
| 1.0 | 2026-12-08 | `seller`, `seller_account` 제약 이름과 CHECK 추가 (상태 값, 사업자번호 형식, 반려 사유, 승인 시각, `active_flag`, 암호문 최소 길이), `admin_audit_log`에 대상 인덱스 (#7-1) |
| 1.1 | 2026-12-08 | `category` 기본 데이터, `product` 상태·이름·삭제 시각 CHECK, `product_image` 형식·연결 상태 CHECK, 대표 한 장 유니크, **(상품, 판매자) 복합 외래 키** (#8 8-1). `fee_rate`는 초기 요율과 `created_by` 문제를 정한 뒤 따로 |
| 1.2 | 2026-12-08 | `fee_rate.created_by` NULL 허용(초기 요율), `ck_fee_rate_created_by` 결정 (적용은 V6) (#8 8-1 약점 1) |
| 1.3 | 2026-12-09 | `fee_rate` V6: `created_by` 중복 줄 정리, 요율 CHECK는 1~10000(정책 상한 30%는 앱), `ck_fee_rate_canceled`, 초기 요율. `order_item.fee_rate_bps`도 1~10000 (#9 9-0) |
| 1.4 | 2026-12-09 | V7 `cart_item`, V8 `payment`·`seller_order`·`order_item` 제약 이름과 CHECK. `payment.failure_code` 추가, Toss orderId 규칙 CHECK, 승인 상태 CHECK. `order_item.seller_id`와 복합 외래 키 2개, `uk_seller_order_id_seller` 추가 (판매자 불일치 방지, 9-1 약점 2) (#9 9-1) |
| 1.5 | 2026-12-10 | V9 `settlement_item`: 제약 이름, 연결 칸·금액식·부호·배송비 수수료 없음·정산 ID CHECK, 판매자 일치 복합 외래 키, `order_item.uk_order_item_id_seller`. 정산 외래 키는 #11 V10 (#10 10-0) |
| 1.6 | 2026-12-10 | `seller_order.courier`는 택배사 코드 목록 (#10 10-2) |
| 1.7 | 2026-12-14 | V10: `settlement`·`payout`·`settlement_failure`(P1로, `job_name` 추가) 제약, 정산 항목 정산 외래 키(판매자 일치) (#11 11-0) |
| 1.8 | 2026-12-14 | V11: `payout_attempt` 제약 (멱등 키 형식, 상태별 결과 칸, 성공은 지급당 하나) (#12 12-0) |
| 1.9 | 2026-12-15 | V12: `settlement.account_number_masked` (2차 확정 때 가린 계좌번호도 복사, 관리자 지급 상세용), `ck_settlement_masked` (#12 12-5) |
| 2.0 | 2026-12-17 | 0장 데모 초기화: 결제 통째로 지움, 다른 판매자 정산이 엮이면 멈춤, 앱이 실행 (ADR 0004, #13) |
| 2.1 | 2027-01-01 | V13: `admin_refresh_token` 추가 (관리자 Refresh Token, 로그인부터 8시간·재발급해도 만료 물려받음, F-0 결정 C, ADR 0005). `refresh_token`의 "관리자는 쓰지 않음" 문장 바꿈 |

---

## 0. 공통 규칙

| 항목 | 규칙 | 이유 |
|---|---|---|
| 기본 키 | `BIGINT AUTO_INCREMENT`, 이름은 `테이블명_id` | 단순하고, 조인할 때 어떤 테이블의 키인지 바로 보임 |
| 금액 | `BIGINT` (원) | POL-02 |
| 요율 | `INT` (1% = 100) | POL-03 |
| 시각 | `DATETIME`, 한국 시간 기준 | POL-13, `conventions.md` 4장 |
| 상태 | `VARCHAR(30)` | MySQL `ENUM`은 값을 추가할 때마다 테이블을 바꿔야 하고, Oracle에는 없음 |
| 공통 컬럼 | `created_at`, `updated_at` | 언제 만들어지고 바뀌었는지 추적 |
| 외래 키 | 실제 외래 키 제약을 건다 | 돈을 다루는 데이터라 잘못된 참조를 DB에서 막음. 외래 키 컬럼에는 인덱스가 자동으로 생김 |
| 삭제 | 아래 표 참고 | 원장 원칙. 돈과 관련된 데이터는 지우지 않음 |
| 계산할 수 있는 값 | 따로 저장하지 않는다. **단, 확정된 기록의 금액(정산 합계)은 예외로 저장한다** | 미수금처럼 계속 바뀌는 값은 저장하면 어긋날 수 있음. 정산 합계는 "확정 때 판매자에게 알린 금액"이라는 기록이라 고정해서 남기고, 정합성 점검 쿼리로 항목 합과 같은지 매 배치 뒤에 확인 (NFR-INT-04, 설계 재검토 E-03) |
| 값의 범위 | 금액·수량·요율은 `CHECK` 제약으로 DB에서도 막는다 | 코드 검사를 빠뜨려도 0원 지급이나 음수 수량이 저장되지 않게. MySQL 8.0.16부터 실제로 검사함 (E-01) |

**삭제 방식**

MyBatis는 SQL을 직접 쓰기 때문에, `deleted_at IS NULL` 조건을 SQL마다 붙이는 방식은 하나만 빠뜨려도 삭제된 데이터가 보입니다.
그래서 조회는 **상태 컬럼**으로 거르고, 삭제 시각은 기록용으로만 둡니다.

| 테이블 | 처리 |
|---|---|
| `product` | 상태 `DELETED` + `deleted_at` 기록 |
| `member` | 상태 `WITHDRAWN` + `withdrawn_at` 기록. 닉네임·이메일은 가려서 저장 |
| `seller` | 상태 `WITHDRAWN` (POL-35) |
| `cart_item` | 실제로 삭제 (돈과 무관한 임시 데이터) |
| refresh_token, admin_refresh_token | 만료된 토큰은 정리 배치로 실제 삭제 (배치는 아직 없음) |
| 주문, 결제, 정산, 지급, 작업 기록 | 삭제하지 않음. **단 하나의 예외: 데모 데이터 초기화** (아래) |

**데모 데이터 초기화** (FR-AUTH-07, 설계 재검토 S-10)
배포 서버는 시연용이라, 매일 04:00에 데모 데이터를 처음 상태로 되돌립니다. "돈 데이터는 지우지 않는다"는 원칙의 **유일한 예외**입니다.
- 지우는 범위: 데모 계정(설정값 `ttak.demo.login-ids`)이 구매자이거나 판매자인 주문, 결제, 정산 항목, 정산, 지급, 지급 시도, 장바구니, 데모 판매자의 상품과 이미지.
  데모 구매자가 다른 판매자의 상품을 샀다면 그 주문도 함께 지웁니다. 남겨 두면 데모 구매자의 결제가 사라진 주문이 남기 때문입니다.
-   지우는 단위는 **결제 통째로**입니다: 데모 회원이 결제했거나 데모 판매자의 판매자별 주문이 들어 있는 결제 (#13).
- **지울 결제에 데모가 아닌 판매자의 정산 항목이 하나라도 엮였으면 아무것도 지우지 않고 멈춥니다** (ERROR 로그, #13 결정). 남의 정산 금액을 바꾸지 않기 위해서입니다.
- 조건 없이 지우는 SQL(`DELETE FROM product`)은 쓰지 않습니다. 항상 데모 계정 ID 조건을 붙입니다 (`DemoDataMapper.xml` 한 파일에 모음).
- 관리자 작업 기록, 정산 실패 기록(`settlement_failure`), 데모 계정 자체는 지우지 않습니다. 계정·판매자·계좌·기본 상품 3개는 처음 값으로 되돌립니다.
- 앱이 직접 만들고 되돌립니다 (ADR 0004). 데모가 아닌 회원의 데이터가 그대로 남는지는 `DemoDataServiceTest`가 확인합니다.

Spring Batch가 쓰는 메타 테이블(`BATCH_JOB_INSTANCE` 등)은 Spring Batch가 제공하는 MySQL용 생성 SQL을 **Flyway 첫 마이그레이션 파일로** 만듭니다. 구조는 Spring Batch 것을 그대로 쓰므로 이 문서에서는 설명을 생략합니다. (`tech-stack.md` 2.2)

테이블 옆의 **P1, P2, P3**은 그 테이블이 처음 필요한 우선순위입니다.

---

## 1. 전체 그림

```mermaid
erDiagram
    member ||--o| seller : "판매자 등록"
    seller ||--o{ seller_account : "정산 계좌 이력"
    seller ||--o{ product : "판매"
    product ||--o{ product_image : "이미지"
    category ||--o{ product : ""
    category ||--o{ fee_rate : "요율 이력"
    member ||--o{ payment : "결제"
    payment ||--|{ seller_order : "판매자별로 나눔"
    seller_order ||--|{ order_item : ""
    order_item ||--o| refund : ""
    order_item ||--o{ settlement_item : "구매 확정 → 정산 항목"
    seller ||--o{ settlement : ""
    settlement ||--o{ settlement_item : "묶음"
    settlement ||--o| payout : "지급"
    payout ||--|{ payout_attempt : "시도"
```

---

## 2. 회원과 판매자

```mermaid
erDiagram
    member {
        BIGINT member_id PK
        VARCHAR kakao_id UK
        VARCHAR login_id UK
        VARCHAR password_hash
        VARCHAR nickname
        VARCHAR status
    }
    refresh_token {
        BIGINT refresh_token_id PK
        BIGINT member_id FK
        VARCHAR token_hash UK
        DATETIME expires_at
    }
    admin {
        BIGINT admin_id PK
        VARCHAR login_id UK
        VARCHAR password_hash
    }
    admin_refresh_token {
        BIGINT admin_refresh_token_id PK
        BIGINT admin_id FK
        VARCHAR token_hash UK
        DATETIME expires_at
    }
    seller {
        BIGINT seller_id PK
        BIGINT member_id FK,UK
        VARCHAR business_number
        VARCHAR status
        BOOLEAN payout_hold
    }
    seller_account {
        BIGINT seller_account_id PK
        BIGINT seller_id FK
        VARBINARY account_number_enc
        VARCHAR account_number_masked
        TINYINT active_flag
    }
    member ||--o{ refresh_token : ""
    admin ||--o{ admin_refresh_token : ""
    member ||--o| seller : ""
    seller ||--o{ seller_account : ""
```

### member (P1)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| member_id | BIGINT | PK | |
| kakao_id | VARCHAR(50) | UNIQUE, NULL | 카카오 회원 번호. 카카오로 가입했을 때 (FR-AUTH-01) |
| login_id | VARCHAR(30) | UNIQUE, NULL | 아이디. 일반 회원가입이나 데모 계정일 때 (FR-AUTH-06, 07). 데모 계정도 일반 회원과 똑같이 저장 |
| password_hash | VARCHAR(100) | NULL | BCrypt. `login_id`가 있을 때만 (NFR-SEC-04) |
| nickname | VARCHAR(50) | NOT NULL | |
| email | VARCHAR(100) | NULL | 카카오 동의 항목에 따라 없을 수 있음 |
| status | VARCHAR(30) | NOT NULL | `ACTIVE`, `WITHDRAWN` |
| last_login_at | DATETIME | NULL | |
| withdrawn_at | DATETIME | NULL | 탈퇴 시각 |
| created_at, updated_at | DATETIME | NOT NULL | |

**제약**
- `UNIQUE (kakao_id)`, `UNIQUE (login_id)` — 같은 카카오 계정이나 같은 아이디로 두 번 가입되지 않음. MySQL 유니크 제약은 `NULL`을 중복으로 보지 않아서, 값이 비어 있는 회원은 여러 명이어도 됨
- `CHECK (kakao_id IS NOT NULL OR login_id IS NOT NULL)` — 로그인 방법이 하나도 없는 회원은 만들 수 없음
- `CHECK (login_id IS NULL OR password_hash IS NOT NULL)` — 아이디가 있으면 비밀번호도 반드시 있음

로그인 방식은 카카오와 아이디·비밀번호 두 가지로 고정이라, 로그인 정보를 별도 테이블로 나누지 않고 `member`에 둡니다.
나누면 로그인 방식이 늘어날 때 유리하지만, 지금은 늘릴 계획이 없어서 조인과 테이블이 늘어나는 비용이 더 큽니다.
로그인 방식이 늘어나면 그때 ADR을 쓰고 나눕니다. (0.2에서 `member_login`으로 나눴다가 0.3에서 합침)

### refresh_token (P1)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| refresh_token_id | BIGINT | PK | |
| member_id | BIGINT | FK | |
| token_hash | VARCHAR(64) | UNIQUE | 토큰 원문이 아니라 해시를 저장. DB가 유출돼도 토큰을 쓸 수 없게 |
| expires_at | DATETIME | NOT NULL | 만료 시각. 발급 후 14일 (NFR-SEC-02). 재발급한 새 토큰도 그때부터 14일이라, 2주 안에 한 번이라도 쓰면 로그인이 계속 유지됨 |
| revoked_at | DATETIME | NULL | 로그아웃 시 기록 (FR-AUTH-03), 재사용 탐지로 묶음을 무효화할 때도 기록 |
| family_id | VARCHAR(36) | NOT NULL | **로그인 묶음 ID.** 로그인할 때마다 새 UUID, 재발급한 토큰은 같은 값을 물려받음 (S-06) |
| replaced_at | DATETIME | NULL | 재발급으로 새 토큰에 자리를 넘긴 시각 (S-06) |
| created_at | DATETIME | NOT NULL | |

**관리자는 Refresh Token을 쓰지 않습니다.** Access Token(30분)만 받고, 만료되면 다시 로그인합니다. (#6 결정)
관리자 권한은 판매자 승인과 수수료율 변경까지 할 수 있어서, 토큰이 도난당해도 쓸 수 있는 시간을 짧게 둡니다.
그래서 이 테이블에는 `member_id`만 있습니다.

**이 테이블은 회원 토큰만 담습니다.** 관리자 토큰은 `admin_refresh_token`에 따로 둡니다 (2.1, ADR 0005).
처음(#6 결정)에는 관리자가 Refresh Token을 쓰지 않았지만, 관리자 화면(F-3)에서 새로고침마다 로그아웃되는 문제로 F-0 결정 C에서 추가했습니다.

**인덱스**: `(family_id)` — 재사용이 감지되면 같은 묶음의 토큰을 한 번에 무효화

**재사용 탐지** (설계 재검토 S-06)
이미 새 토큰으로 바뀐(`replaced_at`이 있는) 토큰으로 재발급 요청이 오면, 토큰이 도난당했을 수 있다고 봅니다.
- 바뀐 지 **10초가 넘었으면** 같은 `family_id`의 토큰을 모두 무효화합니다. 공격자가 먼저 재발급받은 토큰도 함께 끊깁니다.
- 10초 안이면 묶음은 그대로 두고 401만 돌려줍니다. 브라우저 탭 두 개가 동시에 재발급하는 경우를 공격으로 오인하지 않기 위해서입니다.
- 다른 기기의 로그인은 `family_id`가 달라서 영향을 받지 않습니다.

### admin_refresh_token (P1)

관리자의 Refresh Token (V13, F-0 결정 C, ADR 0005). 컬럼과 재사용 탐지는 `refresh_token`과 같고, **만료 규칙만 다릅니다.**

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| admin_refresh_token_id | BIGINT | PK | |
| admin_id | BIGINT | FK | `admin` |
| token_hash | VARCHAR(64) | UNIQUE | SHA-256 해시 (원문은 저장하지 않음) |
| family_id | VARCHAR(36) | NOT NULL | 로그인 묶음 ID (S-06) |
| expires_at | DATETIME | NOT NULL | **로그인부터 8시간.** 재발급한 새 토큰은 이전 토큰의 값을 그대로 물려받아 늘어나지 않음 |
| replaced_at | DATETIME | NULL | 재발급으로 새 토큰에 자리를 넘긴 시각 |
| revoked_at | DATETIME | NULL | 로그아웃·재사용 탐지로 무효화한 시각 |
| created_at | DATETIME | NOT NULL | |

**인덱스**: `(family_id)` — 재사용이 감지되면 같은 묶음을 한 번에 무효화

**회원 테이블과 나눈 이유** (ADR 0005)
- 주인 테이블이 다릅니다. `admin_id NOT NULL` + 외래 키로 DB가 주인 없는 토큰을 막습니다. 한 테이블이면 `member_id`·`admin_id` 둘 다 NULL 가능 + "둘 중 하나만" CHECK가 필요합니다.
- 규칙이 다릅니다 (회원 14일 늘어남, 관리자 8시간 고정). 만료를 물려받는 방식이라 "처음 로그인 시각" 칸이 따로 필요 없습니다.
- 회원 로그인 SQL·테스트를 건드리지 않습니다.

### admin (P1)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| admin_id | BIGINT | PK | |
| login_id | VARCHAR(50) | UNIQUE | 회원가입으로 만들 수 없음 (FR-AUTH-04) |
| password_hash | VARCHAR(100) | NOT NULL | BCrypt (NFR-SEC-04) |
| name | VARCHAR(50) | NOT NULL | |
| created_at | DATETIME | NOT NULL | |

### seller (P1)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| seller_id | BIGINT | PK | |
| member_id | BIGINT | FK, UNIQUE | 회원 한 명은 판매자 하나 |
| business_number | VARCHAR(10) | NOT NULL | 숫자 10자리. 형식만 검사 (POL-26). 유니크는 아래 생성 컬럼으로 |
| business_name | VARCHAR(100) | NOT NULL | 상호 |
| status | VARCHAR(30) | NOT NULL | `PENDING`, `APPROVED`, `REJECTED`, `STOPPED`, `WITHDRAWN` |
| payout_hold | BOOLEAN | NOT NULL, 기본 false | 관리자 지정 지급 보류 (POL-24) |
| payout_hold_reason | VARCHAR(200) | NULL | |
| approved_at | DATETIME | NULL | |
| reject_reason | VARCHAR(500) | NULL | 반려 사유. 신청자 화면에 보여줌 (FR-SEL-03). 다시 신청하면 `NULL`로 비움 |
| reviewed_by | BIGINT | FK → admin, NULL | 마지막으로 승인·반려한 관리자 |
| reviewed_at | DATETIME | NULL | 마지막 승인·반려 시각 |
| created_at, updated_at | DATETIME | NOT NULL | |
| active_business_number | VARCHAR(10) | 생성 컬럼 | 승인 대기·승인·판매 중지일 때만 `business_number`, 아니면 `NULL` |

**제약** (설계 재검토 E-02)

```sql
active_business_number VARCHAR(10) GENERATED ALWAYS AS (
    CASE WHEN status IN ('PENDING', 'APPROVED', 'STOPPED') THEN business_number END
) STORED,
UNIQUE KEY uk_seller_active_business_number (active_business_number)
```

사업자번호는 **승인 대기·승인·판매 중지인 판매자끼리만** 겹치지 않게 막습니다.
전체에 유니크를 걸면, 형식만 맞춰 남의 사업자번호로 신청한 사람이 반려된 뒤에도 그 번호를 계속 잡고 있어서 진짜 주인이 신청할 수 없습니다.
반려(`REJECTED`)나 탈퇴(`WITHDRAWN`)가 되면 이 컬럼이 `NULL`이 되어 번호가 풀립니다.
반려된 신청자가 다시 신청하면 같은 행의 상태가 `PENDING`으로 돌아가므로(T-73), 그때 다시 유니크 검사를 받습니다.

**추가 제약** (V3, #7-1)

| 이름 | 규칙 |
|---|---|
| `uk_seller_member` | 회원 한 명은 판매자 하나 → `SELLER_ALREADY_APPLIED` |
| `uk_seller_active_business_number` | 위 생성 컬럼 유니크 → `BUSINESS_NUMBER_DUPLICATED` |
| `ck_seller_status` | 상태는 `PENDING`, `APPROVED`, `REJECTED`, `STOPPED`, `WITHDRAWN`만 |
| `ck_seller_business_number` | 숫자 정확히 10자리 (`REGEXP_LIKE`) |
| `ck_seller_reject_reason` | `REJECTED`면 사유가 있고 공백만이 아님 |
| `ck_seller_approved_at` | `APPROVED`, `STOPPED`면 `approved_at`이 있음 |

### seller_account (P1)

계좌를 바꿀 때 기존 행을 고치지 않고 새 행을 추가합니다. 언제 어떤 계좌였는지 남기기 위해서입니다.

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| seller_account_id | BIGINT | PK | |
| seller_id | BIGINT | FK | |
| bank_code | VARCHAR(10) | NOT NULL | |
| account_number_enc | VARBINARY(255) | NOT NULL | AES-256-GCM. `[키 버전 1바이트][IV 12바이트][암호문 + 태그]` (POL-37, NFR-SEC-05, `conventions.md` 20장) |
| account_number_masked | VARCHAR(30) | NOT NULL | 화면 표시용. 예: `110-***-***789` |
| account_holder | VARCHAR(50) | NOT NULL | 예금주 |
| active_flag | TINYINT | NULL | 현재 계좌면 `1`, 이전 계좌면 `NULL` |
| created_at | DATETIME | NOT NULL | |

**제약**: `uk_seller_account_active (seller_id, active_flag)`, `ck_seller_account_active_flag` (`1`과 `NULL`만. `0`이면 이전 계좌끼리 유니크에 걸림),
`ck_seller_account_enc_length` (암호문 30바이트 이상. 암호화를 깜빡하고 원문을 넣으면 막힘)

---

## 3. 상품과 수수료율

```mermaid
erDiagram
    category {
        BIGINT category_id PK
        VARCHAR code UK
        VARCHAR name
    }
    fee_rate {
        BIGINT fee_rate_id PK
        BIGINT category_id FK
        INT rate_bps
        DATETIME valid_from
        VARCHAR status
    }
    product {
        BIGINT product_id PK
        BIGINT seller_id FK
        BIGINT category_id FK
        BIGINT price
        BIGINT shipping_fee
        VARCHAR status
    }
    product_image {
        BIGINT product_image_id PK
        BIGINT product_id FK
        VARCHAR storage_key
        INT sort_order
        BOOLEAN is_main
    }
    cart_item {
        BIGINT cart_item_id PK
        BIGINT member_id FK
        BIGINT product_id FK
        INT quantity
    }
    category ||--o{ fee_rate : ""
    category ||--o{ product : ""
    product ||--o{ product_image : ""
    product ||--o{ cart_item : ""
```

### category (P1)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| category_id | BIGINT | PK | |
| code | VARCHAR(30) | NOT NULL, UNIQUE (`uk_category_code`) | `CLOTHING`, `FOOD`, `ETC` |
| name | VARCHAR(50) | NOT NULL | |

기본 데이터 3개(`1 CLOTHING 의류`, `2 FOOD 식품`, `3 ETC 기타`)는 V5 마이그레이션에서 넣습니다. 데모 데이터가 아니라 상품 등록에 꼭 필요한 기준 데이터라서입니다.

### fee_rate (P1)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| fee_rate_id | BIGINT | PK | |
| category_id | BIGINT | FK | |
| rate_bps | INT | NOT NULL | 1200 = 12%. DB는 1~10000(요율로 말이 되는 범위)만 막고, **정책 상한 3000(30%)은 등록 규칙이 설정값으로 검사** (9-0) |
| valid_from | DATETIME | NOT NULL | 적용 시작 (포함). 관리자 등록은 지금 이후만. 초기 요율만 과거 |
| status | VARCHAR(30) | NOT NULL | `ACTIVE`, `CANCELED` |
| created_by | BIGINT | FK → admin, **NULL** | 등록한 관리자. **NULL = 마이그레이션이 넣은 초기 요율** (8-1 결정 (가)) |
| created_at | DATETIME | NOT NULL | |
| canceled_by | BIGINT | FK → admin, NULL | |
| canceled_at | DATETIME | NULL | |
| active_valid_from | DATETIME | 생성 컬럼 | `ACTIVE`일 때만 `valid_from`, 아니면 `NULL` |

**적용 끝은 저장하지 않습니다.** 다음 요율의 시작이 곧 이전 요율의 끝입니다(POL-03).
끝을 저장하면 예약 요율을 취소할 때 이전 요율의 끝을 다시 되돌려야 해서, 계산으로 대신합니다.

**주문 시점 요율 찾기**: 해당 카테고리의 `ACTIVE` 요율 중 `valid_from ≤ 주문 시각`인 것 가운데 `valid_from`이 가장 늦은 것.
이 조회는 매퍼 메서드 하나에만 둡니다. `status` 조건을 빠뜨리면 취소한 요율이 적용되기 때문입니다.

**제약** (V6, #9 9-0)

- `uk_fee_rate_active (category_id, active_valid_from)` → `FEE_RATE_START_DUPLICATED` (9-7)
  생성 컬럼 `active_valid_from`(`ACTIVE`면 `valid_from`, 취소면 `NULL`)에 건 유니크라서, **취소되지 않은 요율끼리만** 같은 시작일이 겹치지 않습니다.
  취소된 요율은 `NULL`이라, 같은 날짜로 올바른 요율을 다시 등록할 수 있습니다. (예: 8%를 80%로 잘못 입력 → 취소 → 같은 시작일로 8% 재등록, FR-ADM-06)
- `ck_fee_rate_bps`: 1 ~ 10000. 정책 상한(30%)은 설정값이라 DB에 두지 않음 (8-2 이미지 크기와 같은 판단)
- `ck_fee_rate_status`: `ACTIVE`, `CANCELED`
- `ck_fee_rate_created_by`: `created_by IS NOT NULL OR valid_from < '2026-12-01'` — 관리자 없는 요율은 서비스 시작 전 초기 요율뿐
- `ck_fee_rate_canceled`: `CANCELED`면 취소 기록(`canceled_by`, `canceled_at`)이 있고, `ACTIVE`면 없음

**초기 요율** (V6): 의류 1200, 식품 800, 기타 1000. 시작 `2026-01-01`, `created_by` NULL (POL-03 처음 값)

**인덱스**: `idx_fee_rate_lookup (category_id, status, valid_from)` — 주문 시점의 요율을 찾을 때 사용 (POL-05). 세 칸이 모두 인덱스에 있어서 한 행만 읽음

### product (P1)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| product_id | BIGINT | PK | |
| seller_id | BIGINT | FK | |
| category_id | BIGINT | FK | |
| name | VARCHAR(100) | NOT NULL | |
| price | BIGINT | NOT NULL | |
| shipping_fee | BIGINT | NOT NULL | |
| status | VARCHAR(30) | NOT NULL | `ON_SALE`, `STOPPED`, `DELETED` |
| deleted_at | DATETIME | NULL | 삭제 시각 (기록용. 조회는 `status`로 거름) |
| created_at, updated_at | DATETIME | NOT NULL | |

**제약**: `ck_product_price` (100 ~ 1억), `ck_product_shipping_fee` (0 ~ 10만) (E-01, S-08),
`ck_product_status` (`ON_SALE`, `STOPPED`, `DELETED`), `ck_product_name` (공백만은 안 됨),
`ck_product_deleted_at` (`DELETED`면 `deleted_at`이 있고, 아니면 없음),
`uk_product_id_seller (product_id, seller_id)` (`product_image`와 `order_item`의 복합 외래 키가 가리키는 대상)

**인덱스**: `(category_id, status)` — 상품 목록 조회 (NFR-PERF-07)

한 번이라도 팔린 상품은 `order_item`이 외래 키로 참조하고 있어서 실제로 지울 수 없습니다. 그래서 상태로 삭제를 표시합니다.

### product_image (P1)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| product_image_id | BIGINT | PK | |
| seller_id | BIGINT | FK, NOT NULL | **올린 판매자** (E-04) |
| product_id | BIGINT | FK, NULL | 연결된 상품. 업로드 직후에는 `NULL` |
| storage_key | VARCHAR(300) | UNIQUE | 저장소 안의 파일 경로. **서버가 만든 무작위 이름**만 씀 (S-03). 전체 URL은 저장하지 않음 |
| content_type | VARCHAR(30) | NOT NULL | 파일 앞부분으로 확인한 실제 형식: `image/jpeg`, `image/png`, `image/webp` |
| size_bytes | INT | NOT NULL | |
| sort_order | INT | NULL | 보여주는 순서. 상품에 연결될 때 정함 |
| is_main | BOOLEAN | NOT NULL, 기본 false | 대표 이미지 여부 |
| created_at | DATETIME | NOT NULL | 업로드 시각 |

**제약**
- `uk_product_image_storage_key`, `uk_product_image_sort (product_id, sort_order)`, `ck_product_image_size (> 0)`
- `ck_product_image_content_type`: `image/jpeg`, `image/png`, `image/webp`만 (S-03)
- `ck_product_image_link`: 연결 전이면 순서 없음·대표 아님, 연결 후면 순서 있음
- `uk_product_image_main`: 생성 컬럼 `main_product_id`(대표면 `product_id`, 아니면 `NULL`)에 유니크 → 상품마다 대표 한 장
- **`fk_product_image_product (product_id, seller_id) → product (product_id, seller_id)`**: 이미지를 올린 판매자와 상품의 판매자가 같아야 함. 서비스가 실수로 남의 상품 ID를 넘겨도 DB가 막음 (E-04 보강)
- 크기 상한(5MB)은 정책 값이라 DB에 두지 않고 설정에서 관리 (`conventions.md` 16장)

**업로드와 연결** (E-04)
1. 업로드할 때 파일을 저장하고, `seller_id`와 함께 행을 만듭니다. 이때 `product_id`는 `NULL`입니다.
2. 상품을 등록할 때는 이미지 ID를 받고, **그 판매자가 올렸고 아직 어떤 상품에도 연결되지 않은 이미지**일 때만 연결합니다.
   ```sql
   UPDATE product_image
      SET product_id = #{productId}, sort_order = 0, is_main = TRUE
    WHERE product_image_id = #{imageId}
      AND seller_id = #{sellerId}
      AND product_id IS NULL
   ```
   바뀐 행이 없으면 남의 이미지이거나 이미 쓴 이미지라서 거부합니다.
3. 연결되지 않은 채 오래된 이미지는 P3 정리 배치가 이 행으로 찾아 지웁니다.

업로드 기록이 없으면 상품 등록 요청에 들어온 경로가 그 판매자가 올린 파일인지 확인할 방법이 없어서 이렇게 바꿨습니다.

전체 URL 대신 경로만 저장하면, 저장소나 도메인이 바뀌어도 DB를 고칠 필요가 없습니다. 화면에 보낼 때 앞부분 주소를 붙입니다.
P1 화면에서는 대표 이미지 한 장만 올리고, 여러 장 올리기는 P2에서 추가합니다.
올리고 쓰이지 않은 이미지 파일 정리는 P3입니다.

### cart_item (P1)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| cart_item_id | BIGINT | PK | |
| member_id | BIGINT | FK | |
| product_id | BIGINT | FK | |
| quantity | INT | NOT NULL | 수량 (1 ~ 99, E-01) |
| created_at | DATETIME | NOT NULL | |

**제약** (V7): `uk_cart_item_member_product (member_id, product_id)` — 같은 상품을 담으면 수량만 늘림, `ck_cart_item_quantity (1 ~ 99)` (E-01).
가격은 저장하지 않음: 주문 때 서버가 상품의 지금 가격으로 다시 계산 (FR-ORD-04)

---

## 4. 주문, 결제, 배송, 환불

```mermaid
erDiagram
    payment {
        BIGINT payment_id PK
        VARCHAR order_no UK
        BIGINT member_id FK
        BIGINT total_amount
        VARCHAR pg_payment_key UK
        VARCHAR status
    }
    seller_order {
        BIGINT seller_order_id PK
        BIGINT payment_id FK
        BIGINT seller_id FK
        BIGINT shipping_fee
        VARCHAR status
        DATETIME delivered_at
    }
    order_item {
        BIGINT order_item_id PK
        BIGINT seller_order_id FK
        BIGINT product_id FK
        BIGINT seller_id FK
        BIGINT amount
        BIGINT category_id
        INT fee_rate_bps
        VARCHAR status
        DATETIME auto_confirm_at
        DATETIME confirmed_at
    }
    refund {
        BIGINT refund_id PK
        BIGINT order_item_id FK,UK
        VARCHAR requested_by
        VARCHAR status
    }
    pg_cancel {
        BIGINT pg_cancel_id PK
        BIGINT payment_id FK
        BIGINT amount
        VARCHAR status
    }
    payment ||--|{ seller_order : ""
    seller_order ||--|{ order_item : ""
    order_item ||--o| refund : ""
    payment ||--o{ pg_cancel : ""
```

### payment (P1)

구매자가 한 번 결제한 단위입니다. 여러 판매자의 상품이 들어갈 수 있습니다. (POL-01)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| payment_id | BIGINT | PK | |
| order_no | VARCHAR(64) | UNIQUE | Toss에 보내는 orderId. 서버에서 만듦 (FR-ORD-05) |
| member_id | BIGINT | FK | 구매자 |
| total_amount | BIGINT | NOT NULL | 서버에서 계산한 결제 금액 (FR-ORD-04) |
| receiver_name | VARCHAR(50) | NOT NULL | 받는 사람 |
| receiver_phone | VARCHAR(20) | NOT NULL | 받는 사람 연락처 |
| zip_code | VARCHAR(10) | NOT NULL | |
| address | VARCHAR(200) | NOT NULL | 기본 주소 |
| address_detail | VARCHAR(200) | NULL | 상세 주소 |
| pg_payment_key | VARCHAR(200) | UNIQUE, NULL | Toss paymentKey. **승인 요청 직전에 저장** (POL-39). 값이 있으면 승인을 요청한 적이 있는 결제 |
| status | VARCHAR(30) | NOT NULL | `READY`, `APPROVED`, `PARTIAL_CANCELED`, `CANCELED`, `FAILED` |
| approved_at | DATETIME | NULL | **Toss 응답의 `approvedAt`** 을 저장 (서버 시각 아님). Toss 거래 조회의 거래 시각과 같아서 대사 날짜가 어긋나지 않음 (POL-25) |
| failure_code | VARCHAR(100) | NULL | 실패 코드. Toss 에러 코드(예: `REJECT_CARD_COMPANY`) 또는 우리 코드(`TTAK_LOOKUP_MISMATCH`, `TTAK_PG_PAYMENT_NOT_FOUND`, 조회 결과로 실패시킨 경우). `FAILED`일 때. 메시지는 저장하지 않음 (9-1 추가, 9-5 우리 코드) |
| created_at, updated_at | DATETIME | NOT NULL | |

**제약** (V8, #9 9-1): `uk_payment_order_no`, `uk_payment_pg_payment_key`,
`ck_payment_order_no` (Toss orderId 규칙: 영문·숫자·`-`·`_` 6~64자), `ck_payment_total_amount (> 0)`, `ck_payment_status`,
`ck_payment_approved` (승인·일부 취소·전체 취소면 `approved_at`과 `pg_payment_key`가 있음)

**인덱스**: `idx_payment_member_created (member_id, created_at)` — 내 주문 목록 (9-6)

### seller_order (P1)

배송과 배송비의 단위입니다. (POL-01, POL-07)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| seller_order_id | BIGINT | PK | |
| payment_id | BIGINT | FK | |
| seller_id | BIGINT | FK | |
| item_amount | BIGINT | NOT NULL | 상품 금액 합계 |
| shipping_fee | BIGINT | NOT NULL | |
| status | VARCHAR(30) | NOT NULL | `PAYMENT_PENDING`, `PAID`, `SHIPPED`, `DELIVERED`, `CANCELED`. 결제 실패 시 `CANCELED` |
| courier | VARCHAR(30) | NULL | 택배사 코드 `CJ`, `HANJIN`, `LOTTE`, `EPOST`, `LOGEN` (FR-DLV-01, 앱의 `Courier` Enum이 지킴, 10-2) |
| tracking_no | VARCHAR(50) | NULL | 송장번호 |
| shipped_at | DATETIME | NULL | |
| delivered_at | DATETIME | NULL | 자동 구매 확정 기준 (POL-09) |
| delivered_by_type | VARCHAR(30) | NULL | 배송 완료를 누가 처리했는지: `SELLER`, `ADMIN`. 관리자면 작업 기록에 관리자 ID가 남음 (E-05) |
| created_at, updated_at | DATETIME | NOT NULL | |

**제약** (V8): `uk_seller_order_payment_seller (payment_id, seller_id)`,
`uk_seller_order_id_seller (seller_order_id, seller_id)` — `order_item` 복합 외래 키가 가리키는 짝 (9-1 약점 2),
`ck_seller_order_item_amount (> 0)`, `ck_seller_order_shipping_fee (>= 0, 주문 시점 기록이라 정책 범위는 두지 않음)`,
`ck_seller_order_status`, `ck_seller_order_delivered_by`,
`ck_seller_order_shipped` (발송·완료면 택배사·송장번호·발송 시각), `ck_seller_order_delivered` (완료면 완료 시각·처리자)

**인덱스**: `idx_seller_order_seller_status (seller_id, status)` — 판매자 주문 관리 화면 (FR-DLV-03)

### order_item (P1)

수수료 계산, 구매 확정, 환불의 단위입니다.

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| order_item_id | BIGINT | PK | |
| seller_order_id | BIGINT | FK | |
| product_id | BIGINT | FK | |
| seller_id | BIGINT | FK (복합) | 판매자. 상품·판매자별 주문과 같은 값이어야 함을 복합 외래 키가 확인 (9-1 약점 2) |
| product_name | VARCHAR(100) | NOT NULL | 주문 시점 상품명 |
| unit_price | BIGINT | NOT NULL | 주문 시점 가격 |
| quantity | INT | NOT NULL | 수량 (1 ~ 99) |
| amount | BIGINT | NOT NULL | `unit_price × quantity` |
| category_id | BIGINT | NOT NULL | **주문 시점 카테고리** (POL-05) |
| fee_rate_bps | INT | NOT NULL | **주문 시점 요율** (POL-05) |
| status | VARCHAR(30) | NOT NULL | `ORDERED`, `REFUND_REQUESTED`, `REFUNDED`, `CONFIRMED` |
| auto_confirm_at | DATETIME | NULL | 자동 구매 확정 예정 시각. 배송 완료 시 계산 (POL-09) |
| confirmed_at | DATETIME | NULL | **규칙상 확정 시각** (POL-09) |
| confirm_processed_at | DATETIME | NULL | 실제로 처리된 시각 (POL-09) |
| confirm_type | VARCHAR(30) | NULL | `MANUAL`, `AUTO` |
| created_at, updated_at | DATETIME | NOT NULL | |

**제약** (V8): `ck_order_item_unit_price (> 0)`, `ck_order_item_quantity (1 ~ 99)`, `ck_order_item_amount (= unit_price × quantity)` (E-01),
`ck_order_item_fee_rate (1 ~ 10000)`, `ck_order_item_status`, `ck_order_item_confirm_type`,
`ck_order_item_confirmed` (확정이면 `confirmed_at`, `confirm_processed_at`, `confirm_type`이 있음. 확정 시각이 없으면 정산 기간에 넣을 수 없음, POL-16)

**외래 키** (V8, 9-1 약점 2):
`fk_order_item_seller_order (seller_order_id, seller_id) → seller_order (seller_order_id, seller_id)`,
`fk_order_item_product (product_id, seller_id) → product (product_id, seller_id)`.
두 외래 키가 `seller_id` 한 칸을 함께 써서 "상품의 판매자 = 판매자별 주문의 판매자"를 DB가 보장합니다.
판매자 A의 판매자별 주문에 판매자 B의 상품이 들어가면 A가 B의 대금을 정산받기 때문입니다 (8-1 `product_image`와 같은 방식).
`uk_order_item_id_seller (order_item_id, seller_id)` (V9): 정산 항목의 복합 외래 키가 가리키는 짝 (#10 10-0).

`fee_rate_bps`는 DB에서 요율로 말이 되는 범위(1~10000)만 막습니다. 정책 상한(30%)은 수수료율을 등록할 때 등록 규칙이 설정값으로 검사합니다 (9-0, `fee_rate`와 같은 판단).

**인덱스**: `idx_order_item_status_auto_confirm (status, auto_confirm_at)` — 자동 구매 확정 배치가 "확정할 때가 된 항목"을 찾을 때 사용 (NFR-PERF-04)

`category_id`는 외래 키를 걸지 않습니다. 주문 시점의 값을 그대로 보관하는 기록이라, 나중에 카테고리가 바뀌어도 영향을 받지 않아야 하기 때문입니다.

### refund (P2)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| refund_id | BIGINT | PK | |
| order_item_id | BIGINT | FK, UNIQUE | 주문 상품 하나에 환불 하나 (수량 일부 환불 없음, POL-10) |
| requested_by | VARCHAR(30) | NOT NULL | `BUYER`, `ADMIN` (POL-12) |
| reason | VARCHAR(500) | NOT NULL | |
| status | VARCHAR(30) | NOT NULL | `REQUESTED`, `APPROVED`, `REJECTED`, `COMPLETED` |
| amount | BIGINT | NOT NULL | 환불 상품 금액 |
| shipping_fee_amount | BIGINT | NOT NULL, 기본 0 | 판매자별 주문 전체 환불 시 배송비 (POL-07) |
| rejected_at | DATETIME | NULL | 거절 1일 뒤 자동 확정 기준 (POL-11) |
| completed_at | DATETIME | NULL | |
| created_at, updated_at | DATETIME | NOT NULL | |

### pg_cancel (P2)

Toss 결제 취소 요청 기록입니다. 환불과, 결제 승인 후 저장 실패 시 보상(POL-31)에 함께 씁니다.

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| pg_cancel_id | BIGINT | PK | |
| payment_id | BIGINT | FK | |
| refund_id | BIGINT | FK, NULL | 환불로 인한 취소면 연결. 보상 취소면 `NULL` |
| amount | BIGINT | NOT NULL | |
| reason | VARCHAR(30) | NOT NULL | `REFUND`, `COMPENSATION` |
| status | VARCHAR(30) | NOT NULL | `REQUESTED`, `SUCCEEDED`, `FAILED` |
| pg_transaction_key | VARCHAR(200) | NULL | Toss 취소 거래 키. 대사에서 Toss 거래 조회의 `CANCELED` 거래와 맞춰보는 키 |
| pg_canceled_at | DATETIME | NULL | **Toss 응답의 취소 시각.** 대사에서 취소 건을 이 날짜의 대상에 넣음 (POL-25) |
| created_at, updated_at | DATETIME | NOT NULL | |

---

## 5. 정산

```mermaid
erDiagram
    settlement_item {
        BIGINT settlement_item_id PK
        BIGINT seller_id FK
        VARCHAR item_type
        BIGINT order_item_id FK
        BIGINT seller_order_id FK
        BIGINT settle_amount
        DATETIME confirmed_at
        VARCHAR status
        BIGINT settlement_id FK
    }
    settlement {
        BIGINT settlement_id PK
        BIGINT seller_id FK
        DATETIME period_start
        VARCHAR status
        BIGINT payout_amount
        DATE payout_date
    }
    adjustment {
        BIGINT adjustment_id PK
        BIGINT seller_id FK
        BIGINT amount
        BIGINT admin_id FK
    }
    settlement_failure {
        BIGINT settlement_failure_id PK
        BIGINT job_execution_id
        BIGINT seller_id
    }
    settlement ||--o{ settlement_item : ""
    adjustment ||--o| settlement_item : ""
```

### settlement_item (P1)

정산의 원장입니다. 한 번 만들어진 행의 금액은 고치지 않고, 바뀌는 일이 생기면 새 행을 추가합니다.

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| settlement_item_id | BIGINT | PK | |
| seller_id | BIGINT | FK | |
| item_type | VARCHAR(30) | NOT NULL | 아래 표 참고 |
| order_item_id | BIGINT | FK, NULL | 판매·환불 차감 항목일 때 |
| seller_order_id | BIGINT | FK, NULL | 배송비 항목일 때 |
| adjustment_id | BIGINT | FK, NULL | 조정 항목일 때 |
| source_settlement_id | BIGINT | FK, NULL | 이월 항목일 때, 어느 정산에서 넘어왔는지 |
| sale_amount | BIGINT | NOT NULL | 판매 금액 (차감이면 음수) |
| fee_amount | BIGINT | NOT NULL | 수수료 (POL-04) |
| fee_vat_amount | BIGINT | NOT NULL | 수수료 부가세. 처음엔 0 (POL-06) |
| settle_amount | BIGINT | NOT NULL | 정산 금액 = 판매 금액 − 수수료 − 부가세 (음수 가능) |
| fee_rate_bps | INT | NULL | 계산에 쓴 요율 (POL-05) |
| confirmed_at | DATETIME | NOT NULL | 정산 기준 시각 (POL-14) |
| origin_period_start | DATETIME | NOT NULL | 원래 속한 정산 기간 시작 (POL-14) |
| status | VARCHAR(30) | NOT NULL | `PAYABLE`, `REFUND_RESERVED`, `SETTLED` |
| settlement_id | BIGINT | FK, NULL | 어느 정산에 들어갔는지. 아직이면 `NULL` |
| created_at, updated_at | DATETIME | NOT NULL | |

**항목 종류**

| item_type | 언제 생기나 | 금액 부호 | 연결 컬럼 |
|---|---|---|---|
| `SALE` | 주문 상품 구매 확정 | + | order_item_id |
| `SHIPPING_FEE` | 판매자별 주문의 첫 주문 상품이 구매 확정될 때 (POL-07) | + | seller_order_id |
| `REFUND_DEDUCTION` | 정산 이후 관리자 환불 (상계) | − | order_item_id |
| `SHIPPING_FEE_REFUND` | 판매자별 주문 전체 환불 | − | seller_order_id |
| `ADJUSTMENT` | 관리자 조정 | +/− | adjustment_id |
| `CARRY_OVER` | 0원 이하 정산이 2차 확정되는 순간 바로 `PAYABLE`로 생성 (POL-21) | − | source_settlement_id |

**배송비 항목 규칙** (POL-07)
- 정산 기준 시각(`confirmed_at`)은 첫 주문 상품의 구매 확정 시각을 그대로 씁니다.
- 같은 판매자별 주문의 상품 두 개가 동시에 구매 확정되면, 둘 다 배송비 항목을 만들려고 합니다.
  유니크 제약이 하나만 남기고, 나머지 쪽은 **이미 있으면 아무것도 하지 않음**으로 처리합니다
  (`INSERT ... ON DUPLICATE KEY UPDATE` 또는 중복 키 예외를 잡아 무시).
  그래야 배송비 중복은 막으면서 다른 상품의 구매 확정은 실패하지 않습니다.

**제약**
- `uk_settlement_item_order_item_type (order_item_id, item_type)` — 같은 주문 상품의 판매 항목이 두 번 생기지 않음
- `uk_settlement_item_seller_order_type (seller_order_id, item_type)` — 배송비 항목이 두 번 생기지 않음

두 제약 모두 `NULL`은 중복으로 보지 않기 때문에, 해당하지 않는 종류의 항목에는 영향이 없습니다.

- `ck_settlement_item_fee_rate` — 요율로 수수료를 계산한 항목만 요율이 있음 (POL-05, POL-07)
  ```sql
  CHECK (
       (item_type IN ('SALE', 'REFUND_DEDUCTION') AND fee_rate_bps IS NOT NULL)
    OR (item_type IN ('SHIPPING_FEE', 'SHIPPING_FEE_REFUND', 'ADJUSTMENT', 'CARRY_OVER') AND fee_rate_bps IS NULL)
  )
  ```
  배송비에는 수수료가 붙지 않고(POL-07), 조정·이월은 요율로 계산하지 않습니다.
  코드에서도 `SettlementItem`은 항목 종류별 생성 메서드로만 만듭니다 (`conventions.md` 3장).
  
- `ck_settlement_item_link` — 종류마다 연결 칸이 정확히 하나 (위 "항목 종류" 표의 연결 컬럼)
- `ck_settlement_item_settle_amount` — `settle_amount = sale_amount - fee_amount - fee_vat_amount`
- `ck_settlement_item_sign` — 판매·배송비는 판매 금액 양수·수수료 0 이상, 환불 차감은 반대. 조정·이월은 #11·P2에서 정함
- `ck_settlement_item_shipping_no_fee` — 배송비 항목은 수수료·부가세 0 (POL-07)
- `ck_settlement_item_settled` — `SETTLED`면 `settlement_id`가 있고, 아니면 없음
- `ck_settlement_item_type`, `ck_settlement_item_status`
- **판매자 일치 (복합 외래 키)**: `fk_settlement_item_order_item (order_item_id, seller_id) → order_item`, `fk_settlement_item_seller_order (seller_order_id, seller_id) → seller_order`. 판매자 A의 판매 대금이 B에게 정산되는 것을 DB가 막음 (#10 10-0)
- **정산 외래 키 (V10)**: `fk_settlement_item_settlement (settlement_id, seller_id)`, `fk_settlement_item_source_settlement (source_settlement_id, seller_id)` → `settlement`. 항목의 판매자 = 정산의 판매자. `adjustment_id` → P2 조정 테이블

**인덱스**

- `idx_settlement_item_status_confirmed_seller (status, confirmed_at, seller_id)` — 1차 확정 배치가 "마감 이전이고 아직 정산되지 않은 항목"을 판매자별로 모을 때 사용 (POL-16, NFR-PERF-01)
- `idx_settlement_item_seller_status (seller_id, status)` — 판매자별 미수금과 다음 정산 예정 금액 계산 (아래 "미수금 계산")

**상태 변경**: 정산 배치가 가져갈 때와 관리자 환불이 예약할 때 모두 `WHERE status = 'PAYABLE'` 조건을 건 UPDATE로 바꿉니다. 먼저 처리한 쪽만 성공합니다. (POL-12, NFR-INT-05)

### settlement (P1)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| settlement_id | BIGINT | PK | |
| seller_id | BIGINT | FK | |
| period_start | DATETIME | NOT NULL | 정산 기간 시작 (포함) |
| period_end | DATETIME | NOT NULL | 정산 기간 끝 (미포함) |
| status | VARCHAR(30) | NOT NULL | `PENDING`, `CONFIRMED`, `HELD`, `CARRIED_OVER`, `PAID` |
| total_sale_amount | BIGINT | NOT NULL | |
| total_fee_amount | BIGINT | NOT NULL | |
| total_fee_vat_amount | BIGINT | NOT NULL | |
| total_adjustment_amount | BIGINT | NOT NULL | 조정 합 |
| carry_over_amount | BIGINT | NOT NULL | 넘어온 이월 금액 |
| payout_amount | BIGINT | NOT NULL | 최종 정산 금액 (음수 가능) |
| payout_date | DATE | NULL | 지급일 (POL-18) |
| hold_reason | VARCHAR(30) | NULL | `NO_ACCOUNT`, `ADMIN`, `NEGATIVE_STREAK`, `RETURNED` (POL-24) |
| bank_code | VARCHAR(10) | NULL | **2차 확정 시점 계좌 고정** (POL-17) |
| account_number_enc | VARBINARY(255) | NULL | 〃 |
| account_number_masked | VARCHAR(30) | NULL | 〃 가린 계좌번호 (화면용, 복호화하지 않고 보여줌, POL-37). V12 전에 2차 확정된 정산은 NULL (#12 12-5) |
| account_holder | VARCHAR(50) | NULL | 〃 |
| first_confirmed_at | DATETIME | NOT NULL | 1차 확정 시각 |
| second_confirmed_at | DATETIME | NULL | 2차 확정 시각 |
| created_at, updated_at | DATETIME | NOT NULL | |

**제약** (V10)
- `uk_settlement_seller_period (seller_id, period_start)` — 같은 판매자·같은 기간 정산은 하나뿐 (NFR-INT-01, POL-29). 판매자별 정산 목록도 이 인덱스로 읽음
- `uk_settlement_id_seller (settlement_id, seller_id)` — 정산 항목·지급의 복합 외래 키가 가리키는 짝 (판매자 일치)
- `idx_settlement_period_status_seller (period_start, status, seller_id)` — 2차 확정이 그 기간의 `PENDING`을 판매자 순서로 읽음
- `ck_settlement_payout_amount` — `payout_amount = 판매 - 수수료 - 부가세 + 조정 + 이월`
- `ck_settlement_confirmed` — `CONFIRMED`·`PAID`면 2차 확정 시각·지급일·계좌(은행, 암호문, 예금주)가 있고 금액 > 0
- `ck_settlement_pending` — `PENDING`이면 2차 확정 시각·지급일·암호문이 없음
- `ck_settlement_hold_reason` — 보류 사유는 `HELD`일 때만
- `ck_settlement_status`, `ck_settlement_period`, `ck_settlement_enc_length`
- `ck_settlement_masked` (V12) — 가린 계좌번호는 암호문이 있을 때만. 2차 확정 때 반드시 넣지만 V12 전 정산 때문에 NULL은 허용

`CONFIRMED` 이후에는 금액 컬럼을 고치지 않습니다. (POL-27, NFR-INT-07)

**합계 컬럼을 저장하는 이유** (설계 재검토 E-03)
합계는 정산 항목을 더하면 나오지만, 0장의 예외로 저장합니다. 2차 확정 때 판매자에게 알린 금액을 그대로 남기는 **기록**이기 때문입니다.
`PENDING`일 때는 2차 확정에서 다시 계산해 덮어쓰고, `CONFIRMED` 이후에는 고치지 않습니다. 항목 합과 같은지는 정합성 점검 쿼리(NFR-INT-04)가 배치마다 확인합니다.

### adjustment (P2)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| adjustment_id | BIGINT | PK | |
| seller_id | BIGINT | FK | |
| amount | BIGINT | NOT NULL | 음수 가능 |
| reason | VARCHAR(500) | NOT NULL | (POL-23) |
| admin_id | BIGINT | FK | |
| created_at | DATETIME | NOT NULL | |

조정이 만들어지면 같은 금액의 `ADJUSTMENT` 정산 항목이 함께 만들어집니다.

### 미수금 계산 (테이블 없음)

미수금과 연속 마이너스 주 수는 **따로 저장하지 않고, 필요할 때 계산합니다.** (POL-22)

0.1에서는 `seller_balance` 테이블에 저장했지만, 이 방식은 금액이 2차 확정에서 바뀌거나 배치를 다시 실행하면
저장된 값이 실제와 어긋날 수 있었습니다. 이월 항목이 다음 정산으로 계속 넘어가는 구조라 계산이 간단해서 테이블을 없앴습니다.

| 값 | 계산 방법 |
|---|---|
| 정산 예정 잔액 | 판매자의 `PAYABLE` 정산 항목 `settle_amount` 합계 (이월, 환불 차감, 조정, 이번 판매 모두 포함) |
| 미수금 | 정산 예정 잔액이 음수면 그 절댓값, 아니면 0 |
| 연속 마이너스 주 수 | 최근 확정 정산부터 거슬러 올라가며, `payout_amount`가 0원 이하인 정산이 연속으로 몇 개인지 |

- 계산은 한곳(계산 클래스 하나와 매퍼 SQL 하나)에 모으고, 판매자 화면, 관리자 화면, 2차 확정의 보류 판단이 모두 이것을 씁니다.
- 관리자의 판매자 목록은 페이징하고 `GROUP BY seller_id`로 한 번에 계산합니다.
- 느려지면 측정한 뒤 ADR을 쓰고 요약 테이블을 추가합니다. 처음부터 만들지 않습니다.

### settlement_failure (P2)

정산 배치에서 실패한 판매자를 기록합니다. (FR-STL-12)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| settlement_failure_id | BIGINT | PK | |
| job_execution_id | BIGINT | NOT NULL | Spring Batch 실행 ID |
| job_name | VARCHAR(100) | NOT NULL | `settlementFirstConfirmJob` 또는 `settlementSecondConfirmJob` (1차·2차 구분, #11 11-0) |
| seller_id | BIGINT | NOT NULL | |
| period_start | DATETIME | NOT NULL | |
| error_message | VARCHAR(1000) | NOT NULL | **예외 종류 + 우리 에러 코드만** (예: `BusinessException SETTLEMENT_ALREADY_EXISTS`). DB 예외 원본 메시지는 넣지 않음 (CLAUDE.md, #11 11-0 결정) |
| created_at | DATETIME | NOT NULL | |

---

## 6. 지급

```mermaid
erDiagram
    payout {
        BIGINT payout_id PK
        BIGINT settlement_id FK,UK
        BIGINT amount
        VARCHAR status
    }
    payout_attempt {
        BIGINT payout_attempt_id PK
        BIGINT payout_id FK
        INT attempt_no
        VARCHAR idempotency_key UK
        VARCHAR status
    }
    payout ||--|{ payout_attempt : ""
```

### payout (P1)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| payout_id | BIGINT | PK | |
| settlement_id | BIGINT | FK, UNIQUE | 정산 하나에 지급 하나 |
| seller_id | BIGINT | FK | |
| amount | BIGINT | NOT NULL | `CHECK (amount > 0)` (E-01). 0원 이하는 이월이라 지급을 만들지 않음 |
| payout_date | DATE | NOT NULL | |
| status | VARCHAR(30) | NOT NULL | `READY`, `IN_PROGRESS`, `PAID`, `WAITING_ADMIN`, `DELAYED`, `RETURNED` |
| paid_at | DATETIME | NULL | |
| returned_at | DATETIME | NULL | (POL-32) |
| created_at, updated_at | DATETIME | NOT NULL | |

**제약** (V10): `uk_payout_settlement (settlement_id)`, `ck_payout_amount (amount > 0)`, `ck_payout_paid`(`PAID`·`RETURNED`만 `paid_at`), `ck_payout_returned`, `ck_payout_status`,
판매자 일치 `fk_payout_settlement (settlement_id, seller_id) → settlement`, 지급 배치용 `idx_payout_status_date (status, payout_date)`, `idx_payout_seller`

### payout_attempt (P1)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| payout_attempt_id | BIGINT | PK | |
| payout_id | BIGINT | FK | |
| attempt_no | INT | NOT NULL | 1부터 |
| idempotency_key | VARCHAR(50) | UNIQUE | `지급ID-시도번호` (POL-20) |
| status | VARCHAR(30) | NOT NULL | `REQUESTED`, `SUCCEEDED`, `FAILED`, `UNKNOWN`, `DEFERRED` |
| bank_response_code | VARCHAR(30) | NULL | |
| bank_transaction_id | VARCHAR(100) | NULL | |
| requested_at | DATETIME | NOT NULL | |
| responded_at | DATETIME | NULL | |
| success_payout_id | BIGINT | 생성 컬럼, UNIQUE | 아래 설명 |

**제약**
- `UNIQUE (payout_id, attempt_no)`
- `success_payout_id`: `status = 'SUCCEEDED'`일 때만 `payout_id`, 아니면 `NULL`이 되는 생성 컬럼에 유니크 제약을 겁니다.

```sql
success_payout_id BIGINT GENERATED ALWAYS AS (
    CASE WHEN status = 'SUCCEEDED' THEN payout_id END
) STORED,
UNIQUE KEY uk_payout_attempt_success (success_payout_id)
```

지급 1건에 성공한 시도가 두 번 기록되려고 하면 DB가 막습니다. **중복 지급 0건(NFR-INT-03)의 마지막 방어선**입니다.

**V11에서 더한 제약** (#12 12-0)
- `uk_payout_attempt_idempotency_key (idempotency_key)`
- `ck_payout_attempt_key`: `idempotency_key = CONCAT(payout_id, '-', attempt_no)` (멱등 키 형식, POL-20)
- `ck_payout_attempt_no`: `attempt_no >= 1`
- `ck_payout_attempt_result`: 결과 모름(`REQUESTED`, `UNKNOWN`)은 응답 시각·거래 ID 없음, 성공은 둘 다 있음, 실패·점검 중은 응답 시각·응답 코드 있음
- `fk_payout_attempt_payout`. 지급별 시도 목록은 `uk_payout_attempt_no (payout_id, attempt_no)`로 읽음

---

## 7. 대사 (P2)

```mermaid
erDiagram
    pg_transaction {
        BIGINT pg_transaction_id PK
        VARCHAR transaction_key UK
        VARCHAR order_no
        BIGINT amount
    }
    reconciliation_run {
        BIGINT reconciliation_run_id PK
        DATE target_date UK
        VARCHAR status
    }
    reconciliation_result {
        BIGINT reconciliation_result_id PK
        BIGINT reconciliation_run_id FK
        VARCHAR order_no
        VARCHAR result_type
        VARCHAR status
    }
    reconciliation_run ||--o{ reconciliation_result : ""
```

### pg_transaction

Toss 거래 조회 API에서 가져온 거래 내역입니다.

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| pg_transaction_id | BIGINT | PK | |
| transaction_key | VARCHAR(200) | UNIQUE | 같은 거래를 두 번 가져와도 한 번만 저장 |
| payment_key | VARCHAR(200) | NOT NULL | |
| order_no | VARCHAR(64) | NOT NULL | 우리 `payment.order_no`와 맞춰보는 키 |
| amount | BIGINT | NOT NULL | |
| status | VARCHAR(30) | NOT NULL | Toss 값 그대로: `DONE`(결제), `CANCELED`(취소) 등. 취소도 금액은 양수로 오므로 **상태로 구분** (POL-25) |
| transaction_at | DATETIME | NOT NULL | |
| fetched_at | DATETIME | NOT NULL | |

**인덱스**: `(order_no)`, `(transaction_at)`

### reconciliation_run

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| reconciliation_run_id | BIGINT | PK | |
| target_date | DATE | UNIQUE | 대사 대상 날짜. 같은 날짜는 한 번만 |
| status | VARCHAR(30) | NOT NULL | `RUNNING`, `COMPLETED`, `FAILED` |
| matched_count | INT | NOT NULL | |
| mismatch_count | INT | NOT NULL | |
| started_at, finished_at | DATETIME | | |

### reconciliation_result

일치한 건은 저장하지 않고 **불일치만** 저장합니다. 매일 10만 건을 모두 저장하면 데이터만 늘어나기 때문입니다.

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| reconciliation_result_id | BIGINT | PK | |
| reconciliation_run_id | BIGINT | FK | |
| order_no | VARCHAR(64) | NOT NULL | |
| result_type | VARCHAR(30) | NOT NULL | `PG_ONLY`, `OURS_ONLY`, `AMOUNT_MISMATCH` |
| status | VARCHAR(30) | NOT NULL | `RECHECK_PENDING`, `OPEN`, `RESOLVED` (POL-25) |
| our_amount | BIGINT | NULL | |
| pg_amount | BIGINT | NULL | |
| resolved_by | BIGINT | FK → admin, NULL | |
| resolution_note | VARCHAR(500) | NULL | |
| resolved_at | DATETIME | NULL | |
| created_at, updated_at | DATETIME | NOT NULL | |

**제약**
- `ck_reconciliation_result_amounts` — 결과 종류마다 있어야 하는 금액이 정해져 있음
  ```sql
  CHECK (
       (result_type = 'PG_ONLY'         AND our_amount IS NULL     AND pg_amount IS NOT NULL)
    OR (result_type = 'OURS_ONLY'       AND our_amount IS NOT NULL AND pg_amount IS NULL)
    OR (result_type = 'AMOUNT_MISMATCH' AND our_amount IS NOT NULL AND pg_amount IS NOT NULL)
  )
  ```
  `AMOUNT_MISMATCH`인데 한쪽 금액이 없으면 관리자 화면에서 차이 금액을 계산할 수 없습니다.
  코드에서도 `pgOnly`, `oursOnly`, `mismatch` 생성 메서드로만 만듭니다 (`conventions.md` 3장).

---

## 8. 관리

### holiday (P3)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| holiday_date | DATE | PK | |
| name | VARCHAR(50) | NOT NULL | (POL-18) |

### admin_audit_log (P1)

관리자 작업 기록입니다. 추가만 하고 수정·삭제하지 않습니다. (POL-36)
**P1부터 기록합니다.** 관리자 작업과 같은 트랜잭션에서 INSERT합니다. 조회 화면은 P2입니다. (설계 재검토 E-05)

신청자에게 보여줄 반려 사유는 이 테이블이 아니라 `seller.reject_reason`에서 읽습니다. 이 테이블은 관리자용 이력이라, 회원 쪽 화면이 의존하지 않게 하기 위해서입니다.

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| admin_audit_log_id | BIGINT | PK | |
| admin_id | BIGINT | FK | |
| action_type | VARCHAR(50) | NOT NULL | P1: `SELLER_APPROVE`, `SELLER_REJECT`, `FEE_RATE_CHANGE`, `SELLER_ORDER_DELIVER`. P2 이후: `PAYOUT_HOLD`, `ADMIN_REFUND`, `ADJUSTMENT_CREATE`, `BATCH_MANUAL_RUN`, `FEE_RATE_CHANGE`, `RECONCILIATION_RESOLVE` 등 |
| target_type | VARCHAR(50) | NOT NULL | 대상 테이블 |
| target_id | BIGINT | NOT NULL | |
| before_value | JSON | NULL | 변경 전 값 |
| after_value | JSON | NULL | 변경 후 값 |
| reason | VARCHAR(500) | NULL | |
| created_at | DATETIME | NOT NULL | |

---

## 9. 정합성 점검 쿼리와 연결되는 지점

NFR-INT-02~04의 정합성 점검 쿼리는 이 테이블들을 기준으로 확인합니다.

| 확인 | 기준 |
|---|---|
| 누락 0건 (NFR-INT-02) | 구매 확정된 `order_item`마다 `SALE` 정산 항목이 정확히 하나 있다 |
| 중복 지급 0건 (NFR-INT-03) | `payout_attempt`에서 `SUCCEEDED`가 지급마다 최대 1건 (생성 컬럼 유니크로도 보장) |
| 금액 일치 (NFR-INT-04) | `settlement.payout_amount` = 그 정산에 속한 `settlement_item.settle_amount`의 합 |
| 이월 누락 0건 | 0원 이하로 확정된 정산마다 `CARRY_OVER` 항목이 정확히 하나 있다 |

---

## 10. 0.1에서 결정한 것

| 질문 | 결정 | 반영한 곳 |
|---|---|---|
| 배송비는 언제 정산 항목이 되나 | 첫 주문 상품 구매 확정 때. 동시 확정은 "이미 있으면 무시", 기준 시각은 첫 상품의 확정 시각 | POL-07, `settlement_item` |
| 미수금은 언제 갱신하나 | 저장하지 않고 계산 | POL-22, "미수금 계산" |
| 로그인 방식 | 카카오(P1), 데모 계정(P1), 일반 회원가입(P2) | `member`, FR-AUTH |
| 로그인 정보를 별도 테이블로 나눌지 | 나누지 않고 `member`에 두고 CHECK 제약으로 규칙을 지킴 | `member` |