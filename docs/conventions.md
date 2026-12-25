# 코드 작성 규칙

이 프로젝트에서 코드를 쓸 때 지키는 규칙입니다.
AI가 만든 코드도 같은 규칙을 지켜야 합니다.
규칙마다 이유를 적었습니다. 이유를 설명할 수 없는 규칙은 지우거나 고칩니다.

규칙이 바뀌면 맨 아래 변경 이력에 남깁니다.

> 프로젝트 이름은 **ttak**입니다. 패키지는 `com.ttak`, 앱 이름과 설정 키 앞부분은 `ttak`, DB 이름은 `ttak`입니다.

---

## 1. 패키지 구조

기능(도메인)별로 먼저 나누고, 그 안에서 역할별로 나눕니다.

```
com.ttak
├── member          회원, 카카오 로그인
├── seller          판매자 등록, 승인, 계좌
├── product         상품
├── order           장바구니, 결제, 판매자별 주문, 주문 상품, 발송·배송 완료, 구매 확정, 자동 구매 확정 배치
├── delivery        발송, 배송 완료
├── confirm         구매 확정, 자동 구매 확정
├── refund          환불
├── settlement      정산 항목, 정산, 1차·2차 확정 배치
├── payout          지급, 지급 시도, 모의 은행 연동
├── reconciliation  대사
├── admin           수수료율, 공휴일, 관리자 작업 기록
└── common          공통 예외, 응답 형식, 시간, 금액 등
```


모의 은행은 저장소 맨 위의 `mock-bank/` 폴더에 **따로 빌드하는 Spring Boot 앱**입니다 (패키지 `com.ttak.mockbank`, POL-19, #12 12-1).
backend의 코드를 import하지 않고 HTTP로만 주고받습니다. 안의 구조와 규칙(MyBatis XML, Flyway, Clock, 환경변수)은 backend와 같습니다.

각 기능 패키지 안은 역할별로 나눕니다. 모든 기능에 같은 폴더가 있습니다.

```
member
├── controller   컨트롤러
├── service      서비스 (트랜잭션, 흐름 조합)
├── domain       도메인 객체, 상태 Enum, 규칙 (Spring·MyBatis를 모름)
├── mapper       MyBatis 매퍼 인터페이스
└── dto          요청·응답 DTO
```

필요한 기능에만 추가하는 폴더:

| 폴더 | 들어가는 것 | 있는 기능 |
|---|---|---|
| `client` | 외부 API 호출 (Toss, 모의 은행, 카카오) | `order`, `refund`, `payout`, `reconciliation`, `member` |
| `batch` | Spring Batch Job, Step | `order`, `settlement`, `payout`, `reconciliation` |

예시: `settlement`

```
settlement
├── controller
│   ├── SellerSettlementController.java
│   └── AdminSettlementController.java
├── service
│   ├── SettlementQueryService.java
│   └── SettlementFirstConfirmService.java   판매자 한 명 정산 (트랜잭션 하나)
├── domain
│   ├── Settlement.java                  confirm(), 상태 전이 규칙
│   ├── SettlementItem.java
│   └── SettlementStatus.java
├── mapper
│   ├── SettlementMapper.java
│   └── SettlementItemMapper.java
├── dto
│   ├── SettlementSummaryResponse.java
│   └── SettlementDetailResponse.java
└── batch
    └── SettlementFirstConfirmJobConfig.java

resources/mapper/settlement/SettlementMapper.xml    SQL은 resources 쪽
```

**의존 방향**

```
controller → service → domain
                ↓
          mapper, client
```

- `domain`은 다른 폴더를 모릅니다. Spring, MyBatis 어노테이션도 쓰지 않습니다.
- `controller`는 `mapper`를 직접 부르지 않습니다. 항상 `service`를 거칩니다.
- `dto`를 `domain`에서 쓰지 않습니다. 변환은 `service`에서 합니다.
- 다른 기능의 데이터가 필요하면 그 기능의 `service`를 부릅니다. 다른 기능의 `mapper`를 직접 쓰지 않습니다.

**이유**
- 폴더 이름은 Ticksy와 같게 맞췄습니다. 국내 프로젝트에서 가장 흔한 구조라 익숙하고 설명하기 쉽습니다.
- Ticksy와 다른 점은 **`domain`을 따로 둔 것** 하나입니다. 정산 금액 계산, 상태 전이 같은 규칙을 서비스가 아니라 도메인 객체 안에 두면, DB나 Spring 없이 단위 테스트할 수 있습니다. MyBatis는 SQL과 서비스에 로직이 몰리기 쉬운데, 이 폴더가 그걸 막는 장치입니다.
- 기능별로 먼저 나눠야 "정산 코드는 어디 있지?"를 바로 찾을 수 있습니다.

---

## 2. 이름 짓기

| 대상 | 규칙 | 예시 |
|---|---|---|
| 클래스 | 명사, PascalCase | `Settlement`, `PayoutAttempt` |
| 메서드 | 동사로 시작, camelCase | `confirm()`, `calculateFee()` |
| boolean | `is`, `has`, `can`으로 시작 | `isPayable()`, `hasOutstanding()` |
| 상수 | UPPER_SNAKE_CASE | `MAX_PAYOUT_ATTEMPTS` |
| 요청·응답 DTO | `기능 + Request / Response` | `SellerRegisterRequest`, `SettlementSummaryResponse` |
| MyBatis 매퍼 | `도메인 + Mapper` | `SettlementMapper` |
| 테이블·컬럼 | snake_case, 테이블은 단수 | `settlement`, `confirmed_at` |
| 상태 Enum | 대문자, 의미가 드러나게 | `PENDING`, `CONFIRMED`, `PAID` |

용어는 [요구사항 명세서의 용어 정의](requirements.md#1-용어-정의)와 같은 단어를 씁니다.
같은 개념을 코드마다 다른 이름으로 부르면 문서와 코드를 맞춰 보기 어렵습니다.

| 용어 | 코드 이름 |
|---|---|
| 결제 | `Payment` |
| 판매자별 주문 | `SellerOrder` |
| 주문 상품 | `OrderItem` |
| 정산 항목 | `SettlementItem` |
| 정산 | `Settlement` |
| 지급 / 지급 시도 | `Payout` / `PayoutAttempt` |
| 조정 항목 | `Adjustment` |
| 대사 결과 | `ReconciliationResult` |

---

## 3. 금액과 요율

- 금액은 `long`(원 단위)로 다루고, 계산은 `Money` 값 객체로 합니다. (POL-02)
- 요율은 1% = 100인 `int`로 다루고, `FeeRate` 값 객체로 감쌉니다. (POL-03)
- `double`, `float`는 금액과 요율에 쓰지 않습니다.
- 원 미만은 `FeeRate` 안에서만 내림합니다. 다른 곳에서 따로 반올림하지 않습니다. (POL-04)

```java
public record Money(long value) {
    public Money plus(Money other) { return new Money(Math.addExact(value, other.value)); }
    public Money minus(Money other) { return new Money(Math.subtractExact(value, other.value)); }
    public Money times(int quantity) { return new Money(Math.multiplyExact(value, quantity)); }
    public boolean isPositive() { return value > 0; }
}

public record FeeRate(int basisPoints) {          // 1200 = 12%
    public Money feeOf(Money amount) {
        return new Money(Math.multiplyExact(amount.value(), basisPoints) / 10_000);   // 내림
    }
}
```

- **금액 계산은 `Math.addExact`, `subtractExact`, `multiplyExact`로 합니다.** `long`이 넘치면 조용히 음수가 되는 대신 바로 `ArithmeticException`이 납니다. (설계 재검토 S-08)
  입력값 상한 때문에 실제로 넘칠 일은 없지만, 상한을 바꾸거나 조정 금액처럼 다른 경로로 들어오는 금액까지 계산 단계에서 한 번 더 막습니다. 돈 계산에서 가장 위험한 것은 "조용히 틀리는 것"입니다.
- 입력값 범위는 9장 "입력값 범위"를 따릅니다.
- **금액 계산은 `Money`의 메서드로만 합니다.** `value()`로 숫자를 꺼내는 것은 DB 저장과 응답 DTO로 내보낼 때만입니다.
  `new Money(a.value() + b.value())`처럼 꺼내서 계산하면 넘침 검사를 건너뜁니다. 리뷰할 때 `.value() +`, `.value() *`를 찾아봅니다.
- **요청·응답 DTO의 금액과 요율은 `long`, `int`로 둡니다.** 도메인 안에서만 `Money`, `FeeRate`를 씁니다.
  `Money`를 그대로 JSON으로 내보내면 `{"value": 10000}`이 되어 API 명세(숫자)와 달라집니다. 변환은 서비스에서 합니다 (1장).
- **DB 변환은 `common.mybatis`의 `MoneyTypeHandler`, `FeeRateTypeHandler`가 합니다.**
  매퍼와 도메인 객체는 `long`, `int`가 아니라 `Money`, `FeeRate`로 주고받습니다.
  DB의 NULL은 0원이 아니라 `null`로 읽힙니다. NULL을 허용하는 금액·요율 컬럼은 **언제 NULL인지 CHECK 제약으로 정하고**,
  도메인 객체는 상황별 생성 메서드(`pgOnly`, `oursOnly`처럼)로만 만들어 잘못된 NULL 조합이 생기지 않게 합니다 (ERD 0.8).
- `Money`에는 나누기 메서드를 두지 않습니다. 나누기는 나머지 처리 규칙이 필요해서, 필요해지면 규칙이 이름에 드러나는 메서드(예: `allocate`)를 테스트와 함께 추가합니다. 수수료 계산은 `FeeRate.feeOf()`로만 합니다.

이유: 금액 계산이 여러 곳에 흩어지면 반올림 규칙이 곳곳에서 달라져 1원 오차가 생깁니다.
계산을 한곳에 모으면 테스트도 한곳에서 하면 됩니다.

---

## 4. 시간

- `LocalDateTime.now()`, `LocalDate.now()`를 직접 부르지 않고, 주입받은 `Clock`을 씁니다. (POL-13)
- 시간대는 `Asia/Seoul`로 고정합니다.
  - JVM: `-Duser.timezone=Asia/Seoul`
  - MySQL: 접속 설정에서 `serverTimezone=Asia/Seoul`
- DB에는 한국 시간 기준 `DATETIME`으로 저장합니다.
- 기간은 항상 `[시작, 끝)`으로 다룹니다. 조회 조건은 `>= 시작 AND < 끝`입니다. `BETWEEN`은 끝을 포함하므로 쓰지 않습니다.

```java
// 금지
LocalDateTime now = LocalDateTime.now();

// 사용
LocalDateTime now = LocalDateTime.now(clock);
```

이유: 테스트에서 "지금이 일요일 23:59:59"처럼 시각을 고정해야 정산 경계를 검증할 수 있습니다.
배포 서버의 기본 시간대가 UTC여도 경계가 틀리지 않게 하기 위해서입니다.

---

## 5. 도메인 객체

- 규칙은 도메인 객체 안에 둡니다. 서비스에 `if`문으로 규칙을 흩어 놓지 않습니다.
- 상태 변경은 의미 있는 메서드로만 합니다. `setStatus()` 같은 setter를 열어 두지 않습니다.
- 잘못된 상태 변경은 도메인 객체가 예외를 던집니다.

```java
// 서비스에서 규칙 검사 (하지 않음)
if (settlement.getStatus() != PENDING) throw ...;
settlement.setStatus(CONFIRMED);

// 도메인 객체가 스스로 검사 (이렇게 함)
settlement.confirm();
```

이유: MyBatis를 쓰면 규칙이 SQL이나 서비스로 새기 쉽습니다.
규칙이 객체 안에 있어야 DB 없이 단위 테스트할 수 있습니다.

---

## 6. 트랜잭션

- `@Transactional`은 `service` 패키지의 서비스 메서드에만 붙입니다.
- 조회만 하는 메서드는 `@Transactional(readOnly = true)`를 붙입니다.
- **외부 API(Toss, 모의 은행) 호출은 트랜잭션 안에서 하지 않습니다.** (POL-30)
  트랜잭션을 나누고, 외부 호출 결과를 받은 뒤 새 트랜잭션에서 저장합니다.
- 정산 배치는 판매자 한 명을 하나의 트랜잭션으로 처리합니다. (POL-29)
- **예외를 던지면서도 DB 변경은 남겨야 하면 `@Transactional(noRollbackFor = BusinessException.class)`를 씁니다.**
  `@Transactional`은 RuntimeException이 나면 그 메서드의 변경을 모두 되돌립니다.
  예: Refresh Token 재사용을 탐지하면 묶음을 무효화(UPDATE)하고 401을 던지는데, 그대로 두면 무효화가 롤백되어 도난을 막지 못합니다.
  이런 메서드의 통합 테스트에는 `@Transactional`을 붙이지 않습니다. 붙이면 테스트의 트랜잭션 안에서 돌아서 롤백이 일어나도 변경이 보여, 실수를 잡지 못합니다.

이유: 외부 응답을 기다리는 동안 DB 커넥션을 잡고 있으면, 외부가 느려질 때 다른 요청까지 막힙니다.

---

## 7. MyBatis

- SQL은 XML 매퍼에 씁니다. 매퍼 파일은 `resources/mapper/기능/도메인Mapper.xml`에 둡니다.
- 파라미터는 반드시 `#{}`를 씁니다. **`${}`는 쓰지 않습니다.**
  정렬 컬럼처럼 꼭 필요한 경우만, 코드에서 허용 목록으로 검사한 값에 한해 씁니다.
- `SELECT *`를 쓰지 않고 컬럼을 명시합니다.
- 결과 매핑은 `resultMap`으로 명시합니다.
- `Money`, `FeeRate` 컬럼은 `resultMap`에 `typeHandler`를 따로 적지 않습니다.
  `mybatis.type-handlers-package`로 등록한 핸들러가 자동으로 변환합니다 (3장).
- 상태를 바꾸는 UPDATE는 **현재 상태를 조건에 넣고**, 바뀐 행 수를 확인합니다. (POL-12, POL-29)
- 1차 캐시는 SQL 한 번 범위(`local-cache-scope: statement`)로 둡니다. 한 트랜잭션에서 같은 행을 다시 읽어 확인하는 코드가 예전 값을 믿지 않게 하기 위해서입니다 (7-5 트러블슈팅).

```xml
<update id="confirm">
    UPDATE settlement
    SET status = 'CONFIRMED', confirmed_at = #{confirmedAt}
    WHERE settlement_id = #{settlementId}
      AND status = 'PENDING'
</update>
```

```java
int updated = settlementMapper.confirm(id, now);
if (updated == 0) {
    throw new BusinessException(ErrorCode.SETTLEMENT_ALREADY_CONFIRMED);
}
```

- Oracle과 문법이 다른 기능(페이징, `IFNULL`, `ON DUPLICATE KEY UPDATE` 등)은 되도록 표준 SQL(`COALESCE`, `CASE WHEN`)로 쓰고,
  어쩔 수 없이 MySQL 전용 문법을 쓰면 `docs/mysql-oracle.md`에 적어 둡니다.

이유: `${}`는 입력값이 SQL에 그대로 들어가서 SQL 인젝션이 생깁니다.
조건부 UPDATE는 동시에 같은 행을 바꾸려 할 때 먼저 한 쪽만 성공하게 해서, DB가 마지막 방어선이 됩니다.

---

## 8. 예외 처리

- 비즈니스 규칙 위반은 `BusinessException(ErrorCode)`로 던집니다.
- 에러 코드는 `ErrorCode` Enum에 모읍니다. 이름은 무엇이 잘못됐는지 드러나게 짓습니다.
  (`SETTLEMENT_ALREADY_CONFIRMED`, `SELLER_NOT_APPROVED`)
- 예외는 `@RestControllerAdvice` 한 곳에서 응답으로 바꿉니다.
- Spring Security의 401·403도 `SecurityConfig`가 이 핸들러로 넘겨서 같은 형식으로 응답합니다.
  **메서드 보안(`@PreAuthorize`)은 쓰지 않습니다.** 쓰면 컨트롤러에서 난 `AccessDeniedException`을 이 핸들러가 먼저 잡아서,
  로그인하지 않은 사람에게도 401이 아니라 403이 나갑니다. 권한은 `SecurityConfig`의 URL 규칙과 서비스의 `BusinessException`으로 확인합니다 (A-01).
- **어느 대상에서 틀렸는지는 `detail`로 남깁니다.** `new BusinessException(ErrorCode.SETTLEMENT_ALREADY_CONFIRMED, "settlementId=" + id)`
  `detail`은 **로그에만** 남고 응답에는 나가지 않습니다. 그래서 응답 메시지는 `e.getMessage()`가 아니라 `e.getErrorCode().getMessage()`로 만듭니다.
    `detail`에는 **우리 DB의 숫자 ID와 주문번호만** 넣습니다. `loginId`, `kakaoId`, 이메일, 이름, 계좌번호, 사업자번호, 토큰, Toss `paymentKey`는 넣지 않습니다 (10장).
  숫자 ID는 URL과 응답에도 나가는 값이라 비밀이 아닙니다. 남의 데이터는 ID를 숨겨서가 아니라 "내 것이 아니면 404"로 막습니다 (API 1.1).
- **`ErrorCode` 메시지에 정책 숫자(30%, 7일)를 쓰지 않습니다.** 정책 숫자는 설정값이라 바뀔 수 있는데, 메시지는 코드에 고정되기 때문입니다.
  사용자에게 숫자를 보여줘야 하면 입력값 검증 실패(`INVALID_INPUT`)로 처리하고, `fields`의 `reason`을 설정값으로 만듭니다.
    DB를 봐야 아는 입력값 문제(합친 수량 초과 등)는 서비스에서 `InvalidInputException(field, reason)`을 던집니다. 응답에 `fields`가 붙습니다 (9-2).
- `ErrorCode`의 상태는 API 명세 5장에 있는 상태(400, 401, 403, 404, 405, 409, 429, 500, 502)만 씁니다. 새 상태가 필요하면 명세 1.4부터 고칩니다.
- 예외를 잡고 아무것도 하지 않는 `catch`는 쓰지 않습니다. 잡았으면 처리하거나, 로그를 남기고 다시 던집니다.
- **예외 객체를 만들었으면 반드시 `throw`합니다.**

```java
// Ticksy에서 실제로 있었던 버그: throw가 빠져서 검사가 아무 일도 하지 않았음
if (!schedule.isBookingOpen()) {
    new CustomException(ErrorCode.BOOKING_NOT_OPEN_YET);
}
```

이 실수를 막기 위해, 규칙 검사가 있는 메서드에는 **규칙을 어겼을 때 예외가 나는지 확인하는 테스트**를 반드시 씁니다.

---

## 9. API

- URL은 `/api`로 시작하고, 사용자별로 나눕니다.

| 대상 | URL 시작 | 예시 |
|---|---|---|
| 구매자·공개 | `/api` | `GET /api/products` |
| 판매자 | `/api/seller` | `GET /api/seller/settlements` |
| 관리자 | `/api/admin` | `POST /api/admin/settlements/{id}/adjustments` |

- URL은 명사 복수형, 동작은 HTTP 메서드로 표현합니다. 동사가 꼭 필요한 동작은 하위 경로로 둡니다. (`POST /api/order-items/{id}/confirm`)
- 응답은 항상 같은 형식으로 감쌉니다.

```json
{ "success": true, "data": { }, "error": null }
{ "success": false, "data": null, "error": { "code": "SELLER_NOT_APPROVED", "message": "승인된 판매자만 이용할 수 있습니다" } }
```

- 요청 DTO는 `@Valid`로 검증합니다. **엔티티나 도메인 객체를 요청·응답에 그대로 쓰지 않습니다.** 변환은 서비스에서 합니다 (1장).
  - 성능: Ticksy에서 엔티티를 그대로 응답에 써서 직렬화와 변경 감지 비용이 생겼습니다.
  - **보안**: 도메인 객체는 `getPasswordHash()`처럼 밖에 나가면 안 되는 값도 getter로 갖고 있습니다.
    Jackson은 getter를 전부 JSON으로 바꾸므로, `Member`를 그대로 돌려주면 비밀번호 해시가 응답에 나갑니다.
    도메인에 `@JsonIgnore`를 붙이지 않는 이유는, 도메인이 Jackson을 알게 되기 때문입니다 (1장).
  - **확인**: 회원 정보가 들어가는 응답의 컨트롤러 테스트는 응답 본문에 `passwordHash`가 없는지 확인합니다.
- **요청 DTO에 기본형(`boolean`, `int`, `long`)을 쓰지 않습니다.** Jackson 3은 기본형 칸이 JSON에 없으면 변환 오류(400, `fields` 없음)를 냅니다. 선택 값은 `Boolean`으로 받고 생성자에서 기본값을 정합니다 (9-7).
- 목록은 페이징합니다. 파라미터는 `page`(0부터), `size`(기본 20, 최대 100)입니다.

이유: Ticksy에서 엔티티를 그대로 응답에 써서 직렬화와 변경 감지 비용이 생겼습니다.
화면에 필요한 값만 DTO로 내보내면 응답 크기와 실수가 줄어듭니다.

---

### 입력값 범위 (설계 재검토 S-08)

요청 검증(`@Valid`)에서 막고, 금액·수량은 DB `CHECK` 제약(ERD)으로 한 번 더 막습니다.

| 값 | 범위 | 이유 |
|---|---|---|
| 상품 가격 | 100원 ~ 1억 원 | 수수료가 0원이 되는 1원짜리 상품을 막음. Toss로 100원 결제 승인 확인 (V-13) |
| 배송비 | 0원 ~ 10만 원 | 무료 배송 허용 |
| 수량 | 1 ~ 99 | |
| 한 번에 주문하는 장바구니 항목 | 1 ~ 50개 | 주문 생성 트랜잭션이 너무 길어지지 않게 |
| 장바구니 상품 종류 | 최대 100개 (설정값) | 스크립트로 수만 개를 담아 장바구니 조회를 무겁게 만드는 것을 막음 (9-2) |
| 문자열 | DB 컬럼 길이와 같게 | 컬럼 길이를 넘으면 DB 오류(500)가 나고 오류 메시지에 입력값이 섞임 (10장 L-2). 그 전에 400으로 막음 |
| 조회 기간 (`from`~`to`) | 최대 1년 | 누적 정산 항목 1,000만 건에서 무거운 조회 방지 |
| 페이지 크기 | 최대 100 | API 1.5 |

---

### 판매자 API 권한 (A-01, 7-5)

권한은 두 층으로 확인합니다.

| 층 | 어디서 | 무엇을 | 실패 |
|---|---|---|---|
| 1층 | `SecurityConfig` | 토큰으로 알 수 있는 것: 회원인가, 관리자인가 | 401, 403 `FORBIDDEN` |
| 2층 | `SellerAccessInterceptor` | DB를 봐야 아는 것: 승인된 판매자인가 | 403 `SELLER_NOT_APPROVED` |

- **판매자 API는 반드시 `/api/seller/**` 아래에 만듭니다.** 이 경로에만 2층 확인이 걸립니다.
- 컨트롤러는 `@CurrentSeller long sellerId`로 확인된 판매자 ID를 받습니다. 경로 밖에서 쓰면 500이 나서 실수가 바로 드러납니다.
- 판매자 API의 서비스는 `memberId`가 아니라 `sellerId`를 받습니다. 서비스 안에서 판매자 여부를 다시 확인하지 않습니다.
- 판매자 신청(`/api/seller-applications`)은 아직 판매자가 아닌 회원이 쓰므로 이 경로 밖에 둡니다.

---

## 10. 로그

| 레벨 | 쓰는 경우 |
|---|---|
| `ERROR` | 사람이 확인해야 하는 실패 (지급 3회 실패, 보상 처리 실패) |
| `WARN` | 자동으로 처리했지만 알아둘 일 (지급 `UNKNOWN`, 대사 재확인 대기) |
| `INFO` | 배치 시작·종료와 처리 건수, 상태 변경 |
| `DEBUG` | 개발 중 확인용. 운영에서는 끔 |

- **계좌번호, 토큰, 비밀번호는 로그에 남기지 않습니다.** 필요하면 가린 값으로 남깁니다. (POL-37)
- 배치 로그에는 Job 실행 ID와 판매자 ID를 함께 남겨서, 어떤 판매자에서 실패했는지 찾을 수 있게 합니다.
- 운영 측정 때는 SQL 로그를 끕니다. (Ticksy에서 SQL 로그가 측정값을 흐린 경험)

### 직접 찍지 않아도 새는 경로 (설계 재검토 S-17)

직접 `log.info()`로 찍지 않아도 민감한 값이 로그에 남는 경로가 있습니다.
**설정으로 막는 것**은 프로필로 나누고, **코드로 막는 것**은 처음부터 넣습니다.

**코드로 막는 것: 처음부터, 모든 프로필에서 같게**

| # | 새는 경로 | 규칙 |
|---|---|---|
| L-1 | DTO를 통째로 로그에 남기면 `record`와 Lombok `@ToString`이 모든 필드를 출력 | 계좌번호는 전용 타입(`AccountNumber`)으로 감싸고, `toString()`은 가린 값(`000-***-***123`)을 돌려줍니다. 요청·응답 DTO를 통째로 로그에 남기지 않습니다 |
| L-2 | DB 오류 메시지에 값이 들어감 (`Duplicate entry '0000000000' for key ...`) | 중복 키 같은 DB 예외는 **제약 이름**으로 에러 코드를 정하고(`conventions.md` 18장), 원본 메시지는 로그에 남기지 않습니다 |
| L-5 | 검증 실패 응답에 입력값을 돌려주면 응답과 접근 로그에 남음 | `fields`에는 필드 이름과 이유만 담고 입력값은 담지 않습니다 (API 1.3) |

이유: 이 세 가지는 코드라서, 배포 직전에 넣으면 **개발 기간 동안 테스트하지 않은 코드가 배포됩니다.**
처음부터 넣어도 개발은 불편하지 않습니다. 값이 제대로 들어갔는지는 로그가 아니라 테스트로 확인하고, 디버거로는 실제 값을 볼 수 있습니다.

**설정으로 막는 것: 프로필로 나눔**

| # | 새는 경로 | `local` | `prod` |
|---|---|---|---|
| L-3 | MyBatis SQL과 파라미터 값 (`==> Parameters: 홍길동(String) ...`) | **켬.** DB에 들어가는 값을 콘솔에서 확인 | 끔 |
| L-4 | 외부 API(HTTP 클라이언트) 상세 로그. 요청 헤더의 Toss 시크릿 키가 찍힘 | 필요할 때만 켬 | 끔 |
| L-6 | Actuator `env`(환경변수), `heapdump`(메모리 전체) | 필요하면 넓게 엶 | `health`, `prometheus`만, 외부 비공개 (S-04) |

로컬 데이터는 모두 가짜 값(16장)이라 로컬 콘솔에 찍혀도 새어나갈 진짜 정보가 없습니다.
`prod` 설정은 첫 배포 때 이 표대로 맞는지 확인합니다.

**로그를 다른 곳에 붙여넣을 때**

- 로그를 GitHub 이슈, PR, AI 채팅에 붙여넣을 때는 **키, 토큰, 비밀번호를 가립니다.**
  로컬에도 Toss 테스트 시크릿 키, JWT처럼 가짜가 아닌 값이 찍힐 수 있기 때문입니다. 로컬 로그 자체보다 **옮기는 순간**에 새어나갑니다.

**테스트로 확인** (NFR-SEC-08)

가짜 계좌번호로 아래를 실행한 뒤, 잡아 둔 로그 출력에 그 계좌번호 원문이 없는지 확인하는 테스트를 둡니다.
- 판매자 등록 신청 (L-1)
- 이미 쓰는 사업자번호로 신청 (L-2)
- 형식이 틀린 계좌번호로 신청 (L-5)

---

## 11. 테스트

- 테스트 이름은 `@DisplayName`에 한글로, "상황 → 결과" 형식으로 씁니다.
- 요구사항이나 정책을 확인하는 테스트는 이름 앞에 ID를 붙입니다. (`[FR-DLV-02] 발송 직후에는 배송 완료 처리할 수 없다`)
  "이 규칙은 어디서 테스트하나요?"를 ID로 바로 찾기 위해서입니다.
- 본문은 given / when / then으로 나눕니다.
- 시간은 고정된 `Clock`, 데이터는 고정된 값으로 씁니다. 무작위 값은 쓰지 않습니다.
- 매퍼 테스트는 Testcontainers로 실제 MySQL을 띄워서 합니다. (H2는 MySQL과 문법이 달라 쓰지 않습니다)
- 앱 전체를 띄우는 통합 테스트는 `@SpringBootTest` 대신 **`@IntegrationTest`**를 붙입니다.
  `@ActiveProfiles("test")`를 빠뜨리면 내 PC에서는 `.env`의 진짜 비밀값을 읽어 통과하고, `.env`가 없는 GitHub Actions에서만 실패하기 때문입니다.
  `@IntegrationTest`는 `@SpringBootTest`, `@ActiveProfiles("test")`, `@Import(TestcontainersConfiguration.class)`를 한 번에 붙입니다.
- 외부 API(Toss, 모의 은행)는 인터페이스(`PgClient`, `BankClient`) 뒤에 두고, 통합 테스트는 `@IntegrationTest`가 붙여 주는 가짜(`FakePgClient`, `FakeBankClient`)를 씁니다 (#12 12-3).
  가짜는 모든 통합 테스트가 같이 쓰므로, 쓰는 테스트는 `@BeforeEach`에서 `reset()`합니다. 진짜 클라이언트는 `MockRestServiceServer`로 따로 테스트합니다 (9-4).
- **시계(`TestClock`)를 움직이는 테스트는 `@BeforeEach`에서 `clock.reset(...)`을 먼저 하고, 토큰은 요청할 때마다 만듭니다.**
  `TestClock`은 모든 통합 테스트가 같이 쓰고, `JwtProvider`는 이 시계로 만료(30분)를 계산합니다. `setUp`에서 만든 토큰은 테스트 안에서 시계를 하루 옮기면 만료되어 401이 나고, 결과가 테스트 실행 순서에 따라 달라집니다 (#10 10-3).
- **동시성 테스트는 `ConcurrentCalls.run(스레드 수, i -> 작업)`을 씁니다.** 모든 스레드를 준비시킨 뒤 한꺼번에 출발시키고, 결과를 `OK` / 에러 코드 / 예외 이름으로 돌려줍니다.
  `containsOnly(OK)`처럼 검사하면 교착(`DeadlockLoserDataAccessException`)이 끼어든 순간 실패합니다. 스레드 수는 DB 연결 수(10)보다 적게, 클래스에는 `@Transactional`을 붙이지 않고 `@AfterEach`에서 지웁니다 (#10 10-6, `OrderFlowConcurrencyTest`).  
- 지역 변수에 `var`를 쓰지 않고 타입을 적습니다. 코드를 읽을 때 타입이 바로 보이게 하기 위해서입니다.

```java
@Test
@DisplayName("예정 상태가 아닌 정산을 확정하면 예외가 난다")
void confirm_notPending_throws() {
    // given
    Settlement settlement = SettlementFixture.confirmed();

    // when & then
    assertThatThrownBy(settlement::confirm)
        .isInstanceOf(BusinessException.class);
}
```

**반드시 테스트하는 것** (일정이 밀려도 줄이지 않음)

- 수수료와 정산 금액 계산, 원 미만 처리 (POL-04)
- 자동 구매 확정 날짜 계산 (배송 완료 날짜 + 7일의 00:00, POL-09)
- 판매자가 자기 상품을 구매할 수 없는지 (POL-38)
- 정산 기간 경계 (`[시작, 끝)`, 일요일 23:59:59와 월요일 00:00:00)
- 같은 배치를 두 번 실행해도 정산이 한 번만 생기는지 (POL-29)
- 지급 응답 없음일 때 새 시도를 만들지 않는지 (POL-20)
- 관리자 환불과 배치가 같은 항목을 동시에 처리할 때 한쪽만 성공하는지 (POL-12)
- 상태 전이 규칙 위반 시 예외가 나는지

---

## 12. Git

### 브랜치

**코드 작성은 `dev`를 기준으로 합니다. `main`에서는 코드를 쓰지 않습니다.**

| 브랜치 | 역할 | 어디서 만드나 | 어디로 합치나 |
|---|---|---|---|
| `main` | 배포되는 버전. 면접관이 보는 버전 | - | - |
| `dev` | 개발 중인 코드를 모으는 곳. 항상 테스트가 통과하는 상태 | `main` (처음 한 번) | `main` (PR) |
| `feature/*` | 기능 하나 개발 | `dev` | `dev` (PR) |
| `fix/*` | `dev`에서 발견한 버그 수정 | `dev` | `dev` (PR) |
| `docs/*`, `refactor/*`, `test/*`, `chore/*` | 문서, 구조 개선, 테스트, 설정 | `dev` | `dev` (PR) |
| `hotfix/*` | 배포된 `main`의 급한 버그 | `main` | `main`과 `dev` 둘 다 (PR) |

```
main     ●─────────────────────────●──────────●   ← 배포 (P1 완료 등)
          \                       / \        /
dev        ●──●────●────●────●────●───●──●────●
               \  /      \  /         \  /
feature/...     ●●        ●●           ●●         ← 기능 하나 = 브랜치 하나
```

**규칙**
- **`main`과 `dev`에는 직접 커밋하지 않습니다.** 항상 작업 브랜치를 만들어서 PR로 합칩니다.
- 작업 브랜치는 **기능 하나(FR 하나)** 단위로 짧게 씁니다. 하루~사흘 안에 합칠 수 있는 크기가 좋습니다.
- 작업을 시작하기 전에 `dev`를 최신으로 받습니다. (`git switch dev` → `git pull`)
- PR의 대상(base)은 **`dev`** 입니다. `hotfix`만 `main`입니다.
- 합친 작업 브랜치는 지웁니다.
- `dev` → `main`은 P1 완료처럼 **배포할 만한 단위**에서만 합치고, 태그를 붙입니다. (예: `v0.1.0` = P1 완료)

**브랜치 이름**: `타입/ID-영어-짧은-설명`, 영어 소문자와 `-`만 씁니다.

| 예 | |
|---|---|
| `feature/FR-STL-01-first-confirm-batch` | 기능 |
| `fix/23-auto-confirm-boundary` | 버그 (이슈 번호) |
| `docs/state-machines` | 문서 |

이유: 브랜치 이름에 한글이 들어가면 터미널, CI, 일부 Git 도구에서 깨지거나 따옴표로 감싸야 합니다.

**합치는 방식**

| PR | 방식 | 이유 |
|---|---|---|
| 작업 브랜치 → `dev` | **Squash merge** | 작업 중의 자잘한 커밋("오타 수정", "다시 시도")을 하나로 묶어, `dev`의 기록이 "기능 하나 = 커밋 하나"가 됩니다. 커밋 메시지는 아래 형식으로 씁니다 |
| `dev` → `main` | **Merge commit** | 어떤 기능들이 한 번에 배포됐는지 기록이 남습니다 |

**GitHub 설정 (저장소를 만들 때 한 번)**
- 기본 브랜치는 `main`으로 둡니다. 저장소 첫 화면(README)은 배포된 안정 버전을 보여줘야 하기 때문입니다.
  대신 PR을 만들 때 base가 `dev`인지 확인합니다. (PR 템플릿 체크리스트)
- `main`과 `dev`에 브랜치 보호 규칙을 겁니다.
  - PR 없이 직접 푸시 금지
  - GitHub Actions 테스트가 통과해야 합치기 가능
  - 혼자 하는 프로젝트라 승인(approve) 인원은 0명
- GitHub Actions: `dev`·`main`으로 가는 PR마다 테스트, `main`에 합쳐지면 배포.

**줄바꿈 (Windows)**
저장소 루트에 `.gitattributes`를 두고 첫 커밋에 함께 올립니다.

```gitattributes
* text=auto eol=lf
*.cmd text eol=crlf
*.bat text eol=crlf
```

이유: Ticksy에서 Windows의 줄바꿈(CRLF) 때문에 패치 적용(`git am`)이 실패했습니다. 저장소에는 LF로 저장해 두면, 서버(Linux)와 Windows 사이에서 줄바꿈 때문에 바뀐 파일로 보이는 문제를 막을 수 있습니다.

**처음 한 번 하는 순서**

1. GitHub에 빈 저장소 생성 (Secret scanning, Push protection 켜기)
2. `main`에 `.gitignore`, `.gitattributes`를 첫 커밋으로 올림
3. `main`에서 `dev`를 만들어 푸시: `git switch -c dev` → `git push -u origin dev`
4. 브랜치 보호 규칙 설정
5. 그 뒤의 모든 작업은 `dev`에서 작업 브랜치를 만들어 진행 (레포 키트도 `docs/repo-kit` 브랜치 → `dev` PR)

### 커밋 메시지

```
타입: 무엇을 했는지 (FR·POL ID) #이슈번호
```

| 타입 | 의미 |
|---|---|
| `feat` | 기능 추가 |
| `fix` | 버그 수정 |
| `test` | 테스트만 추가·수정 |
| `refactor` | 동작은 그대로, 구조만 개선 |
| `docs` | 문서 |
| `perf` | 성능 개선 |
| `chore` | 설정, 빌드 등 |

예: `feat: 1차 확정 배치 판매자별 트랜잭션 처리 (FR-STL-01, POL-29) #12`

이유: 나중에 "이 코드는 왜 있지?"를 요구사항과 정책까지 따라가서 찾을 수 있습니다.

### PR

혼자 하는 프로젝트라도 작업 브랜치는 PR로 합칩니다. PR 템플릿의 체크리스트로 스스로 리뷰합니다.
PR 제목은 커밋 메시지 형식과 같게 씁니다. Squash merge를 하면 PR 제목이 `dev`의 커밋 메시지가 됩니다.

---

## 13. AI 사용

- AI가 만든 코드는 **한 줄씩 설명할 수 있을 때만** 커밋합니다.
- AI에게는 작은 단위로 맡깁니다. ("이 테스트를 통과하는 구현", "이 SQL의 실행 계획 해석")
- 설계는 먼저 직접 쓰고, AI에게는 **반대 의견과 약점**을 물어봅니다.
- 돈 계산, 상태 전이, 멱등 처리 코드는 테스트 목록을 직접 쓴 뒤에 AI에게 구현을 맡깁니다.
- AI가 틀린 코드를 냈고 그걸 테스트나 검토로 잡았다면 `docs/ai-log.md`에 짧게 남깁니다.

| 날짜 | AI가 낸 것 | 무엇이 틀렸나 | 어떻게 잡았나 |
|---|---|---|---|
| | | | |

이유: AI를 쓰는 것보다, AI가 낸 결과를 검증하고 책임질 수 있다는 걸 보여주는 게 중요합니다.

---

## 14. 프론트엔드 (React + TypeScript)

- 기술은 Ticksy와 같은 조합(MUI, Zustand, axios, React Router)을 씁니다. 프론트에서 새로 배우는 시간을 줄이기 위해서입니다.
- 서버에서 받은 데이터는 화면 컴포넌트에서 불러 씁니다. Zustand에는 로그인 정보처럼 화면에만 있는 상태만 둡니다.
- TypeScript `strict` 모드를 켭니다.
- **토큰 재발급(`/api/auth/refresh`)은 한 탭 안에서 동시에 하나만 보냅니다.** 여러 요청이 동시에 401을 받아도 재발급은 한 번만 하고, 나머지 요청은 그 결과를 기다렸다가 다시 보냅니다. 서버의 재사용 탐지(API 4.2)가 동시 요청을 공격으로 오인하지 않게 하기 위해서입니다. (설계 재검토 S-06)
- API 호출은 `src/api/` 아래에 기능별로 모으고, 컴포넌트에서 `fetch`나 `axios`를 직접 부르지 않습니다.
- **API 주소는 항상 상대 경로 `/api/...`로 부릅니다.** 개발 중에는 Vite 프록시(`server.proxy`)로 `/api`를 백엔드(`localhost:8080`)로 넘깁니다.
  이유: 배포 방식(Vercel rewrite 또는 Caddy에서 함께 제공, 설계 재검토 S-07)을 첫 배포 때 정하기로 했습니다. 상대 경로로 부르면 어느 쪽을 골라도 프론트 코드는 바뀌지 않고, 개발 중에도 쿠키가 같은 주소의 쿠키로 동작합니다.
- 금액은 서버에서 받은 숫자를 그대로 쓰고, 화면에서만 `toLocaleString('ko-KR')`로 표시합니다. 프론트에서 금액을 계산하지 않습니다.
- **결제 승인처럼 한 번만 호출해야 하는 요청은 서버에서 멱등하게 처리하고, 프론트에서도 중복 호출을 막습니다.**
  (Ticksy에서 React StrictMode 때문에 `useEffect`가 두 번 실행되어 결제 승인이 두 번 호출된 경험)
- **Access Token은 메모리(Zustand)에만 둡니다.** `localStorage`·`sessionStorage`에 두지 않습니다. 사이트에 스크립트가 심겨도(XSS) 저장소에서 토큰을 빼 갈 수 없게 하기 위해서입니다.
  - 회원: 새로고침하면 앱이 켜질 때 `/api/auth/refresh`(HttpOnly 쿠키)로 되살립니다.
  - 관리자: Refresh Token이 없어(6-1) 새로고침하면 다시 로그인합니다 (F-0 결정 A). **F-3 직전에 관리자용 Refresh Token(HttpOnly 쿠키, 회원보다 짧은 수명)을 백엔드에 추가합니다** (F-0 결정 C).
- 로그인 화면으로 보낼 때 지금 주소를 `returnTo`로 넘기고, 로그인 뒤에는 **우리 사이트 경로(`/`로 시작, `//`로 시작하지 않음)만** 받아 돌아갑니다 (열린 리다이렉트 방지, `safeReturnTo`).
- 화면 보호막(`RequireMember`, `RequireSeller`, `RequireAdmin`)은 로그인 화면으로 보내는 일만 합니다. 권한 검사는 서버가 합니다.
- **로그인 뒤 하던 일 이어서 하기**(장바구니 담기 등)는 돌아올 주소(`returnTo`)에 할 일을 실어 보냅니다 (예: `/products/105?addToCart=2`, F-1-3). 돌아오면 **주소에서 그 값을 먼저 지우고(replace)** 한 번만 실행합니다. 새로고침·뒤로 가기로 두 번 실행되지 않게 하기 위해서입니다. 효과 안에서는 `useEffectEvent`로 부르고, 다음 차례로 예약한 뒤 정리할 때 취소합니다(개발 모드 StrictMode의 두 번 실행 대비).
- 폴더: `api/`(API 호출), `auth/`(로그인·복원), `stores/`(Zustand), `routes/`(주소·보호막), `layouts/`, `pages/`(기능별 하위 폴더), `components/`(여러 화면이 쓰는 조각), `hooks/`, `utils/`. 화면이 많아지면 `pages/` 아래를 구매자·판매자·관리자로 나눕니다.
- **앱은 로그인 복원을 기다리지 않고 화면을 그립니다** (F-1-1). 공개 화면(상품 목록·상세)은 바로 보이고, 로그인이 필요한 화면은 보호막(`RequireMember`)이 복원이 끝날 때(`ready`)까지 기다린 뒤 판단합니다. 위쪽 막대는 복원 중에 로그인·로그아웃 버튼을 숨깁니다.
- **조회 API는 `useApiQuery(key, load)`로 부릅니다.** 조건이 바뀌면(key) 이전 요청을 취소해 늦게 온 옛 응답이 새 결과를 덮지 않게 하고, 다시 불러오는 동안 이전 데이터를 유지합니다. 서버 상태 라이브러리(React Query 등)는 쓰지 않습니다(tech-stack.md에 없음). 저장·결제처럼 상태를 바꾸는 요청은 이 훅을 쓰지 않고 이벤트에서 직접 부릅니다.
- **목록의 검색 조건(카테고리·검색어·페이지)은 주소창(URL)에 둡니다** (F-1 결정). 새로고침·뒤로 가기·링크 공유에도 같은 결과가 나옵니다. 주소의 `page`는 1부터, API는 0부터입니다. 주소 값은 사용자가 고칠 수 있으므로 zod로 확인하고, 틀린 값은 오류 대신 "조건 없음"으로 봅니다.
- MUI 9부터 `Stack`·`Box`의 시스템 속성(`alignItems=` 등)이 없습니다. 스타일은 `sx`로 줍니다.

**`any`를 쓰지 않습니다** (F-0 결정). 세 겹으로 막고, 모두 CI(`npm run lint`, `npm run typecheck`)에서 실패합니다.

| 겹 | 막는 것 | 도구 |
|---|---|---|
| 1. 컴파일러 | 타입을 빼먹어 생기는 `any` (암묵적 any) | `tsconfig` `strict` |
| 2. 린트 | 직접 쓴 `any`, `@ts-ignore`·`@ts-expect-error`로 오류 숨기기, `!`(null 아님 단정) | oxlint `no-explicit-any`, `ban-ts-comment`, `no-non-null-assertion` |
| 3. 타입 정보 린트 | 라이브러리가 돌려준 `any`를 쓰기(`axios` 응답 본문, `JSON.parse`), 근거 없는 `as` 단언, 기다리지 않은 Promise | `oxlint --type-aware` (oxlint-tsgolint) `no-unsafe-*`, `no-unsafe-type-assertion`, `no-floating-promises`, `no-misused-promises` |

- 밖에서 들어온 값(서버 응답, `catch`의 오류, `JSON.parse`, URL 값)은 `unknown`으로 받고 **zod 스키마나 `instanceof`·타입 가드로 좁혀서** 씁니다.
- **서버 응답은 zod로 실행 중에도 검사합니다.** `src/api/`의 기능별 파일에 응답 스키마를 쓰고, 타입은 `z.infer<typeof 스키마>`로 꺼냅니다(같은 모양을 두 번 쓰지 않음). 모양이 api.md와 다르면 `INVALID_RESPONSE` 오류가 나고, 콘솔에는 **틀린 칸 이름만** 남습니다(값은 남기지 않음).
- `http.get`·`post` 등은 `<unknown>`으로 받아 스키마로 검사합니다. 컴포넌트는 `src/api/`의 함수만 부릅니다.
- `as`는 근거 없이 쓰지 않습니다. `as const`는 됩니다.
- 기다리지 않을 Promise(이동, 이벤트 처리)는 `void`를 붙여 "일부러 기다리지 않음"을 표시합니다 (`onClick={() => void handleLogout()}`).
- 꼭 써야 하는 경우가 생기면 규칙을 끄지 말고 먼저 이유를 문서에 적고 상의합니다.
- 패키지는 `npm install --save-exact`로 정확한 버전을 적고 `package-lock.json`을 커밋합니다. CI는 `npm ci`로 설치합니다 (tech-stack.md 3장).


**결제 화면** (F-1-4, api.md 4.7·4.8)

- 결제창에 넘기는 금액은 **주문 생성 응답의 `totalAmount`**입니다. 장바구니에서 본 금액과 다르면 결제창을 열기 전에 확인 창으로 알립니다.
- 주문 생성 버튼은 `useState`로 끄는 것과 별도로 `useRef`로 한 번 더 막습니다. 상태는 다음 그리기에서야 바뀌어서, 아주 빠른 두 번 클릭은 둘 다 통과할 수 있습니다.
- 결제창을 닫으면 같은 `orderNo`를 다시 쓰지 않고 다음 결제에서 주문을 새로 만듭니다.
- 결제 승인 요청은 같은 `orderNo + paymentKey + amount`면 **요청 하나로 묶습니다** (`paymentConfirm.ts`). `PG_TIMEOUT`·응답 시간 초과·연결 끊김은 실패가 아니라 "결과 모름"으로 보고 3초·6초 뒤 다시 보낸 뒤, 그래도 모르면 "다시 확인" 버튼을 보여줍니다.
- 승인 요청의 제한 시간은 30초입니다 (서버가 Toss를 연결 3초 + 응답 10초로 두 번 부를 수 있음, POL-30).
- Toss 클라이언트 키는 `VITE_TOSS_CLIENT_KEY`(공개 키 `test_ck_…`)입니다. 시크릿 키는 프론트에 절대 넣지 않습니다.
- **배송지 입력** (2026-12-23 결정, api.md 4.7. 화면 `shippingForm.ts`와 백엔드 `ShippingAddress`가 같은 규칙):
  - 받는 분: 한글·영문·공백 2~50자. 숫자·특수문자는 **치는 즉시 칸 아래에 알리고 글자는 지우지 않습니다.** 한글은 조합하며 들어와서, 치는 도중에 글자를 걸러 내면 조합이 깨지기 때문입니다.
  - 연락처: 숫자만 들어가고(다른 글자는 칠 때 버림) 자동으로 하이픈을 넣습니다. 국내 번호 형식(010·011·016~019·02·지역번호·070)만 통과합니다.
  - 우편번호·주소: 카카오 우편번호 검색 결과로만 채우고 직접 고칠 수 없습니다. 상세 주소만 직접 입력합니다.
- **화면이 실행할 때 받아오는 외부 스크립트**는 `js.tosspayments.com`(결제창)과 `t1.kakaocdn.net`(우편번호 검색) 두 곳입니다. 나중에 CSP(스크립트 허용 목록)를 둘 때 이 두 곳을 넣습니다. 외부 스크립트가 돌려주는 값은 `unknown`으로 받아 zod로 확인합니다.

**주문 내역·구매 확정·결제 확인** (F-1-5, api.md 4.8-1·4.8-2·4.8-3·4.11, 2026-12-24·25 결정)

- 목록의 진행 상태는 서버가 준 `progress`를 그대로 보여 줍니다. 화면에서 판매자 주문 상태를 모아 다시 계산하지 않습니다 (규칙은 백엔드 `OrderProgress` 한 곳).
- 구매 확정은 되돌릴 수 없어서 **확인 창을 거친 뒤에만** 요청합니다. 확인 창의 확정 버튼도 결제와 같게 `useRef`로 두 번 누름을 막습니다.
- 확정 버튼은 판매자 주문이 `DELIVERED`이고 상품이 `ORDERED`일 때만 보입니다 (`orderStatus.ts`의 `canConfirm`). 서버가 거절하면(`ORDER_ITEM_NOT_DELIVERED` 등) 안내하고 주문을 다시 불러옵니다.
- **결과 모름 결제**(승인 요청에 Toss가 응답하지 않음)는 목록에 "결제 확인 중"으로 보이고, 상세 맨 위의 "결제 확인" 버튼으로 다시 확인합니다 (`PaymentCheckPanel`, `POST /api/payments/{paymentId}/recheck`). P1에는 결제 대사가 없어서 구매자가 누르지 않으면 정리되지 않습니다.
  - 제한 시간은 승인과 같게 30초, 두 번 누름은 `useRef`로 막습니다. 오류 분류는 결제 화면의 `classifyConfirmError`를 그대로 씁니다.
  - 승인되면 상세를 다시 불러오고, 아직 모르면 다시 누르게 두고, 승인되지 않았으면 장바구니로 안내합니다 (그 주문은 목록에서 사라짐).
  - 결제 결과 화면에서 "확인 중"으로 끝나면 "주문 내역으로" 링크를 함께 보여 줍니다.
- 송장번호 복사는 `navigator.clipboard`를 씁니다. https나 localhost에서만 동작하므로, 실패하면 "직접 선택해 복사해 주세요"라고 알립니다.

**판매자 신청** (F-2-1, api.md 4.3·4.3-1, 2026-12-25 결정)

- 판매자가 아닌 회원은 머리말의 "판매자 센터" 자리에 **"판매하기"**가 보이고, `/seller/apply`로 갑니다. 승인 대기·반려 상태도 같은 화면에서 봅니다.
- 입력 규칙은 백엔드 `SellerApplicationRequest`와 같게 `sellerApplyForm.ts` 한 곳에 둡니다. 사업자번호는 자동 하이픈(123-45-67890), 계좌번호는 숫자만(은행마다 하이픈 위치가 달라서 넣지 않음).
- 은행은 **주요 은행 목록**(금융결제원 코드)에서 고릅니다. 목록은 화면 코드의 `BANKS`이고, 서버는 숫자 3자리만 확인합니다.
- 계좌번호 원문은 화면 상태에만 두고 신청이 끝나면 지웁니다. 칸에는 `autoComplete="off"`를 붙입니다. 반려 뒤 다시 신청할 때는 가린 값만 있어서 계좌번호를 다시 입력받습니다.
- 신청이 끝나면 `loadMe()`로 내 정보를 다시 받아 머리말과 판매자 센터 상태를 맞춥니다.

**판매자 센터·상품 관리** (F-2-2, api.md 4.5·4.5-1·4.5-2, 2026-12-25 결정)

- 판매자 센터는 제목 아래 **위쪽 탭**(`SellerLayout`)으로 메뉴를 나눕니다. `/seller`는 첫 탭(`/seller/products`)으로 보냅니다. 탭은 화면을 만들 때마다 `TABS`에 더합니다.
- 상품 등록은 새 화면(`/seller/products/new`), 수정은 목록에서 **창**으로 합니다 (내 상품 하나 조회 API가 없어서 목록 한 줄 값으로 채움). 이미지 교체는 P2.
- 대표 이미지는 **고르자마자 올립니다.** 화면은 파일 종류(MIME)와 5MB만 미리 보고, 진짜 검사는 서버가 파일 앞부분으로 합니다. 미리보기는 `URL.createObjectURL`로 브라우저에서 바로 보여 주고 다 쓰면 돌려줍니다.
  - 업로드는 `FormData`로 보내고 `Content-Type`을 직접 넣지 않습니다 (axios가 경계 문자열까지 붙임). 제한 시간 30초.
  - 올리는 중에 다른 파일을 고르면 늦게 끝난 이전 결과는 버립니다 (`uploadSeq`).
- 금액 칸은 숫자만 받고 자동으로 쉼표를 넣습니다 (`formatAmountInput`). 배송비를 비우면 0원으로 보지 않고 오류입니다 (api.md 4.5).
- 판매 중지·재개는 바로 처리하고 알림만, **삭제는 확인 창 뒤에만** 보냅니다. 상품 하나에 대한 요청은 한 번에 하나만(`useRef`) 보내고, 끝나면 목록을 다시 부릅니다.
- 다른 화면이 넘긴 알림은 `navigate(..., { state: { notice } })`로 받고, 받은 뒤 기록의 state를 비웁니다 (새로고침하면 다시 뜨지 않게).

**판매자 주문 관리** (F-2-3, api.md 4.9·4.9-1·4.10, 2026-12-25 결정)

- 주문 탭은 처음에 **발송 대기**(`PAID`)부터 보여 줍니다. 거르기는 주소창 `?status=`이고, 없거나 모르는 값이면 발송 대기, 전체는 `status=ALL`입니다.
- 한 줄에 주문 상품·금액·배송지·송장을 다 보여 주고, 이 화면에서 발송까지 합니다. 배송지는 서버가 발송 전·배송 중에만 줍니다 (개인정보 최소화).
- 발송은 **창에서** 택배사를 고르고 송장번호(숫자 10~14자리, 하이픈은 칠 때 버림)를 넣습니다. 택배사 이름은 구매자 화면과 같은 `COURIER_LABEL`을 씁니다.
- 배송 완료는 **확인 창** 뒤에 처리합니다. **"발송 후 정해진 시간"과 "자동 구매 확정까지의 기간"(POL-09)은 화면에 숫자로 두지 않습니다.** 버튼은 늘 누를 수 있고, 이르면 서버의 `DELIVERY_TOO_EARLY` 문장을 그대로 보여 주고, 처리한 뒤에는 서버가 준 `autoConfirmAt` 날짜를 알립니다 (정책 숫자는 서버 설정 한 곳).
- 발송·배송 완료 모두 두 번 누름을 `useRef`로 막고, 끝나면(실패해도) 목록을 다시 부릅니다.

**판매자 정산** (F-2-4, api.md 4.12·4.13·4.14, 2026-12-25 결정)

- 정산 탭 한 화면에 위는 **요약**(정산 예정 잔액·다음 지급일·지난 정산, 미수금이 있으면 따로 알림), 아래는 **내역**입니다. 상세는 내역 줄을 눌러 `/seller/settlements/:id`.
- 내역 기간은 **빠른 선택**(전체·최근 1·3·6개월)과 **직접 날짜** 두 칸(브라우저 기본 `input type=date`, 새 라이브러리 없음)으로 고릅니다. 기준은 정산 기간 시작일이고 보낼 때는 `[from, to)`입니다.
  - 화면의 "끝 날짜"는 **포함**으로 보여 주고 보낼 때 하루를 더합니다 (`settlementRules.toApiRange`). 정산 기간 표시도 끝이 미포함이라 하루 전 날짜까지 씁니다.
  - 조건은 주소창에 둡니다: `?range=3m` 또는 `?from=2026-11-01&to=2026-11-30`, `?status=PAID`, `?page=2`.
  - 최대 조회 기간(정책 숫자)은 화면에 두지 않습니다. 서버가 400 `INVALID_INPUT`으로 막으면 칸별 이유(`fields`)를 그대로 보여 줍니다.
- **금액은 서버 값 그대로** 보여 줍니다. 지급 금액·합계를 화면에서 다시 계산하지 않고, 빼기 줄에는 글자(−)만 붙입니다. 요율은 1% = 100인 정수를 %로 바꿔 보여 주기만 합니다 (`formatRate`).
- 정산 항목은 넓은 화면은 **표**, 휴대폰 폭은 항목마다 **카드**입니다 (`useMediaQuery`, 가로로 넘치지 않게).

**머리말(위쪽 막대)**

- 휴대폰 폭(320~375px)에서도 한 줄에 들어가야 합니다. 메뉴를 추가하면 좁은 화면에서 줄이 바뀌지 않는지 봅니다. 버튼 글자는 줄바꿈하지 않고, 좁은 화면에서는 닉네임을 숨깁니다.

**화면 테스트** (F-1-4 결정: Testing Library + jsdom)

- 돈·상태가 걸린 화면 동작(두 번 누름, 한 번만 승인, 금액 확인)은 `.test.tsx`로 검사합니다. 파일 첫 줄에 `// @vitest-environment jsdom`을 씁니다.
- 서버와 외부(Toss)는 `vi.mock`으로 가짜로 바꾸고, 개발 모드와 같게 `<StrictMode>`로 감싸서 그립니다.
- 방어 코드를 지키는 테스트는 **그 코드를 빼면 실패하는지** 한 번 확인합니다. 빼도 통과하면 테스트가 그 방어를 검사하지 못하는 것입니다 (F-1-4에서 `useRef` 막기 테스트가 처음엔 그랬음).

---

## 15. 의존성과 DB 변경

- 라이브러리와 버전은 `docs/tech-stack.md`에 적힌 것만 씁니다. 새로 추가하려면 먼저 이 문서에 이유와 버전을 적습니다.
  이유: 왜 넣었는지 설명할 수 없는 라이브러리가 쌓이는 것을 막습니다.
- 프로젝트 중간에는 버전을 올리지 않습니다. 보안 패치(마지막 자리 숫자)만 올리고 변경 이력에 남깁니다.
- 테이블 변경은 Flyway 파일(`V번호__설명.sql`)로만 합니다. DB에 직접 `ALTER`하지 않습니다.
- **한 번 적용한 마이그레이션 파일은 고치지 않습니다.** 고칠 게 있으면 새 파일을 추가합니다.
  이유: 이미 적용한 파일을 고치면 Flyway가 체크섬 불일치로 서버를 띄우지 않고, 환경마다 DB가 달라집니다.
- ERD(`docs/erd.md`)와 마이그레이션 파일은 같은 PR에서 함께 고칩니다.

Spring Boot 4에서 바뀐 점(배치 스타터, `JobOperator`, Jackson 3 등)은 `docs/tech-stack.md` 2.3을 따릅니다.

---

## 16. 설정과 환경변수

### 🔴 절대 규칙: 민감한 정보는 GitHub에 올리지 않는다

1. **설정 파일(`application*.yml`)에 비밀값을 직접 쓰지 않습니다.** 환경변수 이름으로만 받습니다.
   ```yaml
   spring:
     datasource:
       url: ${DB_URL}
       username: ${DB_USERNAME}
       password: ${DB_PASSWORD}
   ```
2. **`.env` 파일은 절대 Git에 올리지 않습니다.** 프로젝트를 만들자마자 첫 커밋 전에 `.gitignore`에 넣습니다.
3. **개인정보와 민감한 정보는 GitHub에 올리지 않습니다.** 코드, 문서, 이슈, PR, 커밋 메시지, 스크린샷을 모두 포함합니다.

| 올리면 안 되는 것 | 예 |
|---|---|
| 비밀값 | DB 비밀번호, JWT 비밀키, 계좌 암호화 키, Toss 시크릿 키, 카카오 키, Grafana 비밀번호 |
| 개인정보 | 실제 이름, 전화번호, 이메일, 주소, 실제 계좌번호, 실제 사업자번호 |
| 비밀값이 보이는 자료 | 설정 화면 캡처, 환경변수가 찍힌 로그, curl 명령어의 인증 헤더 |
| 운영 데이터 | 서버 DB를 덤프한 파일, 실제 사용자 데이터 |

- 테스트 데이터와 데모 데이터에는 **가짜 값**만 씁니다. (예: `010-0000-0000`, 사업자번호는 형식만 맞는 가짜 번호)
- README에 공개하는 데모 계정(구매자, 판매자)은 이 규칙의 예외입니다. 처음부터 공개용으로 만든 가짜 계정이기 때문입니다. **관리자 계정은 공개하지 않습니다.** (FR-AUTH-07)

**`.gitignore`에 처음부터 넣을 것**

```gitignore
.env
.env.*
!.env.example
*.pem
*.key
*.p12
*.sql.gz
dump*.sql
```

**커밋 전에 확인**
- `git status`와 `git diff --staged`로 올라갈 파일을 직접 봅니다. `git add .`만 믿지 않습니다.
- GitHub 저장소 설정에서 **Secret scanning과 Push protection을 켭니다.** 알려진 형식의 키가 들어간 푸시를 GitHub가 막아줍니다.

**실수로 올렸다면**
1. **그 비밀값을 즉시 바꿉니다.** (DB 비밀번호 변경, Toss·카카오 키 재발급, JWT 비밀키 교체)
2. 그다음에 Git 기록에서 지웁니다.

순서가 중요합니다. 파일을 지우고 다시 커밋해도 **이전 커밋에는 값이 그대로 남아 있습니다.** 공개 저장소는 올라가는 순간 수집될 수 있어서, 지우는 것만으로는 안전해지지 않습니다. 값을 바꾸는 게 먼저입니다.

### 프로필

| 프로필 | 쓰는 곳 | 특징 |
|---|---|---|
| `local` | 내 PC | 로컬 MySQL 8.0.42, SQL 로그 켬, 정산 주기 `DAILY` 가능 (POL-14) |
| `test` | 자동 테스트 | Testcontainers MySQL, 고정 `Clock`, 외부 API는 가짜 객체 |
| `perf` | 성능 측정 | SQL 로그 끔, 로그 레벨 `WARN` (Ticksy에서 SQL 로그가 측정값을 흐린 경험) |
| `prod` | 배포 서버 | 정산 주기 `WEEKLY` 고정, 로그 레벨 `INFO` |

### 설정 파일

| 파일 | 내용 | Git |
|---|---|---|
| `application.yml` | 모든 프로필에 공통인 설정. **비밀값 없음** | 올림 |
| `application-{프로필}.yml` | 프로필별로 다른 설정. **비밀값 없음** | 올림 |
| `.env` | 비밀값의 실제 값. **위치는 `backend/.env`** (spring-dotenv는 서버를 실행하는 폴더에서 읽음) | **올리지 않음** (`.gitignore`) |
| `.env.example` | `.env`에 들어갈 키 이름만, 값은 비움. 위치는 `backend/.env.example`. **키는 기능을 만드는 PR에서 그때그때 추가** | 올림 |

- 비밀값은 설정 파일에 `${DB_PASSWORD}`처럼 환경변수 이름으로만 씁니다.
- **비밀값에 기본값을 넣지 않습니다.** `${DB_PASSWORD:1234}`처럼 쓰면 그 기본값이 Git에 남습니다.
  값이 없으면 서버가 켜지지 않는 게 맞습니다. 빠진 걸 바로 알 수 있기 때문입니다.
- `.env`의 키를 추가하면 `.env.example`에도 같은 PR에서 추가합니다.

이유: Ticksy에서는 비밀값이 `application.yml`에 들어가 있어서, 파일을 고칠 때마다 커밋에 섞이지 않게 신경 써야 했습니다. (NFR-SEC-06)

### 환경변수 목록

| 키 | 용도 | 비고 |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | DB 접속 | |
| `JWT_SECRET` | 토큰 서명 | |
| `ADMIN_LOGIN_ID`, `ADMIN_PASSWORD` | 첫 관리자 계정 (FR-AUTH-04) | 아래 "관리자 계정" 참고. **비어 있으면 만들지 않고 넘어감** (기본값 없음 규칙의 예외) |
| `ACCOUNT_ENCRYPTION_KEY_V1` | 계좌번호 암호화 키 1번 (POL-37). 32바이트를 Base64로 | **잃어버리면 그 키로 잠근 계좌번호를 복구할 수 없음.** 서버 밖에도 따로 보관. 키를 바꾸면 `_V2`를 추가하고 `_V1`은 지우지 않음 |
| `IMAGE_STORAGE_DIR` | 상품 이미지 저장 폴더 (8-2) | **비밀이 아니라 기본값(`./data/images`)이 있음.** 배포 서버는 Docker 볼륨 경로. **백업 대상** (#13) |
| `DEMO_RESET_ENABLED` | 매일 04:00 데모 데이터 초기화 (FR-AUTH-07, ADR 0004) | **비밀이 아니라 기본값(`false`)이 있음.** 배포 서버만 `true` |
| `TOSS_SECRET_KEY` | 결제 승인, 취소 | |
| `KAKAO_CLIENT_ID`, `KAKAO_CLIENT_SECRET`, `KAKAO_REDIRECT_URI` | 카카오 로그인 (P2) | 리다이렉트 주소는 로컬과 서버가 다름 |
| `MOCK_BANK_URL` | 모의 은행 주소 | |
| `GRAFANA_ADMIN_PASSWORD` | Grafana 관리자 | Docker Compose에서 사용 |

프론트(`frontend/.env`)

| 키 | 용도 |
|---|---|
| `VITE_API_BASE_URL` | 백엔드 주소. 기본은 상대 경로 `/api` (14장). 배포 방식을 정한 뒤 필요할 때만 씀 |
| `VITE_TOSS_CLIENT_KEY` | 결제창 (공개 키) |

- **`VITE_`로 시작하는 값은 빌드 결과물에 그대로 들어가서 누구나 볼 수 있습니다.** 공개해도 되는 값만 넣습니다. 시크릿 키는 절대 넣지 않습니다.

### 관리자 계정 (FR-AUTH-04)

관리자는 회원가입으로 만들 수 없고, 비밀번호와 해시를 Git에 올리지 않습니다.
그래서 **서버가 켜질 때 환경변수 `ADMIN_LOGIN_ID`, `ADMIN_PASSWORD`로 만듭니다.**

1. **`.env`의 비밀번호가 기준입니다.** 그 아이디의 관리자가 없으면 만들고, 있으면 `.env` 비밀번호와 DB 해시를 비교해 **다르면 `.env` 값으로 바꾸고 WARN 로그**를 남깁니다.
   P1에는 관리자 비밀번호 변경 화면이 없어서 `.env`가 유일한 기준입니다.
   (#7 7-4에서 바꿈: 작업 기록과 `seller.reviewed_by`가 `admin_id`를 외래 키로 가리켜, 예전 방법인 "행을 지우고 재시작"을 쓸 수 없게 됨)
   관리자 화면에서 비밀번호를 바꾸는 기능이 생기면 이 규칙을 다시 정합니다. 그대로 두면 재시작 때 `.env` 값으로 되돌아갑니다.
2. **비밀번호가 12자보다 짧으면 서버가 켜지지 않습니다.**
3. **로그에는 `adminId`만 남깁니다.** 관리자 아이디는 공개하지 않는 값이라 로그에도 남기지 않습니다.
4. **두 값이 비어 있으면 만들지 않고 넘어갑니다.** 관리자 생성은 서버가 돌아가는 데 꼭 필요한 기능이 아니라서,
   `.env`가 없는 GitHub Actions에서도 테스트가 돌게 하기 위해서입니다. 설정 파일에는 `${ADMIN_LOGIN_ID:}`처럼 **빈 기본값**만 씁니다.
   빈 값은 비밀이 아니라서 "비밀값에 기본값을 넣지 않는다" 규칙을 어기지 않습니다.

**비밀번호를 바꾸려면** (P1 기준): `.env`의 `ADMIN_PASSWORD`를 바꾸고 재시작합니다.
로그에 "관리자 비밀번호를 .env(ADMIN_PASSWORD) 값으로 바꿨습니다"가 나오면 적용된 것입니다.
다시 재시작했을 때 "관리자 계정이 이미 있고 비밀번호도 같아 그대로 둡니다"가 나오면 정상입니다.

**아이디(`ADMIN_LOGIN_ID`)는 바꾸지 않습니다.** 바꾸면 관리자가 하나 더 생기고, 예전 계정은 예전 비밀번호로 계속 로그인할 수 있습니다 (#7 7-4 약점 1).

다른 방법을 쓰지 않은 이유
- 마이그레이션에 해시를 넣기: 공개 저장소의 해시는 누구나 내려받아 시간 제한 없이 맞혀 볼 수 있음 (로그인 시도 제한이 소용없음)
- 첫 접속 때 관리자 만들기 화면: 배포 직후 나보다 먼저 들어온 사람이 관리자가 됨
- 서버 DB에 직접 INSERT: 무료 서버가 회수되어 다시 만들 때 빠뜨리기 쉬움 (NFR-AVL-04)

### 정책 숫자

정산 주기, 자동 구매 확정 일수, 지급 최대 시도 횟수, 외부 API 제한 시간처럼 정책에 나오는 숫자는 코드에 직접 쓰지 않습니다.
`@ConfigurationProperties` 클래스로 묶고, 값은 설정 파일에 둡니다. (정책 문서의 설정값 목록과 이름을 맞춤)

- 데모 계정 아이디(`ttak.demo.login-ids`)와 데모 판매자 상품 상한(`ttak.demo.max-products`)도 설정 파일에 둡니다 (S-10, #8 8-3).
  아이디는 README에 공개하는 값이라 비밀이 아니어서 환경변수가 아니라 yml에 둡니다. 실서비스로 바뀌면 목록을 비웁니다.
- 예외: 카테고리와 초기 수수료율은 정책 숫자이지만 **마이그레이션 파일에** 둡니다 (18장 "기준 데이터").

이유: 정책이 바뀌었을 때 고칠 곳이 한 군데여야 합니다. 테스트에서 값을 바꿔 경계 상황을 만들기도 쉽습니다.

### 16장 부록: 설정 파일 예시

> 한 줄 요약: **설정 파일에는 값이 어디서 오는지(환경변수 이름)만 쓰고, 실제 비밀값은 Git에 올라가지 않는 `.env`에만 둔다.**
> 아래 이름과 값은 예시입니다. 뼈대를 만들 때 실제 설정에 맞춰 고칩니다.

#### `application.yml` (공통, Git에 올림)

```yaml
spring:
  application:
    name: ttak

  # 프로필을 따로 정하지 않으면 local. 배포 서버는 환경변수 SPRING_PROFILES_ACTIVE=prod로 덮어씀
  profiles:
    default: local

  # DB 접속 정보는 환경변수로만 받고 기본값은 넣지 않음
  datasource:
    url: ${DB_URL}
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
    hikari:
      maximum-pool-size: 10

  # 테이블은 전부 Flyway 파일로만 만듦
  flyway:
    enabled: true
    locations: classpath:db/migration

  batch:
    job:
      enabled: false            # 서버가 켜질 때 배치가 저절로 실행되지 않게
    jdbc:
      initialize-schema: never  # 배치 메타 테이블도 Flyway 파일로 만듦 (V-04에서 확인)

  jackson:
    time-zone: Asia/Seoul

  # 이미지 업로드 크기 (S-03). 서비스에서도 한 번 더 검사 (ttak.image.max-size)
  servlet:
    multipart:
      max-file-size: 5MB
      max-request-size: 6MB

  # 카카오 로그인 (P2): 키는 환경변수, 공개된 주소만 직접 씀. 카카오 이슈에서 추가
  # security.oauth2.client.registration.kakao ...

mybatis:
  mapper-locations: classpath:mapper/**/*.xml
  type-handlers-package: com.ttak.common.mybatis   # Money, FeeRate 변환 (3장)
  configuration:
    map-underscore-to-camel-case: true
    local-cache-scope: statement                   # 7장, 7-5 트러블슈팅

management:
  endpoints:
    web:
      exposure:
        include: health, prometheus

server:
  error:
    include-stacktrace: never
  forward-headers-strategy: native   # S-02: Caddy가 붙인 X-Forwarded-For로 진짜 IP
  tomcat:
    max-swallow-size: 10MB           # 크기 초과 업로드도 400으로 응답하게 (8-2)

# 우리 프로젝트 설정 (@ConfigurationProperties로 받음)
ttak:
  jwt:
    secret: ${JWT_SECRET}
    access-token-ttl: 30m

  refresh-token:
    ttl: 14d
    reuse-grace: 10s
    cookie-secure: true

  auth-limit:
    login-max-failures: 5
    login-lock-duration: 15m
    requests-per-minute: 20
    max-tracked-keys: 100000

  admin:
    login-id: ${ADMIN_LOGIN_ID:}     # 비어 있으면 관리자를 만들지 않음 (16장 "관리자 계정")
    password: ${ADMIN_PASSWORD:}
    name: 관리자

  account-encryption:
    active-key-version: 1                    # 새로 암호화할 때 쓰는 키 버전 (설계 재검토 E-06)
    keys:
      1: ${ACCOUNT_ENCRYPTION_KEY_V1}        # POL-37. 복호화는 저장된 버전의 키로

  image:
    storage-dir: ${IMAGE_STORAGE_DIR:./data/images}   # 비밀이 아니라 기본값을 둠
    max-size: 5MB
    url-prefix: /images/

  # 데모 계정 (FR-AUTH-07, 설계 재검토 S-10, ADR 0004). README에 공개하는 값이라 비밀값 아님
  demo:
    login-ids: demobuyer, demoseller         # @LoginId 규칙(영문 소문자·숫자 4~20자)을 지켜야 로그인 가능
    max-products: 20                         # 데모 판매자 상품 개수 상한
    protected-product-ids: 1, 2, 3           # 삭제·판매 중지할 수 없는 기본 상품 (앱이 이 ID로 만든다)
    seed:
      on-startup: true                       # 켤 때 처음 상태를 맞춤 (자동 테스트는 false)
      seller-login-id: demoseller
      password: demo1234!                    # README에 공개하는 데모 비밀번호
    reset:
      enabled: ${DEMO_RESET_ENABLED:false}   # 매일 04:00 초기화. 배포 서버만 true
      cron: "0 0 4 * * *"

  toss:
    base-url: https://api.tosspayments.com
    secret-key: ${TOSS_SECRET_KEY}
    connect-timeout: 3s                      # POL-30
    read-timeout: 10s                        # 결제 승인·취소·단건 조회 (화면 요청)
    reconciliation-read-timeout: 90s         # 대사 배치의 거래·정산 조회. Toss 안내 최대 60초 (POL-25, 30)

  bank:
    base-url: ${MOCK_BANK_URL}
    connect-timeout: 3s
    read-timeout: 10s
    stale-request-after: 5m                  # "요청함"으로 남은 지급 시도를 조회하기까지. 연결+응답 제한보다 길게 (#12 12-2)

  # 정책 숫자: 코드에 직접 쓰지 않고 여기서 받음
  policy:
    settlement-cycle: WEEKLY                 # POL-14
    auto-confirm-days: 7                     # POL-09
    delivery-min-days-after-ship: 1          # POL-09
    payout-max-attempts: 3                   # POL-20
    fee-rate-max-bps: 3000                   # POL-03 (30%)
    fee-rate-confirm-threshold-bps: 500      # POL-03 (5%p 이상 바꾸면 확인)
```

- 비밀값은 전부 `${...}`로만 받고 기본값을 넣지 않습니다.
- Toss·카카오 API 주소처럼 원래 공개된 값은 직접 씁니다.
- 정책 숫자는 설정 파일에 두고 옆에 정책 ID를 답니다.

#### `application-local.yml` (내 PC, Git에 올림)

```yaml
spring:
  datasource:
    url: ${DB_URL}
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}

ttak:
  policy:
    settlement-cycle: DAILY       # 개발할 때만 매일 정산으로 테스트 (POL-14)

logging:
  level:
    com.ttak: DEBUG                # MyBatis 매퍼의 SQL도 DEBUG에서 보임
```

#### `application-prod.yml` (배포 서버, Git에 올림)

```yaml
spring:
  datasource:
    url: ${DB_URL}
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}

ttak:
  policy:
    settlement-cycle: WEEKLY      # 운영은 주정산 고정

management:
  endpoint:
    health:
      show-details: never         # 서버 내부 정보를 밖에 보여주지 않음

logging:
  level:
    root: INFO
```

프로필 파일에는 비밀값이 없고, 프로필마다 다른 동작만 적습니다. `perf`도 같은 방식입니다. (SQL 로그 끔, 로그 레벨 `WARN`)

#### `src/test/resources/application-test.yml` (자동 테스트, Git에 올림)

```yaml
# DB는 Testcontainers가 띄운 MySQL 8.0.42가 @ServiceConnection으로 자동 연결됨.
# 아래 datasource 값은 application.yml의 ${DB_URL} 등을 대신하는 자리 채우기용 가짜 값 (실제 접속에 안 쓰임)
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/replaced_by_testcontainers
    username: test-only
    password: test-only

ttak:
  jwt:
    secret: test-only-jwt-secret-not-used-anywhere-else-0000000000

  # 통합 테스트들은 앱 하나를 같이 쓰고 모두 127.0.0.1에서 요청해서, 제한을 사실상 없앤다
  # (제한 자체는 LoginAttemptLimiterTest, AuthRateLimitFilterTest, AuthLimitPolicyTest가 따로 확인)
  auth-limit:
    login-max-failures: 1000
    login-lock-duration: 15m
    requests-per-minute: 100000
    max-tracked-keys: 100000

  # "test-only-account-key-v1-0000000"(32바이트)를 Base64로 바꾼 테스트 전용 가짜 키
  account-encryption:
    active-key-version: 1
    keys:
      1: dGVzdC1vbmx5LWFjY291bnQta2V5LXYxLTAwMDAwMDA=

  # 테스트가 올린 이미지는 build 폴더에 (gradlew clean으로 지워지고 Git에 안 올라감)
  image:
    storage-dir: build/test-images

  toss:
    secret-key: test_sk_fake
  bank:
    base-url: http://localhost:0
```

**규칙의 유일한 예외입니다.** GitHub Actions에는 `.env`가 없어서, 테스트 전용 **가짜 값**을 직접 적습니다.
- 이 파일은 `test` 프로필이라, DB를 쓰는 테스트 클래스에 **`@ActiveProfiles("test")`** 를 붙여야 적용됩니다. 붙이지 않으면 기본 프로필(`local`)로 돌아서 `.env`를 찾습니다.
- 같은 키가 `application.yml`과 이 파일에 둘 다 있으면 이 파일이 이깁니다. 그래서 `${DB_URL}`을 읽지 않습니다.
- 실제 서비스 어디에서도 쓰지 않는 값이라 유출돼도 피해가 없습니다.
- `test-`, `fake`처럼 누가 봐도 가짜인 이름을 씁니다. 실제 키를 복사해 넣는 실수를 막기 위해서입니다.
- **실제 키(테스트 키 포함)는 이 파일에 절대 넣지 않습니다.** Toss 테스트 시크릿 키도 실제 키입니다.

#### `backend/.env.example` (Git에 올림)

```dotenv
# 이 파일을 복사해서 .env를 만들고 값을 채우세요.
# .env는 절대 Git에 올리지 않습니다.

# 프로필은 .env가 아니라 application.yml의 spring.profiles.default(local)로 정함

# DB
DB_URL=
DB_USERNAME=
DB_PASSWORD=

# 인증
ADMIN_LOGIN_ID=
ADMIN_PASSWORD=
JWT_SECRET=
KAKAO_CLIENT_ID=
KAKAO_CLIENT_SECRET=
KAKAO_REDIRECT_URI=

# 암호화 (잃어버리면 저장된 계좌번호를 복구할 수 없음. 서버 밖에도 따로 보관)
ACCOUNT_ENCRYPTION_KEY_V1=

# 외부 API
TOSS_SECRET_KEY=
MOCK_BANK_URL=

# 모니터링
GRAFANA_ADMIN_PASSWORD=
```

키 이름만 있고 값은 비어 있습니다. 저장소를 받은 사람에게 "어떤 값을 채워야 서버가 켜지는지" 알려주는 안내서입니다.

#### `backend/.env` (내 PC와 서버에만 있음, **Git에 절대 올리지 않음**)

```dotenv
DB_URL=jdbc:mysql://localhost:3306/ttak?serverTimezone=Asia/Seoul&characterEncoding=UTF-8
DB_USERNAME=ttak_app
DB_PASSWORD=<내 DB 비밀번호>

ADMIN_LOGIN_ID=<공개하지 않는 관리자 아이디>
ADMIN_PASSWORD=<12자 이상>
JWT_SECRET=<32바이트 이상 무작위 문자열>
KAKAO_CLIENT_ID=<카카오 개발자 콘솔의 REST API 키>
KAKAO_CLIENT_SECRET=<카카오 개발자 콘솔의 Client Secret>
KAKAO_REDIRECT_URI=http://localhost:8080/login/oauth2/code/kakao

ACCOUNT_ENCRYPTION_KEY_V1=<32바이트 무작위 값을 Base64로>

TOSS_SECRET_KEY=<토스 개발자센터의 테스트 시크릿 키>
MOCK_BANK_URL=http://localhost:8090

GRAFANA_ADMIN_PASSWORD=<원하는 비밀번호>
```

- `DB_USERNAME`은 `root`가 아니라 **이 프로젝트 전용 계정**(`ttak_app`)을 만들어 씁니다. 비밀번호가 새도 다른 DB까지 위험해지지 않습니다.
- 서버의 `.env`는 서버에서 직접 만듭니다. Git이나 메신저로 옮기지 않습니다.

#### 값이 앱에 들어가는 경로

| 환경 | `.env`를 누가 읽나 |
|---|---|
| 로컬 (IntelliJ에서 실행) | `spring-dotenv`가 실행 폴더(`backend/`)의 `.env`를 읽음 (Ticksy와 같은 방식) |
| 로컬 (`docker compose up`) | `docker-compose.yml`의 `env_file`이 `backend/.env`·`mock-bank/.env`를 그대로(`format: raw`) 넣고, 컨테이너 안 주소(`DB_URL`, `MOCK_BANK_URL` 등)만 `environment`로 덮어씀. `.dockerignore`로 `.env`는 이미지에 들어가지 않음 (#12 12-7) |
| 배포 서버 | `docker-compose.yml`의 `env_file: .env`가 컨테이너에 넣음 |
| GitHub Actions | `.env` 없음. `application-test.yml`의 가짜 값으로 테스트 |

---

## 17. 배치

### 이름

| 대상 | 규칙 | 예시 |
|---|---|---|
| Job | **대상 + 동작 + `Job`** | 아래 표 |
| Step | Job 이름에서 `Job`을 `Step`으로 | `settlementFirstConfirmStep` |
| 설정 클래스 | Job 이름 + `Config` (첫 글자 대문자) | `settlement/batch/SettlementFirstConfirmJobConfig` |

| 배치 | Job 이름 | 패키지 |
|---|---|---|
| 자동 구매 확정 | `purchaseAutoConfirmJob` | `order/batch` |
| 정산 1차 확정 | `settlementFirstConfirmJob` | `settlement/batch` |
| 정산 2차 확정 | `settlementSecondConfirmJob` | `settlement/batch` |
| 지급 | `payoutJob` | `payout/batch` |
| 대사 | `reconciliationJob` | `reconciliation/batch` |

**"확정"이 들어가는 이름에는 반드시 무엇의 확정인지(`purchase` 또는 `settlement`)를 앞에 붙입니다.**
이유: 이 프로젝트에는 확정이 세 가지(구매 확정, 정산 1차 확정, 정산 2차 확정) 있어서, 이름만 보고 어떤 확정인지 알 수 있어야 합니다.
Job 이름은 관리자 수동 실행 주소와 Spring Batch 실행 이력(`BATCH_JOB_INSTANCE.JOB_NAME`)에 그대로 남기 때문에, **서버에서 한 번 실행한 뒤에는 바꾸지 않습니다.** (설계 재검토 A-02)

### 실행 인자

- **Job 안에서 "지금"을 구하지 않습니다.** 처리할 기간이나 기준 날짜는 인자로 받습니다. (POL-28)

| 인자 | 쓰는 Job | 값 |
|---|---|---|
| `periodStart` | 1차·2차 확정 | 정산 기간 시작일 (월요일, `LocalDate`) |
| `targetDate` | 자동 구매 확정, 지급, 대사 | 기준 날짜 (`LocalDate`) |
| `requestedAt` | 수동 실행일 때만 | 실행 요청 시각. 같은 기간을 새 실행으로 만들기 위함 (POL-28) |

- `Clock`으로 현재 시각을 구해서 인자를 만드는 건 **스케줄러**가 합니다. Job은 받은 인자만 씁니다.
  이유: 인자만 바꾸면 지난 기간도 똑같이 다시 처리할 수 있고, 테스트에서 시각을 조작할 필요가 없습니다.

### 실행

- 실행은 `JobOperator`로 합니다. `JobLauncher`는 쓰지 않습니다. (`tech-stack.md` 2.3)
- 스케줄러(`@Scheduled`)는 인자를 만들어 Job을 시작하는 일만 합니다. 업무 로직을 넣지 않습니다. 시간대는 `zone = "Asia/Seoul"`로 적습니다.
- **같은 기간의 같은 Job이 실행 중이면 새로 시작하지 않습니다.** (POL-29)
  수동 실행은 `requestedAt` 때문에 인자가 달라서 Spring Batch가 중복으로 보지 않습니다. 그래서 시작 전에 `JobRepository`로 실행 중인 같은 기간의 실행이 있는지 직접 확인합니다.

### 트랜잭션과 실패 격리

- **판매자 한 명의 처리를 트랜잭션 하나로 합니다.** (POL-29) 한 판매자가 실패해도 다른 판매자는 계속 처리합니다.
- 실패한 판매자는 건너뛰고 `settlement_failure`에 원인을 남깁니다. 다음 실행 때 다시 처리 대상이 됩니다.
  원인(`error_message`)에는 **예외 종류와 우리 에러 코드만** 남깁니다 (예: `BusinessException SETTLEMENT_NOT_PAYABLE`). DB 예외의 원본 메시지는 SQL 값이 섞일 수 있어서 남기지 않고, 자세한 원인은 같은 `job_execution_id`의 서버 로그로 찾습니다 (#11 11-0).
- 정산 확정 Job(1차·2차)은 마지막 단계로 그 기간의 정합성 점검(`SettlementConsistencyCheckTasklet`)을 둡니다. 틀리면 Job이 FAILED입니다 (requirements.md NFR-INT, #11 11-4).
  지급 Job도 마지막 단계로 그날 완료분의 정합성 점검(`PayoutConsistencyCheckTasklet`)을 둡니다 (#12 12-4).
- 배치 테스트는 `BatchRuns.start(...)`로 매번 새 실행을 만듭니다 (실행 이력이 테스트끼리 남아서). "같은 인자 두 번"을 확인하는 테스트만 같은 인자를 직접 넣습니다.
- 구현 방식(chunk 크기 1 + 건너뛰기, 또는 판매자별 서비스 호출)은 뼈대를 만들 때 정하고, 정한 이유를 `docs/decisions/`에 남깁니다.
  → **정함: Tasklet + 대상마다 서비스 호출, Tasklet에는 트랜잭션 관리자를 주지 않음** (`docs/decisions/0003`, #10 10-5)

### 처리 대상 읽기

- **처리 대상은 데이터 상태로 고릅니다.** (아직 정산되지 않은 항목, POL-16) 실행 기록에 기대지 않습니다.
- **처리하면 결과가 바뀌는 조건으로 `LIMIT ... OFFSET` 페이지 읽기를 하지 않습니다.**
  1페이지를 처리하면 그 행들이 조건에서 빠져서, 2페이지를 읽을 때 처리하지 않은 행을 건너뜁니다.
  `WHERE seller_id > #{lastSellerId} ORDER BY seller_id LIMIT #{size}`처럼 마지막으로 읽은 키 다음부터 읽습니다.

### 중복 방지

- 마지막 방어선은 DB 유니크 제약입니다. (`(seller_id, period_start)` 등, NFR-INT-01)
- 유니크 제약 위반은 "이미 처리된 것"으로 보고 `WARN` 로그를 남긴 뒤 건너뜁니다. 실패로 세지 않습니다.
- **유니크 위반 뒤 "먼저 저장된 행"을 같은 트랜잭션에서 다시 읽을 때는 잠금 읽기(`FOR SHARE`)를 씁니다.**
  MySQL 기본 격리 수준(REPEATABLE READ)에서 보통 `SELECT`는 그 트랜잭션이 처음 읽은 시점의 값을 보여줘서,
  방금 커밋된 다른 요청의 행이 보이지 않습니다 ("없음"으로 나옴). 잠금 읽기는 지금 커밋된 값을 읽습니다 (모의 은행, #12 12-6)

### 외부 호출이 있는 배치 (지급)

1. 지급 시도를 먼저 저장하고 커밋합니다. (멱등 키 포함, POL-20)
2. 트랜잭션 밖에서 모의 은행을 호출합니다. (POL-30)
3. 결과를 새 트랜잭션에서 저장합니다. 응답이 없으면 `UNKNOWN`으로 저장하고 새 시도를 만들지 않습니다.

순서를 바꾸면 은행에는 돈이 나갔는데 우리 쪽 기록이 없는 상황이 생길 수 있습니다.

### 로그와 테스트

- 시작·종료, 처리 건수, 실패 판매자 수를 `INFO`로 남깁니다. 로그에는 Job 실행 ID와 판매자 ID를 함께 남깁니다. (NFR-OBS-03)
- Job마다 아래 세 가지는 반드시 테스트합니다.
  - 같은 인자로 두 번 실행해도 결과가 한 번만 생기는지 (POL-29)
  - 중간에 실패한 뒤 다시 실행하면 처리된 판매자는 건너뛰고 나머지만 처리하는지 (NFR-AVL-01)
  - 기간 경계: 일요일 23:59:59의 항목은 들어가고 월요일 00:00:00의 항목은 빠지는지

---

## 18. DB 이름과 SQL

ERD의 공통 규칙(`docs/erd.md` 0장)을 따르고, 거기 없는 이름은 아래 규칙으로 짓습니다.

### 컬럼

| 대상 | 규칙 | 예시 |
|---|---|---|
| 기본 키 | `테이블명_id` | `settlement_id` |
| 외래 키 | 참조하는 테이블의 기본 키 이름 그대로 | `seller_id` |
| 시각 (`DATETIME`) | `_at` | `confirmed_at`, `paid_at` |
| 날짜 (`DATE`) | `_date`. 기간은 `_start`, `_end` | `target_date`, `period_start` |
| 금액 | `_amount` | `fee_amount` |
| 요율 | `_bps` (1% = 100) | `fee_rate_bps` |
| 상태 | `status` | |

참·거짓 컬럼은 가능하면 만들지 않고 상태 컬럼으로 표현합니다. (예외: 부분 유니크를 위한 `active_flag`)

### 제약과 인덱스

| 대상 | 규칙 | 예시 |
|---|---|---|
| 유니크 | `uk_테이블_설명` | `uk_settlement_seller_period` |
| 인덱스 | `idx_테이블_컬럼들` | `idx_settlement_item_status_confirmed` |
| 외래 키 | `fk_테이블_참조테이블` | `fk_settlement_seller` |
| 체크 | `ck_테이블_설명` | `ck_member_login_method` |

- 이름은 MySQL 제한인 64자를 넘지 않게 줄여 씁니다.
- 이유: 제약 위반 오류 메시지에 제약 이름이 나옵니다. 이름만 보고 어떤 규칙이 막았는지 알 수 있어야 합니다.
- **NULL이 될 수 있는 칸을 CHECK에서 비교할 때는 `IS NOT NULL`을 함께 씁니다.**
  `BETWEEN`뿐 아니라 **`IN (...)`, `=`, `<>`, `>`도 같습니다.** NULL과 비교하면 모두 "알 수 없음"이 됩니다 (#11 11-0에서 `hold_reason IN (...)`으로 같은 실수가 다시 나옴).
  마이그레이션을 만들면 CHECK마다 "NULL 가능 칸 × 비교 연산자" 점검표를 PR 설명에 붙입니다.
  이유: CHECK는 결과가 거짓일 때만 막고, "알 수 없음(NULL)"이면 통과시킵니다. `fee_rate_bps BETWEEN 1 AND 10000`만 쓰면 NULL이 들어갑니다 (#10 10-0). 테이블 테스트에 "NULL이면 거부" 경우를 꼭 넣습니다.

### 테이블 만들기

- 엔진은 `InnoDB`, 문자셋은 `utf8mb4`, 정렬 방식은 `utf8mb4_0900_ai_ci`로 적습니다. 서버 기본값에 기대지 않습니다.
- 모든 테이블과 컬럼에 `COMMENT`를 답니다. ERD의 설명과 같은 내용입니다.

### Flyway 파일

- 위치: `src/main/resources/db/migration`
- 이름: `V번호__동작_대상.sql` (예: `V1__create_member_tables.sql`, `V7__add_index_settlement_item.sql`)
- 파일 하나에는 한 가지 목적의 변경만 넣습니다.
- 데모 계정 데이터(FR-AUTH-07)는 마이그레이션 파일에 넣지 않습니다. 앱이 켜질 때 만들고 매일 되돌립니다 (`com.ttak.demo`, ADR 0004).
  이유: 마이그레이션은 모든 환경에 한 번만 적용되는 스키마 변경이고, 데모 데이터는 다시 넣거나 지울 수 있어야 합니다.
  계좌 암호문은 서버마다 키가 달라 SQL 파일로 만들 수 없습니다.
- **기준 데이터는 마이그레이션에 넣습니다.** 서비스가 돌아가는 데 꼭 필요하고, 모든 환경(로컬, 테스트, 배포)에 똑같이 있어야 하는 데이터입니다.

| 기준 데이터 | 마이그레이션 | 없으면 |
|---|---|---|
| 카테고리 3개 (`CLOTHING`, `FOOD`, `ETC`) | V5 (#8 8-1) | 상품을 등록할 수 없음 |
| 초기 수수료율 (의류 1200, 식품 800, 기타 1000, POL-03) | V6 예정 (#8 8-1 약점 1 결정) | 주문할 수 없음 |

  ID는 직접 적습니다 (`category_id = 1`). API 예시와 다른 기준 데이터가 이 번호에 기대기 때문입니다.
  서버를 새로 만들 때(NFR-AVL-04) 사람이 넣는 걸 잊을 수 없게 하기 위해서입니다.

### SQL 작성

- SQL 예약어는 대문자로 씁니다. (`SELECT`, `WHERE`)
- `SELECT *`를 쓰지 않습니다. 필요한 컬럼만 적습니다.
  이유: 컬럼이 추가되면 결과 매핑이 조용히 바뀌고, 필요 없는 데이터까지 읽습니다.
- 목록 조회 SQL은 실행 계획(`EXPLAIN`)을 확인하고, 인덱스를 타지 않으면 이유를 PR에 적습니다.

---

## 19. 완료 기준

기능 요구사항(FR) 하나는 아래를 모두 만족해야 "완료"입니다.
하나라도 빠지면 PR을 합치지 않습니다.

**코드**
- [ ] 이 문서의 규칙을 지켰다
- [ ] AI가 만든 코드를 한 줄씩 설명할 수 있다 (13장)

**테스트**
- [ ] 이름에 FR ID가 붙은 테스트가 있고 통과한다 (11장)
- [ ] 성공하는 경우와, 실패해서 에러 코드가 나는 경우를 각각 하나 이상 테스트했다
- [ ] 11장 "반드시 테스트하는 것"에 해당하면 그 테스트가 있다
- [ ] GitHub Actions의 자동 테스트가 통과한다

**문서**
- [ ] API가 `docs/api.md`의 명세(요청, 응답, 에러 코드)와 같다. 다르게 만들었다면 같은 PR에서 명세를 고쳤다
- [ ] 테이블을 바꿨다면 `docs/erd.md`와 Flyway 파일을 같은 PR에서 고쳤다
- [ ] 정책에 없는 상황을 발견했다면 임의로 정하지 않고 `policy` 이슈로 남겼다

**확인**
- [ ] 화면이 있는 기능은 화면에서 직접 한 번 동작시켜 봤다
- [ ] FR 체크리스트(구글 시트)의 상태를 바꿨다

성능 목표(NFR-PERF)는 이 기준에 넣지 않습니다. 기능이 모인 뒤 따로 측정합니다.

---

## 20. 계좌번호 암호화

POL-37, NFR-SEC-05를 코드로 옮길 때의 규칙입니다. (설계 재검토 E-06, S-12)

| 항목 | 규칙 |
|---|---|
| 방식 | AES-256-GCM (`AES/GCM/NoPadding`) |
| 저장 형식 | `[키 버전 1바이트][IV 12바이트][암호문 + 태그 16바이트]`를 `VARBINARY`에 그대로 |
| IV | **암호화할 때마다 `SecureRandom`으로 새로 만듭니다. 고정값이나 재사용은 금지입니다** |
| 키 | 버전별 환경변수 `ACCOUNT_ENCRYPTION_KEY_V1`, `_V2` … (32바이트, Base64) |
| 암호화 | 설정의 `active-key-version` 키로 |
| 복호화 | 저장된 첫 바이트(버전)를 보고 그 버전의 키로 |
| 코드 위치 | 암호화·복호화는 클래스 하나(`AccountNumberCipher`)에만. 다른 곳에서 `Cipher`를 직접 쓰지 않습니다 |
| 화면 | 가린 값(`account_number_masked`)만 보여주고, 원문은 지급 요청을 보낼 때만 복호화합니다 (POL-37) |
| AAD | 키 버전 바이트를 AAD로 넣습니다. 누가 첫 바이트를 바꾸면 복호화가 실패합니다 |
| 키 버전 범위 | 1~255 (첫 1바이트에 들어가야 함) |
| 실패 | `IllegalStateException`(500). 메시지에 계좌번호(원문·암호문)를 넣지 않고 키 버전만 넣습니다 |
| 계좌번호 값 | `AccountNumber`(숫자 10~16자리). `toString()`은 가린 값만 돌려줍니다. 원문은 `value()`로만 꺼냅니다 |

**IV를 재사용하면 안 되는 이유**
- 같은 계좌번호가 항상 같은 암호문이 되어, 풀지 않아도 "같은 계좌를 쓰는 판매자"를 알 수 있습니다.
- GCM은 같은 키로 같은 IV를 두 번 쓰면 위조를 막는 태그가 깨집니다.

**키 버전을 저장하는 이유**
키가 새어나갔다고 의심되면 새 키(v2)를 추가하고 `active-key-version`을 2로 바꿉니다.
새로 저장하는 값은 v2로 잠기고, 기존 값은 v1으로 계속 풀립니다. 서비스를 멈추지 않고 천천히 다시 잠글 수 있습니다.
다시 잠그는 절차는 P3에 따로 문서로 만듭니다. 암호문은 `seller_account`와 `settlement` 두 테이블에 있습니다.

**반드시 테스트하는 것**
1. 같은 계좌번호를 두 번 암호화하면 결과가 다르다 (IV가 매번 바뀜)
2. 암호문을 1바이트 바꾸면 복호화가 실패한다 (태그 확인)
3. v1로 잠근 값을 v2가 추가된 뒤에도 풀 수 있다
4. 복호화한 값이 원래 계좌번호와 같다
5. 맨 앞 키 버전 바이트를 바꾸면 복호화가 실패한다 (AAD)
6. 설정에 없는 키 버전의 암호문은 실패하고, 오류 메시지에 계좌번호가 없다

**키를 잃어버리면 복구할 수 없습니다.** JWT 키와 달리, 계좌 키가 없으면 저장된 계좌번호를 영원히 풀 수 없어서 지급을 할 수 없습니다.
배포 서버의 `.env`와 **다른 곳**(비밀번호 관리자 등)에 키를 따로 보관합니다. 키를 설정에서 지우지 않습니다 (그 키로 잠근 값이 남아 있는 동안).

---

## 변경 이력

| 버전 | 날짜 | 내용 |
|---|---|---|
| 0.1 | 2026-11-25 | 첫 작성 |
| 0.2 | 2026-11-26 | API URL에서 버전(`/v1`) 제거 |
| 0.3 | 2026-11-26 | 테스트 이름에 요구사항·정책 ID 붙이기, 반드시 테스트할 항목 2개 추가 |
| 0.4 | 2026-11-26 | 프론트 기술 조합 명시, 15장(의존성과 DB 변경) 추가 |
| 0.5 | 2026-11-26 | 16장(설정과 환경변수), 17장(배치), 18장(DB 이름과 SQL), 19장(완료 기준) 초안 추가 |
| 0.6 | 2026-11-26 | 16장 맨 앞에 "민감한 정보는 GitHub에 올리지 않는다" 절대 규칙, 올리면 안 되는 것 목록, `.gitignore`, 실수로 올렸을 때 대응 추가 |
| 0.7 | 2026-11-26 | 16장 부록(설정 파일·`.env` 예시) 추가. 배치 메타 테이블도 Flyway로 관리 (`initialize-schema: never`) |
| 0.8 | 2026-11-26 | 1장 패키지 이름을 Ticksy와 같게 변경 (`api`·`application`·`infra` → `controller`·`service`·`mapper`·`dto`, 필요 시 `client`·`batch`). `domain` 분리는 유지 |
| 0.9 | 2026-11-27 | 12장 브랜치 규칙: 코드 작성은 `dev` 기준, `main`·`dev` 직접 커밋 금지, 브랜치 종류와 이름(영어), 합치는 방식, GitHub 보호 규칙, `.gitattributes`, 처음 설정 순서 |
| 1.0 | 2026-11-28 | 14장: API는 상대 경로 `/api`로 부르고 개발 중에는 Vite 프록시 사용 (설계 재검토 S-07) |
| 1.1 | 2026-11-28 | 17장 배치 이름 확정: "대상 + 동작 + Job", 확정이 들어가면 `purchase`·`settlement`를 앞에 붙임 (설계 재검토 A-02) |
| 1.2 | 2026-11-28 | 10장: 직접 찍지 않아도 새는 경로 L-1~L-6. 코드 항목은 처음부터, 설정 항목은 프로필로 나눔. 로그를 옮길 때 키 가리기, 로그 확인 테스트 (설계 재검토 S-17) |
| 1.3 | 2026-11-28 | 20장 계좌번호 암호화(저장 형식, IV, 키 버전, 테스트) 추가, 키 환경변수를 버전별로 (설계 재검토 E-06, S-12) |
| 1.4 | 2026-11-28 | 3장 금액 계산에 넘침 검사(`*Exact`), 9장 입력값 범위 표 추가 (설계 재검토 S-08) |
| 1.5 | 2026-11-28 | 14장: 토큰 재발급은 탭 안에서 하나만 (설계 재검토 S-06) |
| 1.6 | 2026-11-28 | 16장 부록: 데모 계정 설정(`settle.demo`) 추가 (설계 재검토 S-10) |
| 1.7 | 2026-11-30 | 16장 부록: Toss 대사 조회 제한 시간 90초를 따로 둠 (Toss 테스트 확인 결과) |
| 1.8 | 2026-11-30 | 프로젝트 이름 확정: ttak. 패키지 `com.ttak`, 설정 키 `ttak.*`, DB `ttak`, DB 계정 `ttak_app` |
| 1.9 | 2026-11-30 | 16장: DB 접속 정보는 프로필 파일로(공통 파일에 두면 CI 테스트가 실패), `.env` 위치는 `backend/`, `.env.example` 키는 기능별로 추가 (뼈대 작업 중 발견) |
| 1.9.1 | 2026-11-30 | 16장 부록: `.env`는 `backend/` 안에, 기본 프로필은 `spring.profiles.default: local` (`.env`의 `SPRING_PROFILES_ACTIVE` 삭제) |
| 2.0 | 2026-11-30 | 16장 부록 테스트 설정: DB 자리 채우기 값과 `@ActiveProfiles("test")` 추가 (뼈대에서 테스트가 `.env`를 찾다 실패한 경험) |
| 2.0.1 | 2026-12-02 | 3장: 금액 계산은 `Money` 메서드로만, DTO 금액은 `long`, 나누기 메서드를 두지 않는 이유 (#5 묶음 1 검토) |
| 2.1 | 2026-12-03 | 3장·7장: DB 변환은 TypeHandler가 하고, NULL 허용 금액 컬럼은 CHECK와 생성 메서드로 막음. 8장: 로그용 `detail`(ID만), 에러 메시지에 정책 숫자 금지, 쓰는 상태 코드 목록 (#5 묶음 2-B·3 검토) |
| 2.2 | 2026-12-03 | 8장: 상태 목록에 405 추가, `detail`에 넣어도 되는 값(숫자 ID, 주문번호)과 안 되는 값 구체화 (#5 묶음 4 검토) |
| 2.3 | 2026-12-03 | 8장: Security 401·403도 GlobalExceptionHandler로 처리, 메서드 보안을 쓰지 않는 이유 (#5 묶음 5) |
| 2.4 | 2026-12-04 | 16장: 관리자 계정은 서버 시작 때 환경변수로 생성(없을 때만, 12자 이상, 로그에 아이디 없음, 비어 있으면 건너뜀) (#6 시작 전 결정) |
| 2.5 | 2026-12-07 | 11장: 통합 테스트는 `@IntegrationTest`로, 지역 변수에 `var` 쓰지 않음 (#6 6-2 검토) |
| 2.6 | 2026-12-07 | 9장: 도메인 객체를 응답에 쓰지 않는 보안 이유(비밀번호 해시 노출)와 확인 테스트 추가 (#6 6-3a 검토) |
| 2.7 | 2026-12-07 | 6장: 예외를 던지면서 변경을 남기려면 noRollbackFor, 그 테스트에는 @Transactional 금지. 16장 부록: Refresh Token 설정을 ttak.refresh-token으로 (JWT가 아니라서) (#6 6-4) |
| 2.8 | 2026-12-08 | 16장: 관리자 계정은 서버 시작 때 환경변수로 생성, 비밀번호 변경 절차(P1) (#6 6-5c) |
| 2.9 | 2026-12-08 | 20장: AAD, 키 버전 범위, 실패 처리, `AccountNumber` 값 객체, 키 별도 보관 (#7 7-2) |
| 3.0 | 2026-12-08 | 16장: 관리자 비밀번호는 `.env`가 기준, 다르면 시작할 때 맞춤 (작업 기록 외래 키로 "지우고 재시작" 불가) (#7 7-4) |
| 3.1 | 2026-12-08 | 9장: 판매자 API 권한 두 층(Security + 인터셉터), `/api/seller/**` 경로 규칙, `@CurrentSeller` (#7 7-5) |
| 3.2 | 2026-12-08 | 16장 환경변수 목록에 `IMAGE_STORAGE_DIR` (#8 8-2) |
| 3.3 | 2026-12-08 | 16장: 관리자 계정의 옛 문장 삭제(1번 규칙과 반대), 환경변수 표에 `IMAGE_STORAGE_DIR`(3.2에서 빠짐), 정책 숫자에 데모 설정, 부록 yml을 실제 설정에 맞춤(`crypto` → `account-encryption`, 테스트 설정의 `spring:` 중복). 18장: 기준 데이터(카테고리, 초기 수수료율)는 마이그레이션에 (#8 8-1, 8-3) |
| 3.4 | 2026-12-09 | 8장 `InvalidInputException`, 9장 입력값 범위에 장바구니 상품 종류 (#9 9-2) |
| 3.5 | 2026-12-10 | 11장: 외부 API는 인터페이스 + 통합 테스트용 가짜(`FakePgClient`), 진짜 클라이언트는 `MockRestServiceServer` (#9 9-4) |
| 3.6 | 2026-12-10 | 9장: 요청 DTO에 기본형을 쓰지 않음 (Jackson 3 `FAIL_ON_NULL_FOR_PRIMITIVES`, #9 9-7) |
| 3.7 | 2026-12-10 | 18장: NULL 가능 칸의 CHECK는 `IS NOT NULL`을 함께 씀 (#10 10-0) |
| 3.8 | 2026-12-11 | 11장: 시계를 움직이는 테스트는 `clock.reset` 먼저, 토큰은 요청마다 (#10 10-3) |
| 3.9 | 2026-12-11 | 1장·17장: 발송·배송 완료·구매 확정·자동 확정 배치는 `order` 패키지 (실제 구조에 맞춤). 17장: 배치 실패 격리 방식 결정 (ADR 0003) (#10 10-5) |
| 4.0 | 2026-12-11 | 11장: 동시성 테스트 도우미 `ConcurrentCalls` (#10 10-6) |
| 4.1 | 2026-12-14 | 17장: 정산 실패 원인은 예외 종류·에러 코드만, 배치 테스트는 `BatchRuns` (#11 11-0) |
| 4.2 | 2026-12-14 | 18장: CHECK의 NULL 규칙은 IN·=·<>·>에도 해당, 마이그레이션 PR에 점검표 (#11 11-0) |
| 4.3 | 2026-12-14 | 17장: 정산 확정 Job의 마지막 단계는 정합성 점검, 틀리면 FAILED (#11 11-4) |
| 4.4 | 2026-12-14 | 3장: 모의 은행은 `mock-bank/` 별도 앱 (#12 12-1) |
| 4.5 | 2026-12-14 | 16장: `ttak.bank.stale-request-after`, 모의 은행 포트 8090 (#12 12-2) |
| 4.6 | 2026-12-15 | 11장: 가짜 은행 `FakeBankClient`도 `reset()`. 17장: 지급 Job의 점검 단계 (#12 12-4) |
| 4.7 | 2026-12-15 | 17장 중복 방지: 유니크 위반 뒤 다시 읽기는 잠금 읽기 (#12 12-6) |
| 4.8 | 2026-12-15 | 16장: `docker compose`로 실행할 때 `.env`가 들어가는 경로 (#12 12-7) |
| 4.9 | 2026-12-17 | 16장 환경변수 `DEMO_RESET_ENABLED`, 18장 데모 데이터는 앱이 만듦 (ADR 0004, #13) |
| 5.0 | 2026-12-18 | 14장: 토큰은 메모리에만, 관리자 새로고침 결정(A, F-3 직전 C), returnTo 제한, 보호막 역할, 폴더, MUI 9 `sx`, 정확한 버전 (F-0) |
| 5.1 | 2026-12-18 | 14장 `any` 금지 세 겹(strict, oxlint, 타입 정보 린트), 서버 응답 zod 검사 (F-0 결정) |
| 5.2 | 2026-12-22 | 14장: 로그인 복원을 기다리지 않고 화면 그리기, `useApiQuery`, 목록 검색 조건은 URL에, 폴더 `components/`·`hooks/` (F-1-1) |
| 5.3 | 2026-12-23 | 14장: 로그인 뒤 하던 일 이어서 하기(주소 값을 먼저 지우고 한 번만, F-1-3) |
| 5.4 | 2026-12-23 | 14장: 결제 화면 규칙(서버 금액, 두 번 누름 useRef, 승인 요청 묶기·결과 모름 재시도, 제한 시간 30초), 화면 테스트(Testing Library + jsdom), 배송지 입력 규칙(받는 분 즉시 안내, 연락처 자동 하이픈, 주소는 우편번호 검색), 외부 스크립트 두 곳 (F-1-4) |
| 5.5 | 2026-12-25 | 14장: 주문 내역·구매 확정·결제 확인 화면 규칙(진행 상태는 서버 값, 확인 창 뒤 확정, 송장 복사, 결과 모름 결제는 "결제 확인" 버튼), 머리말은 휴대폰 폭에서 한 줄 (F-1-5) |
| 5.6 | 2026-12-25 | 14장: 판매자 신청 화면 규칙(머리말 "판매하기", 입력 규칙 한 곳, 은행 목록, 계좌번호 원문은 화면 상태에만) (F-2-1) |
| 5.7 | 2026-12-25 | 14장: 판매자 센터 탭, 상품 관리 규칙(등록은 새 화면·수정은 창, 이미지는 고르자마자 올림, 금액 자동 쉼표, 삭제만 확인 창) (F-2-2) |
| 5.8 | 2026-12-25 | 14장: 판매자 주문 관리 규칙(발송 대기부터, 발송은 창에서, 배송 완료는 확인 창, 정책 기간 숫자는 화면에 두지 않음) (F-2-3) |
| 5.9 | 2026-12-25 | 14장: 판매자 정산 화면 규칙(요약+내역 한 화면, 기간 빠른 선택+직접 날짜·끝 포함 표시, 금액은 서버 값 그대로, 항목은 표/카드), 머리말 절 제목 위치 바로잡기 (F-2-4) |