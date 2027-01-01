# API 명세

요구사항([requirements.md](requirements.md))과 ERD([erd.md](erd.md))를 바탕으로 만든 API 명세입니다.
엔드포인트마다 관련 요구사항(`FR-xxx`)을 적었습니다.

## 변경 이력

| 버전 | 날짜 | 내용 |
|---|---|---|
| 0.1 | 2026-11-26 | 공통 규칙, 전체 엔드포인트 목록, P1 상세 명세 |
| 0.2 | 2026-11-26 | URL에서 버전(`/v1`) 제거. 외부에 공개하는 API가 아니라 프론트와 함께 배포하므로 버전을 나눌 필요가 없음 |
| 0.3 | 2026-11-26 | URL에서 `/public` 제거. 공개 API는 메서드와 경로로 지정하고 `SecurityConfig` 한 곳에서 관리 |
| 0.4 | 2026-11-26 | 배송지 반영, 수수료율 등록 검증과 예약 요율 취소 API 추가 |
| 0.5 | 2026-11-28 | 결제 승인 처리 순서에 Toss 응답 없음 처리(POL-39)와 결제 실패 시 판매자별 주문 취소 추가, 모의 은행 조회의 "기록 없음" 응답 추가 |
| 0.6 | 2026-11-28 | 이미지 업로드 상세(4.5-1)와 검증 5가지(S-03), 상품 등록은 `imageId`로(E-04), 로그인 시도 제한(S-02), Toss 조회 결과 검증(S-01), 판매자 여부는 DB에서 확인(A-01), 배포 때 정할 것(S-04, S-07), 배치 이름 통일(A-02), 예시 값을 가짜 값으로 교체(A-06), 회원가입·아이디 중복 확인 P1 상세(4.1-1, 4.1-2), 반려 사유 저장 위치와 작업 기록 P1(E-05), 상품 이름 검색 규칙(A-03), 입력값 상한(S-08), Refresh Token 재사용 탐지(S-06), 데모 계정 제한(S-10) (설계 재검토 1차) | 
| 0.7 | 2026-12-03 | 1.4 상태 코드 표에 5장에서 이미 쓰던 429 추가 (#5 묶음 3 검토 중 발견) |
| 0.8 | 2026-12-03 | 없는 주소(`NOT_FOUND` 404), 지원하지 않는 메서드(`METHOD_NOT_ALLOWED` 405) 추가 (#5 묶음 4) |
| 0.9 | 2026-12-03 | 1.1: 공개 목록에 없는 경로는 기본으로 막음, 로그아웃은 로그인 필요 (#5 묶음 5) |
| 1.0 | 2026-12-07 | 4.1-1: 비밀번호는 ASCII만 (BCrypt 72바이트 제한), 4.1-2: 아이디 규칙에 안 맞으면 400 (#6 6-3b) |
| 1.1 | 2026-12-08 | 로그아웃은 로그인 없이 부를 수 있게 바꿈 (0.9 결정 뒤집음, Access Token이 만료된 뒤에도 로그아웃할 수 있게, #6 6-5a), 4.1 로그인 시도 제한·IP별 요청 수 제한 상세 (#6 6-5b), 4.2-1 내 정보(`/api/me`) 상세 추가, 3.1 카카오 로그인 P2로 (#6 6-7) |
| 1.2 | 2026-12-08 | 4.3: 하이픈·공백 제거, 사업자번호 형식 오류는 `INVALID_INPUT`으로 (`INVALID_BUSINESS_NUMBER` 삭제), 재신청 설명. 4.3-1 내 신청 상태 추가 (#7 7-3) |
| 1.3 | 2026-12-08 | 4.4-1 관리자 신청 목록 추가, 4.4 동시 처리·작업 기록 값·사유 규칙, 4.1 요청 수 제한에 판매자 신청 POST 추가 (#7 7-4). 5장에서 `INVALID_BUSINESS_NUMBER` 삭제(1.2에서 빠짐), 1.1 공개 API 표에 로그아웃 추가(1.1에서 빠짐), 4.1 예시 아이디를 `demobuyer`로 |
| 1.4 | 2026-12-08 | 4.3-2 판매자 정보 추가. `/api/seller/**`는 요청마다 DB에서 승인 여부 확인 (#7 7-5) |
| 1.5 | 2026-12-08 | 4.2-1 `/api/me`에 `isSeller`(승인된 판매자만 true), `sellerStatus` 추가. 4.1 로그인 응답에서 `isSeller` 제외 (판매자 여부는 `/api/me` 한 곳에서) (#7 7-6) |
| 1.6 | 2026-12-08 | 4.3 에러 표에 `TOO_MANY_REQUESTS`, 4.4-1 에러와 `appliedAt` 범위 (#7 문서 검토) |
| 1.7 | 2026-12-08 | 4.5-1 이미지 주소 형식, 내려줄 때 응답 헤더, 에러 표. 1.1 공개 API에 `/images/**`. 4.6 이미지 주소 예시. 6장 이미지 저장소 결정 (#8 8-2) |
| 1.8 | 2026-12-08 | 4.5 상품 등록: 이름 공백 제거, 금액 누락은 400, 저장과 이미지 연결 한 트랜잭션, 데모 상한은 삭제 안 된 상품 기준 (#8 8-3) |
| 1.9 | 2026-12-08 | 문서 정리: 4.4의 목록용 에러 줄을 4.4-1로 옮김(1.6에서 잘못 들어감), 4.4-1 `appliedAt` 범위, 4.5 에러 표 깨진 줄·중복 줄, 6장 이미지 저장소 중복 줄, 외부 공개 범위에 `/images` |
| 2.0 | 2026-12-08 | 4.5-2 내 상품 목록·수정·판매 중지·삭제 추가. 삭제한 상품 이미지는 404 (#8 8-4) |
| 2.1 | 2026-12-08 | 4.6 공개 조건에 판매자 `APPROVED` 추가, 없는 카테고리는 빈 목록, 에러 표. 4.6-1 상품 상세, 4.6-2 카테고리 목록 상세 (#8 8-5) |
| 2.2 | 2026-12-09 | 4.6-3 장바구니 상세 추가: 같은 상품은 수량 합산(99 초과 400), 종류 상한(설정값 100), 판매 중이 아닌 상품 담기는 404, 판매자별 배송비는 가장 큰 하나, 합계는 주문 가능한 상품만 (#9 9-2) |
| 2.3 | 2026-12-10 | 4.7 주문 생성: 요청에 `addressDetail`, 배송지 형식, 같은 항목 중복은 400, `orderNo`·`orderName` 형식, 검사 순서, 에러 표에 `SELF_PURCHASE_NOT_ALLOWED`, 판매자 미승인도 `PRODUCT_NOT_ON_SALE`, 장바구니는 승인 때 비움 (#9 9-3) |
| 2.4 | 2026-12-10 | 4.8 결제 승인: 다른 `paymentKey`는 409 `PAYMENT_KEY_MISMATCH`(5장에도 추가), "명확한 실패"의 범위, 승인 응답 불일치는 대기, 실패 코드 저장(응답은 고정 문구), 승인 저장 실패 시 다시 요청으로 회복, 승인 때 상품 상태 재확인 안 함, Toss 멱등키 (#9 9-5) |
| 2.5 | 2026-12-10 | 4.8-1 내 주문 목록, 4.8-2 주문 상세 추가. 결제된 주문만 보임(READY·FAILED 제외), 요율은 구매자에게 숨김 (#9 9-6) |
| 2.6 | 2026-12-10 | 4.15 수수료율 등록·이력: 5%p 비교는 직전 요율(예약 포함), 시작 시각 초 미만 자름, 작업 기록 같은 트랜잭션, 없는 카테고리 404, 이력 조회 상세 (#9 9-7) |
| 2.7 | 2026-12-10 | 4.9-1 판매자 주문 목록 추가. 결제된 주문만, `PAYMENT_PENDING` 조건은 400, 주문 상품·배송지를 목록에 함께, 배송지는 발송 전·발송 중에만 (#10 10-1) |
| 2.8 | 2026-12-10 | 4.9 발송 처리: 택배사 코드 목록, 송장번호 숫자 10~14자리, 같은 값 다시 요청은 200, 다른 값은 409, 동시 요청은 행 잠금 (#10 10-2) |
| 2.9 | 2026-12-11 | 4.10 배송 완료: 관리자 API 같은 절에, 판매자 24시간, 이미 배송 완료면 200(처음 값), 관리자 작업 기록, 에러 표에 404 (#10 10-3) |
| 3.0 | 2026-12-11 | 4.11 구매 확정: 이미 확정이면 200(처음 값), 주문 시점 요율·원 미만 버림·부가세, 무료배송이면 배송비 항목 없음 (#10 10-4) |
| 3.1 | 2026-12-14 | 4.12~4.14, 4.16 정산 조회: from·to는 정산 기간 시작일 기준·선택, 다음 지급일은 가장 이른 지급 대기, `totalFeeVatAmount` 추가, 관리자 상세의 계좌는 은행 코드·예금주만 (#11 11-3) |
| 3.2 | 2026-12-14 | 3.10 모의 은행: 요청 본문, 같은 키는 처음 결과, 점검 중은 기록 안 함, 잘못된 요청은 422 (#12 12-1) |
| 3.3 | 2026-12-15 | 3.9 `payoutJob` 인자·대상·실행 시각, 겹치면 건너뜀 (#12 12-4) |
| 3.4 | 2026-12-15 | 4.12 다음 지급일에 보내는 중(`IN_PROGRESS`) 포함. 4.16 지급 목록 조건·정렬, 지급 상세의 계좌(가린 번호)·시도 이력 칸 (#12 12-5) |
| 3.5 | 2026-12-15 | 3.10 같은 키 동시 요청도 기록 하나·같은 결과. 4.16 남은 옛 문장 정리 (#12 12-6) |
| 3.6 | 2026-12-23 | 4.7 배송지 규칙 강화 (F-1-4 결정): 받는 분은 한글·영문·공백 2~50자, 연락처는 국내 번호 형식(010·011·016~019·02·지역번호·070), 우편번호 첫 자리 0~6. 화면은 연락처 자동 하이픈, 주소·우편번호는 우편번호 검색으로만 채움 |
| 3.7 | 2026-12-24 | 4.8-1 목록에 진행 상태 `progress`(가장 뒤처진 판매자 주문 기준)와 `confirmableCount` 추가 (F-1-5 결정) |
| 3.8 | 2026-12-25 | 결과 모름 결제(READY + `paymentKey` 저장)를 내 주문 목록·상세에 보임, 진행 상태 `PAYMENT_CHECKING`. 4.8-3 결제 다시 확인 API 추가, 5장 `PAYMENT_NOT_CHECKABLE`. P1에는 결제 대사(P2)가 없어서 구매자가 스스로 확인하게 함 (FR-ORD-10, 2026-12-25 결정) |
| 3.9 | 2027-01-01 | 관리자 Refresh Token 추가 (F-0 결정 C, ADR 0005): 4.2-2 관리자 로그인 쿠키·재발급 `POST /api/auth/admin/refresh`·로그아웃 `POST /api/auth/admin/logout`. 쿠키 `admin_refresh_token`(`Path=/api/auth/admin`), 로그인부터 8시간이고 재발급해도 늘어나지 않음. 1.1 공개 목록, 1.2, 3.1 |

엔드포인트 목록은 P1~P3 전체를 정리했고, **상세 명세(요청·응답 예시)는 P1만** 썼습니다.
P2·P3 상세는 해당 기능을 만들 때 추가합니다.

---

## 1. 공통 규칙

> 이 문서의 이름, 연락처, 계좌번호, 사업자번호 예시는 모두 가짜 값입니다. (`conventions.md` 16장, 설계 재검토 A-06)

### 1.1 URL

| 대상 | URL 시작 | 필요한 권한 |
|---|---|---|
| 공개 (로그인 불필요) | 따로 구분하지 않음. 아래 "공개 API" 참고 | 없음 |
| 인증 | `/api/auth` | 없음. 모두 아래 "공개 API"에 있음 (로그아웃은 Access Token이 아니라 쿠키로 처리) |
| 회원 (구매자) | `/api` | 로그인한 회원 |
| 판매자 | `/api/seller` | 승인된 판매자 |
| 관리자 | `/api/admin` | 관리자 |

- 자원은 명사 복수형으로 쓰고, 동작은 HTTP 메서드로 표현합니다.
- 상태를 바꾸는 동작처럼 메서드만으로 표현하기 어려우면 하위 경로로 둡니다. (`POST /order-items/{id}/confirm`)
- URL에 다른 회원의 ID를 받지 않습니다. 판매자 API는 로그인한 회원의 판매자 정보만 다룹니다. (NFR-SEC-03)

**공개 API**

로그인 없이 호출할 수 있는 API는 URL로 구분하지 않고, 메서드와 경로로 지정합니다.

| 메서드 | 경로 |
|---|---|
| GET | `/api/products`, `/api/products/{productId}`, `/api/categories`, `/images/**` (상품 이미지) |
| POST | `/api/auth/login`, `/api/auth/refresh`, `/api/auth/logout`, `/api/auth/admin/login`, `/api/auth/admin/refresh`, `/api/auth/admin/logout`, `/api/auth/signup` |
| GET | `/api/auth/login-ids/{loginId}/exists` |

- 공개 API 목록은 `SecurityConfig` **한 곳에서만** 관리합니다. JWT 필터 같은 다른 곳에 제외 경로를 따로 두지 않습니다.
  (Bid&Buy에서 인증 제외 경로를 두 곳에서 관리하다가 로그인 직후 401이 났던 경험)
- 공개 API는 로그인 없이 호출되고, 나머지는 401이 나는지 확인하는 테스트를 둡니다.
- 이 목록에 없는 경로는 기본으로 막습니다 (로그인하지 않았으면 401). `/actuator/prometheus`처럼 실수로 노출될 수 있는 경로도 닫혀 있게 하기 위해서입니다.

### 1.2 인증

- 요청 헤더에 `Authorization: Bearer {accessToken}`을 붙입니다.
- Access Token 유효 시간은 30분, Refresh Token은 14일입니다. (NFR-SEC-02)
- 관리자 Refresh Token은 **로그인부터 8시간**이고, 재발급해도 늘어나지 않습니다 (4.2-2, ADR 0005).
- Refresh Token은 응답 본문이 아니라 `HttpOnly`, `Secure` 쿠키로 주고받습니다.
- **Access Token에는 `memberId`(또는 `adminId`)와 사용자 종류(`MEMBER`, `ADMIN`)만 넣습니다.** 판매자 여부는 넣지 않습니다. (A-01)
  - `/api/seller/**` 요청은 매번 DB에서 그 회원의 판매자 상태를 확인하고, `APPROVED`가 아니면 `SELLER_NOT_APPROVED`(403)입니다.
  - 이유: 토큰에 판매자 권한을 넣으면 승인 직후에는 토큰을 다시 받을 때까지 판매자 API를 못 쓰고, 판매 중지·탈퇴 후에도 토큰이 만료될 때까지(최대 30분) 판매자 API를 쓸 수 있습니다.
  - 판매자 조회는 회원 ID로 찾는 유니크 인덱스 조회 한 번이라 비용이 작습니다.
  - 화면은 `/api/me`의 `isSeller`, `sellerStatus`로 판매자 메뉴를 보여줄지 정합니다.
- `MEMBER` 토큰으로 `/api/admin/**`를, `ADMIN` 토큰으로 회원·판매자 API를 부르면 403입니다.

### 1.3 응답 형식

성공

```json
{
  "success": true,
  "data": { },
  "error": null
}
```

실패

```json
{
  "success": false,
  "data": null,
  "error": {
    "code": "SELLER_NOT_APPROVED",
    "message": "승인된 판매자만 이용할 수 있습니다",
    "fields": null
  }
}
```

입력값 검증 실패면 `fields`에 어떤 값이 왜 틀렸는지 담습니다.

```json
"fields": [
  { "field": "price", "reason": "0보다 커야 합니다" }
]
```

### 1.4 HTTP 상태 코드

| 코드 | 쓰는 경우 |
|---|---|
| 200 | 조회, 수정 성공 |
| 201 | 생성 성공 |
| 400 | 입력값이 형식에 맞지 않음 |
| 401 | 로그인하지 않았거나 토큰이 만료됨 |
| 403 | 로그인했지만 권한이 없음 |
| 404 | 대상이 없음, 또는 내 것이 아님 |
| 405 | 지원하지 않는 HTTP 메서드로 호출함 (개발 중 실수) |
| 409 | 현재 상태에서 할 수 없는 요청 (이미 확정된 정산을 다시 확정 등) |
| 429 | 요청이 너무 많아 잠시 막힘 (로그인 시도 제한, S-02) |
| 500 | 서버 내부 오류. 원인은 응답에 넣지 않고 로그에만 남김 |
| 502 | 외부 시스템(Toss, 모의 은행) 오류 |

다른 회원의 데이터를 요청하면 403이 아니라 **404**를 돌려줍니다. 403을 주면 그 ID의 데이터가 존재한다는 사실이 드러나기 때문입니다.

### 1.5 목록과 페이징

```
GET /api/seller/settlements?page=0&size=20&sort=periodStart,desc
```

| 파라미터 | 기본값 | 설명 |
|---|---|---|
| `page` | 0 | 0부터 시작 |
| `size` | 20 | 최대 100 |
| `sort` | API마다 다름 | `필드,방향`. 허용된 필드만 받음 (`conventions.md` 7장) |

```json
"data": {
  "content": [ ],
  "page": 0,
  "size": 20,
  "totalElements": 135,
  "totalPages": 7
}
```

### 1.6 금액과 시각

- 금액은 원 단위 정수입니다. (`"amount": 30000`)
- 요율은 1% = 100인 정수입니다. (`"feeRateBps": 1200`)
- 시각은 한국 시간 기준 ISO 8601 형식입니다. (`"2026-11-30T14:00:00"`)
- 날짜만 필요하면 `"2026-12-02"`처럼 씁니다.

---

## 2. 인증 흐름

### 2.1 카카오 로그인

```
1. 프론트: 카카오 로그인 버튼 → 브라우저를 /oauth2/authorization/kakao 로 이동
2. 백엔드(Spring Security): 카카오 로그인 화면으로 보냄
3. 카카오: 로그인 후 백엔드 콜백 주소로 돌려보냄 (/login/oauth2/code/kakao)
4. 백엔드: 카카오 회원 번호로 회원 조회, 없으면 가입 (FR-AUTH-01)
           Refresh Token을 쿠키로 심고, 프론트 /login/success 로 이동
5. 프론트: POST /api/auth/refresh 로 Access Token 발급받음
```

Access Token을 URL에 붙여 프론트로 넘기지 않습니다. URL은 브라우저 기록과 서버 로그에 남기 때문입니다.

로그인 요청 정보(`state`)는 1~3 단계 동안만 세션에 보관하고, 로그인이 끝나면 세션을 지웁니다. 로그인한 뒤의 인증은 세션이 아니라 Access Token으로 합니다. (ADR 0002)

> **배포 구조 확인 필요**: 프론트(Vercel)와 백엔드(Oracle Cloud)의 도메인이 다르면, 브라우저에 따라 Refresh Token 쿠키가 막힐 수 있습니다.
> Vercel에서 `/api/*` 요청을 백엔드로 전달(rewrite)해 같은 도메인처럼 쓰는 방법을 우선 검토하고, 걷는 뼈대 단계에서 확인한 뒤 ADR로 정합니다.
> **6-5 이후 필수**: Refresh Token 쿠키가 `SameSite=Lax`라서, 프론트와 백엔드가 다른 사이트면 재발급 요청에 쿠키가 붙지 않아 **모든 재발급이 401**이 됩니다. S-07은 두 선택지 모두 같은 사이트가 되는 방식이라 괜찮지만, 다른 도메인에 따로 배포하는 방식은 고르면 안 됩니다.

### 2.2 아이디·비밀번호 로그인

데모 계정과 일반 회원가입 회원이 씁니다. 응답으로 Access Token을 받고, Refresh Token은 쿠키로 받습니다.

---

## 3. 전체 엔드포인트 목록

### 3.1 인증 (AUTH)

| 메서드 | URL | 설명 | 요구사항 | 우선순위 |
|---|---|---|---|---|
| GET | `/oauth2/authorization/kakao` | 카카오 로그인 시작 (Spring Security) | FR-AUTH-01 | P2 |
| POST | `/api/auth/login` | 아이디·비밀번호 로그인 | FR-AUTH-06, 07 | P1 |
| POST | `/api/auth/refresh` | Access Token 재발급 | FR-AUTH-02 | P1 |
| POST | `/api/auth/logout` | 로그아웃 | FR-AUTH-03 | P1 |
| POST | `/api/auth/admin/login` | 관리자 로그인 | FR-AUTH-04 | P1 |
| POST | `/api/auth/admin/refresh` | 관리자 Access Token 재발급 | FR-AUTH-04 | P1 |
| POST | `/api/auth/admin/logout` | 관리자 로그아웃 | FR-AUTH-04 | P1 |
| POST | `/api/auth/signup` | 일반 회원가입 | FR-AUTH-06 | P1 |
| GET | `/api/auth/login-ids/{loginId}/exists` | 아이디 중복 확인 | FR-AUTH-06 | P1 |
| GET | `/api/me` | 내 정보 (판매자 여부 포함) | FR-AUTH-05 | P1 |

### 3.2 판매자 (SEL)

| 메서드 | URL | 설명 | 요구사항 | 우선순위 |
|---|---|---|---|---|
| POST | `/api/seller-applications` | 판매자 등록 신청 | FR-SEL-01, 02 | P1 |
| GET | `/api/seller-applications/me` | 내 신청 상태 | FR-SEL-01 | P1 |
| GET | `/api/seller/profile` | 판매자 정보 (계좌는 가린 값) | FR-SEL-02 | P1 |
| PUT | `/api/seller/account` | 정산 계좌 변경 | FR-SEL-04 | P2 |
| POST | `/api/seller/stop` | 판매 중지 | FR-SEL-05 | P3 |
| DELETE | `/api/seller` | 판매자 탈퇴 | FR-SEL-06 | P3 |

`POST /seller-applications`는 아직 판매자가 아닌 회원이 쓰기 때문에 `/seller` 아래에 두지 않습니다.

### 3.3 상품 (PRD)

| 메서드 | URL | 설명 | 요구사항 | 우선순위 |
|---|---|---|---|---|
| GET | `/api/products` | 상품 목록 (카테고리·이름 검색) | FR-PRD-03 | P1 |
| GET | `/api/products/{productId}` | 상품 상세 | FR-PRD-03 | P1 |
| GET | `/api/categories` | 카테고리 목록 | FR-PRD-01 | P1 |
| POST | `/api/seller/products` | 상품 등록 | FR-PRD-01 | P1 |
| GET | `/api/seller/products` | 내 상품 목록 | FR-PRD-02 | P1 |
| PUT | `/api/seller/products/{productId}` | 상품 수정 | FR-PRD-02 | P1 |
| PATCH | `/api/seller/products/{productId}/status` | 판매 중지·재개 | FR-PRD-02 | P1 |
| DELETE | `/api/seller/products/{productId}` | 상품 삭제 (상태만 `DELETED`). 데모 기본 상품은 `DEMO_PRODUCT_PROTECTED` | FR-PRD-05 | P1 |
| POST | `/api/seller/product-images` | 이미지 업로드 (`imageId` 반환) | FR-PRD-01 | P1 |
| PUT | `/api/seller/products/{productId}/images` | 이미지 여러 장과 순서 지정 | FR-PRD-06 | P2 |

### 3.4 장바구니, 주문, 결제 (ORD)

| 메서드 | URL | 설명 | 요구사항 | 우선순위 |
|---|---|---|---|---|
| GET | `/api/cart-items` | 장바구니 (판매자별로 묶음) | FR-ORD-01 | P1 |
| POST | `/api/cart-items` | 장바구니 담기 | FR-ORD-01 | P1 |
| PATCH | `/api/cart-items/{cartItemId}` | 수량 변경 | FR-ORD-01 | P1 |
| DELETE | `/api/cart-items/{cartItemId}` | 장바구니에서 빼기 | FR-ORD-01 | P1 |
| POST | `/api/orders` | 주문 생성 (결제 준비, `orderNo` 발급) | FR-ORD-02, 03, 04 | P1 |
| POST | `/api/payments/confirm` | 결제 승인 | FR-ORD-04, 05, 06, 07 | P1 |
| POST | `/api/payments/{paymentId}/recheck` | 결제 다시 확인 (결과 모름 결제, 4.8-3) | FR-ORD-10 | P1 |
| GET | `/api/orders` | 내 주문 목록 (결제된 주문 + 결과 모름 결제, 4.8-1) | FR-ORD-08 | P1 |
| GET | `/api/orders/{paymentId}` | 주문 상세 (판매자별 주문, 주문 상품, 4.8-2) | FR-ORD-08 | P1 |

### 3.5 배송 (DLV)

| 메서드 | URL | 설명 | 요구사항 | 우선순위 |
|---|---|---|---|---|
| GET | `/api/seller/orders` | 내 판매자별 주문 목록 (상태별, 결제된 주문만, 4.9-1) | FR-DLV-03 | P1 |
| POST | `/api/seller/orders/{sellerOrderId}/ship` | 발송 처리 | FR-DLV-01 | P1 |
| POST | `/api/seller/orders/{sellerOrderId}/deliver` | 배송 완료 처리 | FR-DLV-02 | P1 |
| POST | `/api/admin/seller-orders/{sellerOrderId}/deliver` | 배송 완료 처리 (관리자). `delivered_by_type = ADMIN`, 작업 기록 남김 (E-05) | FR-DLV-02 | P1 |

### 3.6 구매 확정과 환불 (CNF, RFD)

| 메서드 | URL | 설명 | 요구사항 | 우선순위 |
|---|---|---|---|---|
| POST | `/api/order-items/{orderItemId}/confirm` | 구매 확정 | FR-CNF-01, 05 | P1 |
| POST | `/api/order-items/{orderItemId}/refunds` | 환불 요청 | FR-RFD-01 | P2 |
| GET | `/api/seller/refunds` | 환불 요청 목록 | FR-RFD-02 | P2 |
| POST | `/api/seller/refunds/{refundId}/approve` | 환불 승인 | FR-RFD-02, 03 | P2 |
| POST | `/api/seller/refunds/{refundId}/reject` | 환불 거절 | FR-RFD-02 | P2 |
| POST | `/api/admin/order-items/{orderItemId}/refunds` | 관리자 환불 (구매 확정 후) | FR-RFD-04 | P2 |

자동 구매 확정(FR-CNF-02)은 배치라서 API가 없습니다.

### 3.7 판매자 정산 (STL)

| 메서드 | URL | 설명 | 요구사항 | 우선순위 |
|---|---|---|---|---|
| GET | `/api/seller/settlement-summary` | 정산 요약 (정산 예정 잔액, 미수금, 다음 지급일) | FR-STL-10 | P1 |
| GET | `/api/seller/settlements` | 정산 내역 (기간·상태 검색) | FR-STL-10 | P1 |
| GET | `/api/seller/settlements/{settlementId}` | 정산 상세 (정산 항목 목록) | FR-STL-10 | P1 |
| GET | `/api/seller/settlements/export` | 정산 내역 엑셀 다운로드 | FR-STL-11 | P2 |

### 3.8 관리자 (ADM, STL, PAY, REC)

| 메서드 | URL | 설명 | 요구사항 | 우선순위 |
|---|---|---|---|---|
| GET | `/api/admin/seller-applications` | 판매자 신청 목록 | FR-SEL-03 | P1 |
| POST | `/api/admin/seller-applications/{sellerId}/approve` | 판매자 승인 | FR-SEL-03 | P1 |
| POST | `/api/admin/seller-applications/{sellerId}/reject` | 판매자 반려 | FR-SEL-03 | P1 |
| GET | `/api/admin/sellers` | 판매자 목록 (미수금 포함) | FR-ADM-05 | P2 |
| POST | `/api/admin/sellers/{sellerId}/payout-hold` | 지급 보류 지정 | FR-ADM-02 | P2 |
| DELETE | `/api/admin/sellers/{sellerId}/payout-hold` | 지급 보류 해제 | FR-ADM-02 | P2 |
| GET | `/api/admin/fee-rates` | 수수료율 목록과 이력 | FR-ADM-01 | P1 |
| POST | `/api/admin/fee-rates` | 수수료율 등록 | FR-ADM-01 | P1 |
| DELETE | `/api/admin/fee-rates/{feeRateId}` | 시작 전 예약 요율 취소 (상태만 `CANCELED`) | FR-ADM-06 | P2 |
| GET | `/api/admin/settlements` | 정산 목록 | FR-STL-10 | P1 |
| GET | `/api/admin/settlements/{settlementId}` | 정산 상세 | FR-STL-10 | P1 |
| POST | `/api/admin/settlements/{settlementId}/adjustments` | 조정 항목 추가 | FR-STL-08 | P2 |
| GET | `/api/admin/settlements/export` | 정산 내역 엑셀 다운로드 | FR-STL-11 | P2 |
| POST | `/api/admin/batch-jobs/{jobName}/runs` | 배치 수동 실행 | FR-STL-12 | P2 |
| GET | `/api/admin/batch-jobs/runs` | 배치 실행 이력과 실패 판매자 | FR-STL-12 | P2 |
| GET | `/api/admin/payouts` | 지급 목록 | FR-PAY-01 | P1 |
| GET | `/api/admin/payouts/{payoutId}` | 지급 상세 (시도 이력) | FR-PAY-02, 03 | P1 |
| POST | `/api/admin/payouts/{payoutId}/retry` | 관리자 확인 대기 지급 재시도 | FR-PAY-04 | P2 |
| GET | `/api/admin/reconciliations` | 대사 결과 (불일치 목록) | FR-REC-03 | P2 |
| POST | `/api/admin/reconciliations/{resultId}/resolve` | 불일치 처리 | FR-REC-03 | P2 |
| GET | `/api/admin/holidays` | 공휴일 목록 | FR-ADM-03 | P3 |
| POST | `/api/admin/holidays` | 공휴일 등록 | FR-ADM-03 | P3 |
| GET | `/api/admin/audit-logs` | 관리자 작업 기록 | FR-ADM-04 | P2 |

### 3.9 배치 (API 없음)

배치 이름은 `conventions.md` 17장을 따릅니다. 서버에서 한 번 실행한 뒤에는 이름을 바꾸지 않습니다. (설계 재검토 A-02)
배치는 정해진 시각에 스케줄러가 실행하고, 관리자는 `POST /admin/batch-jobs/{jobName}/runs`로 수동 실행합니다.

| jobName | 설명 | 실행 시각 | 요구사항 |
|---|---|---|---|
| `purchaseAutoConfirmJob` | 자동 구매 확정 | 매일 00:10 | FR-CNF-02 |
| `settlementFirstConfirmJob` | 1차 확정. 인자 `periodStart` = 바로 앞 기간의 시작일 (주기의 시작일이 아니면 시작 안 함, #11 11-1) | 월 02:00 | FR-STL-01 |
| `settlementSecondConfirmJob` | 2차 확정 | 화 02:00 | FR-STL-04 |
| `payoutJob` | 지급. 인자 `payoutDate` = 오늘, `requestedAt` = 지금. `payout_date ≤ payoutDate`인 지급 대기·진행 중 지급을 처리하고, 그날 완료분을 점검 (#12 12-4). 앞 실행이 돌고 있으면 그 회차는 건너뜀 | 매일 10:00 ~ 16:30 30분마다 + 17:00 (POL-18) | FR-PAY-01 |
| `reconciliationJob` | 대사 | 매일 03:00 | FR-REC-01 |

수동 실행 요청 예시:

```json
POST /api/admin/batch-jobs/settlementFirstConfirmJob/runs
{ "periodStart": "2026-11-23T00:00:00", "reason": "월요일 02:00 서버 재배포로 실행 누락" }
```

### 3.10 모의 은행 (외부 시스템)

모의 은행은 정산 서버와 **별도 컨테이너**로 띄웁니다. 같은 저장소의 `mock-bank/` Spring Boot 앱이고, 받은 송금은 MySQL `mock_bank` 스키마에 기록합니다 (POL-19, #12 결정).
같은 애플리케이션 안에 두면, 응답 없음이나 점검 중 같은 외부 장애를 실제 네트워크 상황처럼 재현할 수 없기 때문입니다.

| 메서드 | URL | 설명 |
|---|---|---|
| POST | `/mock-bank/transfers` | 송금 요청. 헤더 `Idempotency-Key` 필수 |
| GET | `/mock-bank/transfers/{idempotencyKey}` | 송금 결과 조회 (POL-20의 응답 없음 후 조회). 기록이 없으면 `404` → 지급 시도는 명확한 실패로 처리 |

계좌번호 끝자리에 따른 응답은 POL-19를 따릅니다.

| 끝자리 | 응답 |
|---|---|
| `999` | 400, `{ "result": "FAILED", "code": "INVALID_ACCOUNT" }` |
| `888` | 응답하지 않음 (요청은 처리하고 성공으로 기록) |
| `777` | 503, `{ "result": "MAINTENANCE" }` |
| 그 외 | 200, `{ "result": "SUCCEEDED", "bankTransactionId": "..." }` |

`888`은 **요청은 성공으로 처리하고 응답만 보내지 않습니다.** "실제로는 송금됐는데 응답이 안 온" 상황을 만들어서,
조회 없이 재시도하면 중복 송금이 생기는지를 테스트할 수 있게 하기 위해서입니다.


송금 요청 본문 (#12 12-1)

```json
{ "bankCode": "004", "accountNumber": "110123456123", "accountHolder": "홍길동", "amount": 88000 }
```

- `888`: 성공으로 기록(커밋)한 뒤 응답을 `mock-bank.no-response-delay`(기본 30초, 정산 서버 응답 제한 10초보다 김)만큼 늦게 보냅니다.
- `777` 점검 중은 **기록하지 않습니다.** 은행이 받지 않은 요청이라, 같은 키로 조회하면 `404`입니다.
- 같은 `Idempotency-Key`가 다시 오면 처음 결과를 그대로 돌려줍니다 (본문이 달라도). 응답 지연은 처음 한 번만입니다.
  **동시에 여러 번 와도** 기록은 하나이고 모두 같은 결과를 받습니다 (#12 12-6)
- 잘못된 요청(헤더 없음, 금액 0 이하, 빈 칸)은 `422 { "result": "INVALID_REQUEST", "code": "예외 이름" }`. `400`은 송금 실패(`INVALID_ACCOUNT`)로만 씁니다.
- 결과 조회 `GET`은 기록된 결과에 따라 `200`(성공) 또는 `400`(실패), 기록이 없으면 `404 { "result": "NOT_FOUND" }`.
- 계좌번호 전체는 저장하지 않고 끝 세 자리만 남깁니다 (`****123`).

---

## 4. P1 상세 명세

### 4.1 아이디·비밀번호 로그인

`POST /api/auth/login` · 권한 없음 · FR-AUTH-06, 07

요청

```json
{
  "loginId": "demobuyer",
  "password": "Demo1234!"
}
```

응답 `200`

```json
{
  "success": true,
  "data": {
    "accessToken": "eyJhbGciOi...",
    "expiresIn": 1800,
    "member": { "memberId": 1, "nickname": "데모구매자" }
  },
  "error": null
}
```

응답 헤더에 Refresh Token 쿠키가 함께 옵니다.

```
Set-Cookie: refresh_token=...; HttpOnly; Secure; SameSite=Lax; Path=/api/auth; Max-Age=1209600
```

- 판매자 여부는 로그인 응답에 넣지 않습니다. 화면은 로그인 직후 `GET /api/me`로 받습니다 (4.2-1). 판매자 여부를 한 곳에서만 주어 값이 어긋나지 않게 하기 위해서입니다.
- 쿠키의 `Secure`는 배포 서버에서만 붙습니다. 로컬은 http라 `application-local.yml`에서 끕니다 (`ttak.refresh-token.cookie-secure`).

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_CREDENTIALS` | 401 | 아이디가 없거나 비밀번호가 틀림 (어느 쪽인지 알려주지 않음) |
| `MEMBER_WITHDRAWN` | 401 | 탈퇴한 회원 |
| `TOO_MANY_LOGIN_ATTEMPTS` | 429 | 같은 아이디·같은 IP에서 5번 연속 실패 → 15분간 막힘 (S-02) |
| `TOO_MANY_REQUESTS` | 429 | 같은 IP에서 인증 API를 1분에 20번 넘게 호출 (S-02) |

**아이디가 드러나지 않게**: 없는 아이디도 가짜 해시로 비밀번호 비교를 해서, 응답 내용뿐 아니라 **응답 시간**도 같게 합니다. 탈퇴 사실(`MEMBER_WITHDRAWN`)은 비밀번호가 맞을 때만 알려줍니다.

**로그인 시도 제한** (S-02, 회원·관리자 로그인 모두)
- **아이디 + IP 조합**으로 실패를 셉니다. 아이디만으로 세면, 비밀번호가 공개된 데모 계정을 누구나 5번 틀려서 잠글 수 있기 때문입니다.
- 없는 아이디도 똑같이 세고 똑같이 응답합니다. 응답이 다르면 "이 아이디는 있다"는 사실이 드러납니다.
- 성공하면 그 조합의 실패 횟수를 지웁니다.
- 실패 기록은 서버 메모리에 둡니다 (서버 1대). 재시작하면 지워지는 것은 받아들입니다.
- IP는 Caddy가 붙여준 `X-Forwarded-For`의 값만 믿습니다. 요청자가 직접 넣은 값을 믿으면 IP를 바꿔가며 제한을 피할 수 있습니다.
- **IP별 요청 수 제한의 대상**: `/api/auth/**` 전부(로그인, 회원가입, 아이디 확인, 재발급, 로그아웃, 관리자 로그인)와 카카오 로그인 시작(`/oauth2/authorization/**`). 모두 한 통에서 셉니다.
- 판매자 신청 `POST /api/seller-applications`도 같은 통에서 셉니다 (사업자번호 선점 반복 방지, 7-3). 내 신청 상태 조회(GET)는 제한하지 않습니다.
- 막히면 응답 헤더 `Retry-After`에 몇 초 뒤 다시 시도하면 되는지 담습니다.
- IP는 `server.forward-headers-strategy: native`로 Tomcat이 판단합니다. 사설 IP(Docker 안의 Caddy)에서 온 `X-Forwarded-For`만 믿습니다.

### 4.1-1 회원가입

`POST /api/auth/signup` · 권한 없음 · FR-AUTH-06

요청

```json
{
  "loginId": "testuser01",
  "password": "Test1234!",
  "nickname": "테스트회원"
}
```

| 필드 | 규칙 |
|---|---|
| `loginId` | 영문 소문자·숫자 4~20자 |
| `password` | 8자 이상 64자 이하, 영문·숫자·특수문자를 모두 포함. 키보드의 영문 자판 글자(ASCII)만 쓸 수 있고 공백은 안 됨 (BCrypt는 앞 72바이트만 쓰기 때문) |
| `nickname` | 2~20자 |

응답 `201`, `data`에 `{ "memberId": 2 }`. 가입한 뒤 로그인은 4.1로 따로 합니다.

- 비밀번호는 BCrypt로 저장하고 로그에 남기지 않습니다. (NFR-SEC-04, 08)
- 중복 확인(4.1-2)을 통과한 뒤 다른 사람이 먼저 같은 아이디로 가입할 수 있습니다. 마지막 방어선은 `login_id` 유니크 제약이고, 그때도 `LOGIN_ID_DUPLICATED`로 응답합니다.

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_INPUT` | 400 | 규칙 위반 (`fields`에 필드와 이유. 입력값은 담지 않음) |
| `LOGIN_ID_DUPLICATED` | 409 | 이미 쓰는 아이디 |

### 4.1-2 아이디 중복 확인

`GET /api/auth/login-ids/{loginId}/exists` · 권한 없음 · FR-AUTH-06

응답 `200`, `data`에 `{ "exists": true }`.

아이디가 4.1-1 규칙에 맞지 않으면 400 `INVALID_INPUT`입니다. "없음"으로 답하면 화면이 가입할 수 없는 아이디를 "사용 가능"으로 보여주기 때문입니다.

이 API는 "이 아이디가 있다"는 사실을 알려주므로, 아이디 목록을 알아내는 데 쓰일 수 있습니다. 가입 화면에 꼭 필요한 기능이라 두되, 인증 API 요청 수 제한(IP별 1분 20회, S-02)을 똑같이 적용합니다.

### 4.2 Access Token 재발급

`POST /api/auth/refresh` · 권한 없음 (Refresh Token 쿠키 필요) · FR-AUTH-02

요청 본문 없음. 응답은 4.1과 같은 형식입니다.
재발급할 때 Refresh Token도 새로 발급하고, 이전 Refresh Token은 무효화합니다. 탈취된 토큰이 오래 쓰이지 않게 하기 위해서입니다.
새 토큰은 이전 토큰의 로그인 묶음(`family_id`)을 물려받습니다.

**재사용 탐지** (설계 재검토 S-06)

| 받은 토큰 | 처리 |
|---|---|
| 정상 (만료 전, 무효화 안 됨) | 새 토큰 발급, 이전 토큰에 `replaced_at` 기록 |
| 이미 새 토큰으로 바뀐 지 **10초 이내** | 401만. 묶음은 그대로 (여러 탭의 동시 재발급) |
| 이미 새 토큰으로 바뀐 지 **10초 초과** | **같은 묶음의 토큰을 모두 무효화**, `WARN` 로그(회원 ID, 묶음 ID만. 토큰 값은 남기지 않음), 401 |
| 만료됐거나 로그아웃으로 무효화됨 | 401 |

프론트는 한 탭 안에서 재발급 요청을 동시에 하나만 보냅니다. 여러 요청이 동시에 401을 받아도 재발급은 한 번만 하고, 나머지는 그 결과를 기다립니다.

**다른 탭과 겹친 경우**: 여러 탭은 같은 Refresh Token 쿠키를 씁니다. 다른 탭이 먼저 재발급하면, 이 탭의 재발급은 "방금 교체된 토큰"이라 401을 받지만
브라우저 쿠키는 이미 새 토큰으로 바뀌어 있습니다. 그래서 프론트는 재발급이 401이면 **0.5초 뒤 한 번만** 다시 재발급하고, 그래도 401이면 로그인 화면으로 보냅니다.
한 번만 다시 시도하는 이유: 진짜 만료나 도난 탐지일 때 무한히 반복하지 않기 위해서입니다.

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `REFRESH_TOKEN_INVALID` | 401 | 쿠키가 없거나, 만료됐거나, 무효화된 토큰 |

### 4.2-1 내 정보

`GET /api/me` · 회원 · FR-AUTH-05

응답 `200`

```json
{
  "success": true,
  "data": {
    "memberId": 1,
    "loginId": "demobuyer",
    "nickname": "데모구매자",
    "isSeller": false,
    "sellerStatus": "PENDING"
  },
  "error": null
}
```

| 필드 | 설명 |
|---|---|
| `loginId` | 아이디로 가입한 회원의 아이디. 카카오로 가입한 회원(P2)은 `null` |
| `isSeller` | **승인된 판매자일 때만 `true`.** `/api/seller/**`를 쓸 수 있는 조건과 같습니다 |
| `sellerStatus` | 판매자 상태(`PENDING`, `APPROVED`, `REJECTED`...). 신청한 적 없으면 `null` |

- 화면은 `isSeller`로 판매자 메뉴를, `sellerStatus`로 "판매자 신청 / 승인 대기 / 다시 신청" 안내를 정합니다.
- 판매자 API가 `SELLER_NOT_APPROVED`(403)를 주면 상태가 바뀐 것이니 이 API를 다시 부릅니다.

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `UNAUTHORIZED` | 401 | 토큰이 없거나 만료됨, 또는 토큰의 회원이 없음 |
| `MEMBER_WITHDRAWN` | 401 | 탈퇴한 회원 |
| `FORBIDDEN` | 403 | 관리자 토큰 |

### 4.2-2 관리자 로그인·재발급·로그아웃

`POST /api/auth/admin/login` · `POST /api/auth/admin/refresh` · `POST /api/auth/admin/logout` · 권한 없음 · FR-AUTH-04 (F-0 결정 C, ADR 0005)

**로그인** 요청은 4.1과 같은 형식(`loginId`, `password`)이고, 잠금·같은 응답·같은 시간 규칙도 4.1과 같습니다.

응답 `200`

```json
{
  "success": true,
  "data": {
    "accessToken": "eyJhbGciOi...",
    "expiresIn": 1800,
    "admin": { "adminId": 1, "name": "관리자" }
  },
  "error": null
}
```

응답 헤더에 **관리자 Refresh Token 쿠키**가 함께 옵니다. 회원 쿠키와 이름·경로가 다릅니다.

```
Set-Cookie: admin_refresh_token=...; HttpOnly; Secure; SameSite=Lax; Path=/api/auth/admin; Max-Age=28800
```

- `Path=/api/auth/admin`: 관리자 인증 API에만 실려 갑니다. 회원 재발급(`/api/auth/refresh`)에는 붙지 않습니다.
- 한 브라우저에 회원 쿠키(`refresh_token`)와 관리자 쿠키가 같이 있어도 서로 덮어쓰지 않습니다.
- `Secure`는 회원과 같은 설정(`ttak.refresh-token.cookie-secure`)을 따릅니다.

**재발급** (`/admin/refresh`): 요청 본문 없음. 응답 본문은 로그인과 같고, 새 관리자 쿠키가 옵니다.

- **로그인부터 8시간**(`ttak.admin-refresh-token.ttl`)이 지나면 재발급할 수 없습니다. 재발급한 새 토큰은 **이전 토큰의 만료 시각을 그대로 물려받아** 늘어나지 않습니다. 그래서 쿠키의 `Max-Age`는 만료까지 **남은 시간**입니다 (예: 3시간 뒤 재발급 → `Max-Age=18000`).
- 재사용 탐지(10초), 다른 탭과 겹친 경우의 0.5초 뒤 한 번 더 시도는 4.2와 같습니다. 도난이 의심되면 `WARN` 로그(관리자 ID, 묶음 ID만)를 남깁니다.
- 회원 쿠키로는 관리자 재발급이 안 되고, 관리자 토큰으로는 회원 재발급이 안 됩니다 (토큰을 다른 테이블에 저장).

**로그아웃** (`/admin/logout`): 받은 토큰의 로그인 묶음을 모두 무효화하고, `Max-Age=0`으로 관리자 쿠키를 지웁니다. 회원 쿠키는 건드리지 않습니다.
쿠키가 없거나 이미 무효여도 `200`입니다 (4.1 로그아웃과 같음). Access Token이 없어도 부를 수 있습니다.

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_CREDENTIALS` | 401 | 로그인: 아이디가 없거나 비밀번호가 틀림 |
| `TOO_MANY_LOGIN_ATTEMPTS` | 429 | 로그인: 같은 아이디·같은 IP에서 5번 연속 실패 (키 앞에 `admin:`을 붙여 회원과 따로 셈) |
| `REFRESH_TOKEN_INVALID` | 401 | 재발급: 쿠키가 없거나, 만료(로그인부터 8시간)됐거나, 무효화된 토큰 |

### 4.3 판매자 등록 신청

`POST /api/seller-applications` · 로그인한 회원 · FR-SEL-01, 02

요청

```json
{
  "businessNumber": "0000000000",
  "businessName": "테스트공방",
  "account": {
    "bankCode": "004",
    "accountNumber": "0000000000123",
    "accountHolder": "홍길동"
  }
}
```

- 사업자번호와 계좌번호의 하이픈·공백은 지우고 받습니다. `123-45-67890`도 됩니다.
- 형식이 틀리면 `INVALID_INPUT`(400)이고, `fields`에 칸 이름이 나옵니다. 계좌 칸은 `account.accountNumber`처럼 나옵니다.
- 반려(`REJECTED`)된 경우에만 다시 신청할 수 있습니다. 같은 판매자 행이 승인 대기로 돌아가고, 반려 사유는 지워지고, 이전 계좌는 이력으로 남습니다 (FR-SEL-08, T-73).

응답 `201`

```json
{
  "success": true,
  "data": {
    "sellerId": 10,
    "status": "PENDING",
    "accountNumberMasked": "000-***-***123"
  },
  "error": null
}
```

계좌번호는 요청으로만 받고, 응답에는 가린 값만 돌려줍니다. (POL-37)

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_INPUT` | 400 | 사업자번호가 숫자 10자리가 아님, 계좌번호가 숫자 10~16자리가 아님, 은행 코드가 숫자 3자리가 아님, 상호 100자·예금주 50자 초과 |
| `SELLER_ALREADY_APPLIED` | 409 | 승인 대기·승인·판매 중지·탈퇴 상태 (반려만 다시 신청 가능) |
| `BUSINESS_NUMBER_DUPLICATED` | 409 | 승인 대기 중이거나 승인된 다른 판매자가 쓰는 사업자번호. 반려·탈퇴된 판매자의 번호는 다시 쓸 수 있음 (E-02) |
| `TOO_MANY_REQUESTS` | 429 | 같은 IP에서 인증 API와 합쳐 1분에 20번 넘게 요청 (4.1, 사업자번호 선점 반복 방지) |

### 4.3-1 내 판매자 신청 상태

`GET /api/seller-applications/me` · 로그인한 회원 · FR-SEL-01, 03

응답 `200`

```json
{
  "success": true,
  "data": {
    "sellerId": 10,
    "status": "REJECTED",
    "businessNumber": "0000000000",
    "businessName": "테스트공방",
    "bankCode": "004",
    "accountNumberMasked": "000-***-***123",
    "accountHolder": "홍길동",
    "rejectReason": "사업자번호와 상호가 일치하지 않음"
  },
  "error": null
}
```

- `rejectReason`은 반려일 때만 있고, 나머지 상태에서는 `null`입니다.
- 화면은 반려된 경우 이 값으로 재신청 양식을 미리 채웁니다. 계좌번호는 가린 값이라 다시 입력해야 합니다.

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `SELLER_NOT_FOUND` | 404 | 신청한 적이 없음 |

### 4.3-2 판매자 정보

`GET /api/seller/profile` · 승인된 판매자 · FR-SEL-02

응답 `200`

```json
"data": {
  "sellerId": 10, "status": "APPROVED",
  "businessNumber": "0000000000", "businessName": "테스트공방",
  "approvedAt": "2026-12-08T10:00:00",
  "bankCode": "004", "accountNumberMasked": "000-***-***123", "accountHolder": "홍길동"
}
```

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `SELLER_NOT_APPROVED` | 403 | 판매자 신청을 하지 않았거나, 승인 대기·반려·판매 중지·탈퇴 (모든 `/api/seller/**` 공통) |

### 4.4 관리자: 판매자 승인

`POST /api/admin/seller-applications/{sellerId}/approve` · 관리자 · FR-SEL-03

요청 본문 없음. 응답 `200`, `data`에 `{ "sellerId": 10, "status": "APPROVED" }`.
관리자 작업 기록을 같은 트랜잭션에서 남깁니다. (POL-36, P1부터)
승인·반려한 관리자와 시각은 `seller.reviewed_by`, `reviewed_at`에도 저장합니다.

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `SELLER_NOT_FOUND` | 404 | |
| `SELLER_NOT_PENDING` | 409 | 승인 대기 상태가 아님 |

반려(`POST .../reject`)는 요청 본문에 사유가 반드시 있어야 합니다. `{ "reason": "사업자번호와 상호가 일치하지 않음" }`
사유는 `seller.reject_reason`에 저장하고, 신청자는 `GET /api/seller-applications/me`의 `rejectReason`으로 봅니다. 사유가 비어 있거나 공백만 있으면 400입니다. 500자까지이고, 앞뒤 공백은 지웁니다. 반려된 신청자는 `POST /api/seller-applications`로 다시 신청할 수 있습니다. (FR-SEL-08)

두 관리자가 동시에 승인·반려하면 먼저 처리된 하나만 성공하고, 나머지는 `SELLER_NOT_PENDING`(409)입니다. 작업 기록도 성공한 하나만 남습니다.
작업 기록의 변경 전·후 값에는 상태(`{"status": ...}`)만 담습니다. 계좌 정보는 담지 않습니다.

### 4.4-1 관리자: 판매자 신청 목록

`GET /api/admin/seller-applications?status=PENDING&page=0&size=20` · 관리자 · FR-SEL-03

- `status` 기본값은 `PENDING`. 신청(재신청 포함) 시각이 오래된 것부터 (먼저 신청한 사람을 먼저 처리).
- 계좌번호는 관리자에게도 가린 값만 보여줍니다 (POL-37).
- `appliedAt`은 신청(재신청 포함) 시각입니다. `PENDING`, `REJECTED` 목록에서만 정확합니다. 승인된 판매자 목록은 P2의 `GET /api/admin/sellers`로 따로 만듭니다 (7-4 약점 3).

```json
"data": {
  "content": [
    {
      "sellerId": 10, "memberId": 1, "status": "PENDING",
      "businessNumber": "0000000000", "businessName": "테스트공방",
      "bankCode": "004", "accountNumberMasked": "000-***-***123", "accountHolder": "홍길동",
      "rejectReason": null, "appliedAt": "2026-12-08T10:00:00"
    }
  ],
  "page": 0, "size": 20, "totalElements": 1, "totalPages": 1
}
```

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_INPUT` | 400 | `size`가 1~100 밖, `page`가 음수, `status`가 없는 상태 값 |

### 4.5 상품 등록

`POST /api/seller/products` · 승인된 판매자 · FR-PRD-01

이미지는 먼저 `POST /api/seller/product-images`로 올려서 `imageId`를 받은 뒤, 그 값을 넣어 상품을 등록합니다. (4.5-1)
`imageId`는 **내가 올렸고 아직 어떤 상품에도 쓰지 않은 이미지**여야 합니다. (ERD `product_image`, E-04)

요청

```json
{
  "name": "수제 가죽 지갑",
  "categoryId": 1,
  "price": 30000,
  "shippingFee": 3000,
  "mainImageId": 42
}
```

- 상품명은 앞뒤 공백을 지우고 받습니다. 1~100자.
- `price`, `shippingFee`를 보내지 않으면 0원이 아니라 400입니다 (무료 배송은 `0`을 직접 보냄).
- 상품 저장과 이미지 연결은 한 트랜잭션입니다. 이미지가 잘못됐으면 상품도 저장되지 않습니다.
- 이미지를 붙일 상품이 내 상품인지는 DB의 복합 외래 키도 한 번 더 막습니다 (ERD 1.1).

응답 `201`, `data`에 `{ "productId": 100 }`

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_INPUT` | 400 | 가격이 100원~1억 원 밖, 배송비가 0~10만 원 밖, 이름이 비어 있거나 100자 초과, 금액을 보내지 않음 (`conventions.md` 9장 입력값 범위) |
| `SELLER_NOT_APPROVED` | 403 | 승인되지 않은 판매자 |
| `CATEGORY_NOT_FOUND` | 404 | |
| `IMAGE_NOT_FOUND` | 404 | 없거나, 내가 올린 이미지가 아니거나, 이미 다른 상품에 쓴 이미지 (세 경우를 구분하지 않음) |
| `DEMO_PRODUCT_LIMIT` | 409 | 데모 판매자(설정 `ttak.demo.login-ids`)의 삭제되지 않은 상품이 20개 (S-10) |

### 4.5-1 상품 이미지 업로드

`POST /api/seller/product-images` · 승인된 판매자 · FR-PRD-01

요청: `multipart/form-data`, 필드 이름 `file`

**검증** (S-03)

| # | 검사 | 실패 시 |
|---|---|---|
| 1 | 파일 크기 5MB 이하 (Spring `max-file-size`에서도 막음) | `IMAGE_TOO_LARGE` 400 |
| 2 | **파일 앞부분(매직 바이트)** 으로 형식 확인. JPEG, PNG, WebP만 허용. 확장자와 요청의 `Content-Type`은 믿지 않음 | `IMAGE_TYPE_NOT_ALLOWED` 400 |
| 3 | **SVG, GIF, HTML은 금지.** SVG는 안에 스크립트를 넣을 수 있음 | `IMAGE_TYPE_NOT_ALLOWED` 400 |
| 4 | 저장 경로와 파일 이름은 **서버가 만든 무작위 값** (`products/2026/11/{UUID}.jpg`). 사용자가 보낸 파일 이름은 쓰지 않음 (`../` 경로 조작 방지) | - |
| 5 | 이미지를 내려줄 때 `Content-Type`을 저장된 형식으로 고정하고 `X-Content-Type-Options: nosniff`를 붙임. 브라우저가 이미지를 HTML로 해석하지 않게 | - |

응답 `201`

```json
{
  "success": true,
  "data": { "imageId": 42, "imageUrl": "/images/products/2026/12/0b6f0c2e-5d1a-4c1e-9a7b-3f2d1e0c9b8a.jpg" },
  "error": null
}
```

- `imageUrl`은 `/images/products/{연}/{월}/{UUID}.{jpg|png|webp}` 형식의 상대 주소입니다. 프론트와 백엔드가 같은 사이트라 그대로 씁니다 (2.1, S-07).
- 확장자는 사용자가 보낸 파일 이름이 아니라 **파일 앞부분으로 판단한 형식**에서 정합니다.
- 이미지는 로그인 없이 볼 수 있습니다 (`GET /images/**`). 주소 모양이 다르거나 DB에 없는 이미지는 404입니다.
- 응답 헤더: `Content-Type`은 저장된 형식으로 고정, `X-Content-Type-Options: nosniff`, `Content-Security-Policy: default-src 'none'`, 1년 캐시(`immutable`).
- 저장 위치는 서버 디스크입니다 (8-2). 배포 서버는 Docker 볼륨에 두고 백업에 포함합니다 (#13).
- 이미지는 로그인 없이 볼 수 있습니다 (`GET /images/**`). 주소 모양이 다르거나, DB에 없거나, **삭제한 상품의 이미지**는 404입니다 (8-4).

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `IMAGE_TOO_LARGE` | 400 | 5MB 초과 |
| `IMAGE_TYPE_NOT_ALLOWED` | 400 | 파일 앞부분이 JPEG·PNG·WebP가 아님 (SVG, GIF, HTML, 빈 파일 포함) |
| `INVALID_INPUT` | 400 | `file` 칸이 없음, multipart 요청이 아님 |
| `SELLER_NOT_APPROVED` | 403 | 승인된 판매자가 아님 |

### 4.5-2 내 상품 관리

`GET /api/seller/products?status=&page=0&size=20` · 승인된 판매자 · FR-PRD-02

- 내 상품만, **삭제한 상품은 빼고**, 최신순입니다. `status`는 `ON_SALE` 또는 `STOPPED` (없으면 둘 다). `DELETED`는 400입니다.

```json
"content": [
  {
    "productId": 100, "name": "수제 가죽 지갑", "categoryId": 1, "categoryName": "의류",
    "price": 30000, "shippingFee": 3000, "status": "ON_SALE",
    "mainImageUrl": "/images/products/2026/12/7f3c2a1b-8e4d-4f6a-b2c9-1d0e3f5a7b6c.jpg",
    "createdAt": "2026-12-08T10:00:00"
  }
]
```

`PUT /api/seller/products/{productId}` · 수정 · FR-PRD-02
- 요청: `{ "name", "categoryId", "price", "shippingFee" }`. 규칙은 4.5와 같습니다. PUT이라 모든 값을 보냅니다.
- 이미지는 바꾸지 않습니다 (여러 장·교체는 P2, FR-PRD-06). 상태도 바꾸지 않습니다.
- 이미 들어간 주문은 주문 시점의 가격·요율을 저장해서 바뀌지 않습니다 (POL-05).

`PATCH /api/seller/products/{productId}/status` · 판매 중지·재개 · FR-PRD-02
- 요청: `{ "status": "STOPPED" }` 또는 `{ "status": "ON_SALE" }`. 그 밖의 값(삭제 포함)은 400.
- 같은 상태로 다시 보내도 200입니다. 삭제된 상품은 되살릴 수 없습니다(404).

`DELETE /api/seller/products/{productId}` · 삭제 · FR-PRD-05
- 상태만 `DELETED`로 바꾸고 삭제 시각을 기록합니다. 목록·상세·이미지(`/images/...`)에서 바로 안 보입니다. 주문 내역에는 남습니다.

응답(수정·상태 변경·삭제 공통) `200`, `data`에 `{ "productId": 100, "status": "STOPPED" }`

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_INPUT` | 400 | 입력값 규칙 위반, 허용하지 않는 `status` |
| `PRODUCT_NOT_FOUND` | 404 | 없거나, **남의 상품**이거나, 삭제된 상품 (구분하지 않음, 1.4) |
| `CATEGORY_NOT_FOUND` | 404 | 수정할 때 없는 카테고리 |
| `DEMO_PRODUCT_PROTECTED` | 409 | 데모 판매자의 기본 상품(설정 `ttak.demo.protected-product-ids`)을 삭제·판매 중지 (S-10) |

### 4.6 상품 목록

`GET /api/products?categoryId=1&keyword=지갑&page=0&size=20` · 권한 없음 · FR-PRD-03

응답 `200`

```json
{
  "success": true,
  "data": {
    "content": [
      {
        "productId": 100,
        "name": "수제 가죽 지갑",
        "price": 30000,
        "shippingFee": 3000,
        "mainImageUrl": "/images/products/2026/12/7f3c2a1b-8e4d-4f6a-b2c9-1d0e3f5a7b6c.jpg",
        "sellerName": "테스트공방"
      }
    ],
    "page": 0, "size": 20, "totalElements": 1, "totalPages": 1
  },
  "error": null
}
```

**판매 중(`ON_SALE`)이고 판매자가 승인 상태(`APPROVED`)인 상품만** 보여줍니다. 판매자가 판매 중지·탈퇴(P2)되면 상품 상태와 상관없이 안 보입니다 (8-5).
최신순(`productId` 내림차순)입니다. 이미지 주소는 저장된 경로 앞에 `ttak.image.url-prefix`(`/images/`)를 붙여 만듭니다 (4.5-1).
- `categoryId`가 없는 카테고리면 빈 목록입니다 (검색 조건이라 404가 아님).
- 응답의 각 상품에 `categoryId`, `categoryName`도 있습니다.

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_INPUT` | 400 | `keyword`가 공백을 지운 뒤 비었거나 50자 초과, `size` 1~100 밖, `page` 음수 (`fields`에 칸 이름) |

**이름 검색** (설계 재검토 A-03)
- `keyword`는 앞뒤 공백을 지우고 1~50자만 받습니다. 넘으면 400.
- 상품 이름 어디에든 검색어가 들어 있으면 찾습니다: `LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'`
- 검색어의 `%`, `_`, `\`는 **글자 그대로 검색되게 이스케이프**합니다. 이스케이프 함수는 한 곳에만 둡니다.
  이스케이프하지 않으면 `50%`로 검색했을 때 "50"이 들어간 모든 상품이, `%` 하나로 검색하면 전체 상품이 나옵니다.
- 테스트: `50%`로 검색하면 `500ml 생수`가 나오지 않는지 확인합니다.
- 앞에 `%`가 붙어서 인덱스를 타지 못합니다. NFR-PERF-07(p95 300ms) 측정에서 목표를 넘으면 MySQL `FULLTEXT`(ngram)로 바꾸고 ADR을 씁니다.

### 4.6-1 상품 상세

`GET /api/products/{productId}` · 권한 없음 · FR-PRD-03

응답 `200`. 4.6 목록의 한 줄과 같은 형식입니다.

```json
"data": {
  "productId": 100, "name": "수제 가죽 지갑", "categoryId": 1, "categoryName": "의류",
  "price": 30000, "shippingFee": 3000,
  "mainImageUrl": "/images/products/2026/12/7f3c2a1b-8e4d-4f6a-b2c9-1d0e3f5a7b6c.jpg",
  "sellerName": "테스트공방"
}
```

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `PRODUCT_NOT_FOUND` | 404 | 없거나, 판매 중이 아니거나(중지·삭제), 판매자가 승인 상태가 아님. 판매자 본인은 4.5-2 내 상품 목록으로 봅니다 |

### 4.6-2 카테고리 목록

`GET /api/categories` · 권한 없음 · FR-PRD-01

응답 `200`, `data`에 `[{ "categoryId": 1, "code": "CLOTHING", "name": "의류" }, ...]`. ID 순서이고 페이징하지 않습니다.

### 4.6-3 장바구니

로그인한 회원 · FR-ORD-01, FR-ORD-09

장바구니는 가격을 저장하지 않습니다. 조회할 때마다 상품의 **지금 가격**으로 보여주고, 실제 결제 금액은 주문 생성(4.7)이 다시 계산합니다.

**담기** `POST /api/cart-items`

요청 `{ "productId": 101, "quantity": 2 }` (수량 1 ~ 99)
응답 `200`, `data`에 `{ "cartItemId": 12, "productId": 101, "quantity": 2 }`

- 같은 상품이 이미 담겨 있으면 새 줄을 만들지 않고 **수량을 더합니다**. 응답의 `quantity`는 더한 뒤의 수량입니다.
  새 줄이든 더하기든 `200`입니다.
- 더한 수량이 99를 넘으면 `400`, `fields`에 `quantity`. 수량은 바뀌지 않습니다.
- 상품 종류가 상한(`ttak.policy.cart-max-items`, 처음 값 100)만큼 차 있으면 새 상품은 `400`, `fields`에 `productId`. 이미 담긴 상품의 수량은 늘릴 수 있습니다.
- 검사 순서: 상품 없음(404) → 자기 상품(409) → 판매 중이 아님(404) → 수량·종류 상한(400)

**조회** `GET /api/cart-items`

```json
{
  "success": true,
  "data": {
    "sellerGroups": [
      {
        "sellerId": 3,
        "sellerName": "테스트공방",
        "items": [
          { "cartItemId": 13, "productId": 103, "name": "울 스카프", "price": 20000, "quantity": 1,
            "amount": 20000, "shippingFee": 4000, "mainImageUrl": "/images/products/2026/12/c3d4.jpg", "orderable": false },
          { "cartItemId": 12, "productId": 101, "name": "수제 가죽 지갑", "price": 10000, "quantity": 2,
            "amount": 20000, "shippingFee": 3000, "mainImageUrl": "/images/products/2026/12/a1b2.jpg", "orderable": true },
          { "cartItemId": 11, "productId": 102, "name": "가죽 벨트", "price": 5000, "quantity": 1,
            "amount": 5000, "shippingFee": 2500, "mainImageUrl": null, "orderable": true }
        ],
        "itemAmount": 25000,
        "shippingFee": 3000
      }
    ],
    "totalAmount": 28000
  },
  "error": null
}
```

- 판매자별로 묶습니다. 최근에 담은 상품의 판매자가 위, 묶음 안도 최근 것부터입니다. 상한이 있어서 페이징하지 않습니다.
- `orderable`: 판매 중이고 판매자가 승인 상태면 `true`. 담은 뒤 판매가 중지·삭제되거나 판매자가 중지되면 `false`이고, 화면은 "구매 불가"로 보여줍니다.
- `itemAmount`, `shippingFee`, `totalAmount`는 **주문할 수 있는 상품만** 계산합니다.
- 판매자 묶음의 `shippingFee`는 그 판매자 상품 배송비 중 **가장 큰 값 하나**입니다 (POL-07). 주문할 수 있는 상품이 없으면 0입니다.

**수량 변경** `PATCH /api/cart-items/{cartItemId}`

요청 `{ "quantity": 5 }` (더하기가 아니라 이 수량으로 바꿈, 1 ~ 99)
응답 `200`, `data`에 `{ "cartItemId": 12, "productId": 101, "quantity": 5 }`

**빼기** `DELETE /api/cart-items/{cartItemId}` → 응답 `200`, `data`는 `null`

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_INPUT` | 400 | 수량이 1 ~ 99가 아님, 더한 수량이 99 초과(`quantity`), 장바구니 종류 상한(`productId`) |
| `PRODUCT_NOT_FOUND` | 404 | (담기) 없거나, 판매 중이 아니거나, 판매자가 승인 상태가 아님 |
| `CART_ITEM_NOT_FOUND` | 404 | (수량 변경, 빼기) 없거나 내 장바구니가 아님 |
| `SELF_PURCHASE_NOT_ALLOWED` | 409 | (담기) 자기 상품 (POL-38) |

### 4.7 주문 생성

`POST /api/orders` · 로그인한 회원 · FR-ORD-02, 03, 04, 05, 09

장바구니에서 고른 상품으로 주문을 만들고, Toss 결제창에 넘길 `orderNo`와 결제 금액을 돌려줍니다.
이 시점에 결제(`READY`), 판매자별 주문(`PAYMENT_PENDING`), 주문 상품(`ORDERED`)이 만들어지고, 주문 상품에 **주문 시점의 상품명·가격·카테고리·요율**을 저장합니다. (POL-05)

요청

```json
{
  "cartItemIds": [1, 2, 3],
  "shippingAddress": {
    "receiver": "홍길동",
    "phone": "010-0000-0000",
    "zipCode": "01234",
    "address": "서울시 테스트구 가짜로 1",
    "addressDetail": "101호"
  }
}
```

| 값 | 규칙 |
|---|---|
| `cartItemIds` | 1 ~ 50개 (S-08), 같은 항목 두 번 안 됨. 순서대로 주문명의 "첫 상품"이 정해짐 |
| `receiver` | 앞뒤 공백을 지운 뒤 한글(완성된 글자)·영문·공백으로 2 ~ 50자. 숫자·특수문자·자음모음만은 안 됨 |
| `phone` | 하이픈·공백을 지운 뒤 국내 전화번호 형식: `010`+8자리, `011`·`016`~`019`+7~8자리, `02`+7~8자리, 지역번호(`031`~`033`, `041`~`044`, `051`~`055`, `061`~`064`)+7~8자리, `070`+8자리 |
| `zipCode` | 숫자 5자리, 첫 자리 0 ~ 6 (국가기초구역번호). 실제로 있는 번호인지는 서버가 확인하지 않음 (화면은 우편번호 검색 결과로만 채움) |
| `address` | 1 ~ 200자 |
| `addressDetail` | 선택, 200자 이하. 공백만이면 없는 것으로 저장 |

응답 `201`

```json
{
  "success": true,
  "data": {
    "paymentId": 500,
    "orderNo": "ORD-20261210-3f2a9c0b1d4e4f5a8b7c6d5e4f3a2b1c",
    "totalAmount": 36000,
    "orderName": "수제 가죽 지갑 외 2건",
    "sellerOrders": [
      { "sellerName": "테스트공방", "itemAmount": 25000, "shippingFee": 3000 },
      { "sellerName": "다른공방", "itemAmount": 8000, "shippingFee": 0 }
    ]
  },
  "error": null
}
```

- 금액은 프론트가 보낸 값이 아니라 **서버가 지금 상품 가격으로 다시 계산한 값**입니다. 장바구니에서 본 금액과 다를 수 있어서, 화면은 결제창을 열기 전에 이 `totalAmount`를 보여줍니다.
- 판매자별 배송비는 그 판매자 상품의 배송비 중 가장 큰 하나입니다 (POL-07). `sellerOrders`는 요청에 처음 나온 판매자 순서입니다.
- `orderNo`: `ORD-` + 주문 날짜(`yyyyMMdd`) + `-` + UUID 32자리 (45자). Toss orderId 규칙(영문·숫자·`-`·`_`, 6 ~ 64자)을 지킵니다. (FR-ORD-05)
- `orderName`: 첫 상품명 + ` 외 N건` (한 줄이면 상품명만). Toss 제한 100자를 넘으면 상품명을 줄입니다.
- 배송지는 `payment`에 저장합니다 (ERD 0.4). 장바구니는 이때 비우지 않고, 결제가 승인될 때 비웁니다 (4.8 7단계).
- 검사 순서: 개수·중복(400) → 내 장바구니 항목인지(404) → 자기 상품(409) → 판매 중인지(409). 하나라도 실패하면 아무것도 만들지 않습니다.

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_INPUT` | 400 | 장바구니 항목이 0개이거나 50개 초과(S-08), 같은 항목이 두 번, 배송지 형식 |
| `CART_ITEM_NOT_FOUND` | 404 | 내 장바구니에 없는 항목 |
| `SELF_PURCHASE_NOT_ALLOWED` | 409 | 자기 상품이 들어 있음 (POL-38 두 번째 확인) |
| `PRODUCT_NOT_ON_SALE` | 409 | 판매 중지·삭제된 상품, 또는 판매자가 승인 상태가 아닌 상품이 들어 있음 |

### 4.8 결제 승인

`POST /api/payments/confirm` · 로그인한 회원 · FR-ORD-04, 05, 06, 07

Toss 결제창에서 결제를 마치면, 프론트가 Toss에게 받은 값을 그대로 보냅니다.

요청

```json
{
  "orderNo": "ORD-20261210-3f2a9c0b1d4e4f5a8b7c6d5e4f3a2b1c",
  "paymentKey": "tgen_20261210...",
  "amount": 36000
}
```

`orderNo`는 Toss orderId 규칙, `paymentKey`는 200자 이하, `amount`는 0보다 큼 (어기면 400).

처리 순서

```
1. orderNo로 내 결제 조회. 없거나 남의 결제면 404
2. 이미 승인된 결제: 같은 paymentKey면 Toss를 다시 부르지 않고 기존 결과를 그대로 (멱등, FR-ORD-05)
                     다른 paymentKey면 409 PAYMENT_KEY_MISMATCH
   이미 실패한 결제면 409 PAYMENT_ALREADY_FAILED
3. 요청 amount와 서버 금액이 다르면 → 409 (FR-ORD-04). Toss를 부르지 않음
4. paymentKey가 이미 저장된 결제면 (전에 응답 없음이었던 결제, POL-39)
   → 저장된 키와 요청 키가 다르면 409 PAYMENT_KEY_MISMATCH
   → [트랜잭션 밖] Toss 결제 조회
   → 조회 결과의 orderId = orderNo, 금액 = 서버 금액, 상태 = 승인 완료이면 7로 (S-01)
   → 주문번호·금액이 같고 상태가 승인 전이면 6으로
   → 그 밖의 경우(결제 없음, 주문번호·금액이 다름, 취소·만료) → 결제 FAILED, 경고 로그, 502 PG_APPROVAL_FAILED
   → 조회도 응답이 없으면 그대로 두고 502 PG_TIMEOUT
5. [짧은 트랜잭션] paymentKey 저장 (POL-39). 같은 결제의 다른 요청이 먼저 저장했으면 502 PG_TIMEOUT
   다른 주문에서 이미 쓴 paymentKey면 409 PAYMENT_KEY_MISMATCH (uk_payment_pg_payment_key)
6. [트랜잭션 밖] Toss 결제 승인 API 호출, 제한 시간 적용 (POL-30). 헤더 Idempotency-Key = orderNo
   - 응답 없음·결과 모름 → 결제는 READY 그대로, 502 PG_TIMEOUT
   - 명확한 실패 → [새 트랜잭션] 결제 FAILED, 판매자별 주문 CANCELED, 502 PG_APPROVAL_FAILED
   - 승인 응답의 주문번호·금액이 요청과 다름 → 실패로 단정하지 않고 READY 그대로, 에러 로그, 502 PG_TIMEOUT
7. [새 트랜잭션] 결제 APPROVED(승인 시각은 Toss 값), 판매자별 주문 PAID, 이 결제의 상품을 장바구니에서 제거
8. 7이 실패하면 결제는 READY + paymentKey 저장 상태로 남음 → 같은 요청이 다시 오면 4단계 조회로 승인을 확인하고 7을 다시 함
   (Toss 결제 취소로 되돌리는 보상, POL-31은 P2)
```

- **결제 승인 때 상품의 판매 상태는 다시 확인하지 않습니다.** 주문서를 만든 시점(4.7)에 판매 중이었으면 주문이 성립한 것으로 봅니다. (2026-12-10 결정)
- **"명확한 실패"**: Toss가 4xx와 에러 코드로 거절한 경우만입니다. 5xx, 시간 초과, 408·429, `IDEMPOTENT_REQUEST_PROCESSING`, `ALREADY_PROCESSED_PAYMENT`, 읽을 수 없는 응답은 "결과 모름"입니다. 실패로 잘못 보면 돈은 나갔는데 주문은 실패가 되기 때문입니다.
- **실패 코드**: Toss 에러 코드를 `payment.failure_code`에 저장하고, 응답 `message`는 고정 문구입니다. 조회 결과로 실패시키면 `TTAK_LOOKUP_MISMATCH`(주문번호·금액·상태가 맞지 않음) 또는 `TTAK_PG_PAYMENT_NOT_FOUND`(Toss에 결제 없음)를 저장합니다.

응답 `200`

```json
{
  "success": true,
  "data": {
    "paymentId": 500,
    "status": "APPROVED",
    "approvedAt": "2026-12-10T14:03:12",
    "totalAmount": 36000
  },
  "error": null
}
```

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_INPUT` | 400 | 요청 형식 |
| `PAYMENT_NOT_FOUND` | 404 | 없거나 내 결제가 아님 |
| `PAYMENT_AMOUNT_MISMATCH` | 409 | 요청 금액과 서버 금액이 다름 |
| `PAYMENT_ALREADY_FAILED` | 409 | 이미 실패 처리된 결제. 다시 주문해야 함 |
| `PAYMENT_KEY_MISMATCH` | 409 | 이 결제에 이미 다른 `paymentKey`로 승인을 요청했거나, 그 `paymentKey`를 다른 주문에서 이미 씀 |
| `PG_APPROVAL_FAILED` | 502 | Toss 승인 거절, 또는 조회 결과가 주문과 맞지 않음. 메시지는 고정 문구 |
| `PG_TIMEOUT` | 502 | Toss 응답 없음·결과 모름. 결제는 대기 상태로 남음. 프론트는 "결제 확인 중"을 보여주고 같은 요청을 다시 보내면 됨 (POL-39) |

프론트에서도 결제 승인 요청이 두 번 나가지 않게 막지만, 두 번 와도 2단계에서 한 번만 처리됩니다. (Ticksy 경험, `conventions.md` 14장)

### 4.8-1 내 주문 목록

`GET /api/orders?page=0&size=20` · 로그인한 회원 · FR-ORD-08

보이는 결제 (2026-12-10 결정 #9 9-6, 2026-12-25 결정):

| 결제 | 보임 | 이유 |
|---|---|---|
| 결제됨 (`APPROVED`, P2의 `PARTIAL_CANCELED`·`CANCELED`) | O | 주문 |
| **결과 모름** (`READY` + `paymentKey` 저장됨) | O, `status: "READY"`, `progress: "PAYMENT_CHECKING"` | 승인 요청에 Toss가 응답하지 않은 결제(POL-39). 돈이 나갔을 수 있다. P1에는 결제 대사(P2)가 없으므로 숨기면 아무도 모르게 된다. 구매자가 4.8-3으로 확인한다 |
| 결제창을 닫음 (`READY`, 키 없음) | X | 결제 시도. 돈이 나가지 않았다 |
| 거절 (`FAILED`) | X | 결제 시도 |

보이지 않는 결제도 기록은 DB에 남습니다.

주문 시각 최신순, 페이징은 1.5와 같습니다.

```json
"content": [
  {
    "paymentId": 500,
    "orderNo": "ORD-20261210-3f2a9c0b1d4e4f5a8b7c6d5e4f3a2b1c",
    "orderName": "수제 가죽 지갑 외 2건",
    "status": "APPROVED",
    "totalAmount": 36000,
    "orderedAt": "2026-12-10T14:02:40",
    "approvedAt": "2026-12-10T14:03:12",
    "progress": "DELIVERED",
    "confirmableCount": 1
  }
]
```

`orderName`은 결제창에 보낸 이름과 같은 규칙입니다 (4.7).

**진행 상태** `progress` (2026-12-24 결정): 한 주문의 판매자별 주문 중 **가장 뒤처진 것** 기준입니다. 판매자별 자세한 상태는 상세(4.8-2)에서 봅니다.

| `progress` | 조건 |
|---|---|
| `PAYMENT_CHECKING` | 결제가 아직 결과 모름(`READY`). 판매자별 주문은 모두 결제 전 (2026-12-25) |
| `PREPARING` | 발송 전(`PAID`)인 판매자 주문이 하나라도 있음 |
| `SHIPPING` | 발송 전은 없고 배송 중(`SHIPPED`)이 있음 |
| `DELIVERED` | 모두 배송 완료이고 구매 확정할 상품이 남음 |
| `CONFIRMED` | 모두 배송 완료이고 확정할 상품이 없음 (구매자 확정 또는 자동 확정) |
| `CANCELED` | 진행 중인 판매자 주문이 없음 (P2 전체 환불) |

`confirmableCount`는 지금 구매 확정할 수 있는 주문 상품 수입니다 (배송 완료된 판매자 주문 안의 `ORDERED` 상품).

### 4.8-2 주문 상세

`GET /api/orders/{paymentId}` · 로그인한 회원 · FR-ORD-08

```json
{
  "paymentId": 500,
  "orderNo": "ORD-20261210-3f2a9c0b1d4e4f5a8b7c6d5e4f3a2b1c",
  "orderName": "수제 가죽 지갑 외 2건",
  "status": "APPROVED",
  "totalAmount": 36000,
  "orderedAt": "2026-12-10T14:02:40",
  "approvedAt": "2026-12-10T14:03:12",
  "shippingAddress": { "receiver": "홍길동", "phone": "01000000000", "zipCode": "01234",
                       "address": "서울시 테스트구 가짜로 1", "addressDetail": "101호" },
  "sellerOrders": [
    {
      "sellerOrderId": 700, "sellerName": "테스트공방", "status": "SHIPPED",
      "itemAmount": 25000, "shippingFee": 3000,
      "courier": "CJ", "trackingNo": "123456789012", "shippedAt": "2026-12-11T09:00:00", "deliveredAt": null,
      "items": [
        { "orderItemId": 900, "productId": 101, "productName": "수제 가죽 지갑", "unitPrice": 10000, "quantity": 2,
          "amount": 20000, "status": "ORDERED", "autoConfirmAt": null, "confirmedAt": null }
      ]
    }
  ]
}
```

- 상품명·가격은 **주문 시점 값**입니다 (POL-05). 판매자 상호는 지금 상호입니다.
- 수수료율·카테고리는 구매자에게 보여주지 않습니다.
- `orderItemId`와 주문 상품 `status`는 구매 확정(4.11)에 씁니다.

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `PAYMENT_NOT_FOUND` | 404 | 없거나, 내 주문이 아니거나, 보이지 않는 결제(결제창을 닫은 `READY`, `FAILED`) |

결과 모름 결제의 상세는 `status: "READY"`, 판매자별 주문은 `PAYMENT_PENDING`, `approvedAt: null`입니다.

### 4.8-3 결제 다시 확인

`POST /api/payments/{paymentId}/recheck` · 로그인한 회원 · FR-ORD-10 (2026-12-25 결정)

주문 내역의 "결제 확인 중" 주문에서 부릅니다. 결제 결과 화면(4.8)을 떠난 구매자가 결과 모름 결제를 스스로 확인합니다.
**요청 본문 없음**: 서버에 저장된 `paymentKey`와 결제 금액으로 확인합니다 (사용자가 보낸 값을 믿지 않음).

```
1. 내 결제를 찾음 (없거나 남의 것이면 404 PAYMENT_NOT_FOUND)
2. 이미 승인됨 → Toss를 부르지 않고 그 결과 (멱등)
   실패함 → 409 PAYMENT_ALREADY_FAILED
   READY인데 키가 없음(결제창을 닫음) → 409 PAYMENT_NOT_CHECKABLE (Toss에 물어볼 결제가 없음)
3. READY + 키 → 4.8의 4단계와 같은 길: [트랜잭션 밖] Toss 결제 조회
   - Toss에서 승인돼 있음(주문번호·금액 일치) → 우리 쪽만 승인 저장 (Toss 승인을 다시 부르지 않음)
   - Toss에서 승인 전 → 저장된 키로 승인 요청 (4.8의 6~7단계)
   - 조회도 응답 없음 → 그대로 두고 502 PG_TIMEOUT
   - Toss에 없음·취소·만료·값 다름 → 실패 처리하고 502 PG_APPROVAL_FAILED (목록에서 사라짐)
```

응답 `200`은 결제 승인(4.8)과 같습니다 (`paymentId`, `status: "APPROVED"`, `approvedAt`, `totalAmount`).

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `PAYMENT_NOT_FOUND` | 404 | 없거나 내 결제가 아님 |
| `PAYMENT_NOT_CHECKABLE` | 409 | 결제창을 닫아 키가 없는 결제 (확인할 것이 없음, 다시 주문) |
| `PAYMENT_ALREADY_FAILED` | 409 | 이미 실패한 결제 |
| `PG_TIMEOUT` | 502 | Toss 조회·승인에 응답이 없음. 결제는 그대로 결과 모름 |
| `PG_APPROVAL_FAILED` | 502 | Toss가 거절했거나 Toss에 그 결제가 없음. 결제는 실패 |

### 4.9 발송 처리

`POST /api/seller/orders/{sellerOrderId}/ship` · 승인된 판매자 · FR-DLV-01

요청 `{ "courier": "CJ", "trackingNo": "123456789012" }`
응답 `200`, `data`에 `{ "sellerOrderId": 700, "status": "SHIPPED" }`

| 칸 | 규칙 |
|---|---|
| `courier` | `CJ`(CJ대한통운), `HANJIN`(한진), `LOTTE`(롯데), `EPOST`(우체국), `LOGEN`(로젠) 중 하나. 대소문자 구분 (10-2 결정) |
| `trackingNo` | 하이픈·공백을 지운 뒤 숫자 10~14자리 (10-2 결정) |

- 결제 완료(`PAID`) 주문만 발송할 수 있습니다. 발송 시각은 서버의 지금 시각입니다.
- **같은 택배사·송장번호로 다시 보내면 200**이고 아무것도 바꾸지 않습니다 (더블클릭, 네트워크 재시도). 발송 시각은 처음 값 그대로입니다.
- 이미 발송한 주문에 **다른 값**을 보내면 409입니다. 송장 수정은 P1에서 하지 않습니다. (2026-12-10 결정, #10 10-2)
- 같은 주문에 동시에 요청이 오면 하나씩 처리합니다 (행 잠금).

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_INPUT` | 400 | 목록에 없는 택배사, 형식이 틀린 송장번호, 빠진 값 |
| `SELLER_ORDER_NOT_FOUND` | 404 | 없거나 내 주문이 아님 (구분하지 않음, 1.4) |
| `SELLER_ORDER_NOT_PAID` | 409 | 결제 완료 상태가 아님 (결제 전, 취소, 배송 완료, 다른 값으로 다시 발송) |

### 4.9-1 판매자 주문 목록

`GET /api/seller/orders?status=&page=0&size=20` · 승인된 판매자 · FR-DLV-03

- 내 판매자별 주문만, **결제된 주문만** 보입니다 (구매자 목록 4.8-1과 같은 기준). 결제 전(`PAYMENT_PENDING`)과 결제 실패로 취소된 주문은 판매자가 할 일이 없어서 보이지 않습니다. (2026-12-10 결정, #10 10-1)
- `status`는 `PAID`, `SHIPPED`, `DELIVERED`, `CANCELED` 중 하나입니다 (없으면 모두). `PAYMENT_PENDING`과 없는 값은 400입니다.
- 최신순(`sellerOrderId` 내림차순)이고, 페이징은 1.5와 같습니다.
- 주문 관리 화면 하나(UI-S-03)에서 발송까지 하도록 **주문 상품과 배송지를 함께** 줍니다. 상세 API는 따로 없습니다.
- **배송지는 `PAID`, `SHIPPED`일 때만** 값이 있고, `DELIVERED`, `CANCELED`면 `null`입니다. 발송에 필요한 동안만 보여 줍니다 (개인정보 최소화, 10-1 결정).
- `paidAt`은 결제 승인 시각입니다. 요율은 넣지 않습니다 (정산 상세 4.14에서 봄).

```json
"content": [
  {
    "sellerOrderId": 700,
    "orderNo": "ORD-20261210-3f2a9c0b1d4e4f5a8b7c6d5e4f3a2b1c",
    "status": "PAID",
    "itemAmount": 20000, "shippingFee": 3000,
    "paidAt": "2026-12-10T14:03:12",
    "courier": null, "trackingNo": null, "shippedAt": null, "deliveredAt": null,
    "shippingAddress": { "receiver": "홍길동", "phone": "01000000000", "zipCode": "01234",
                         "address": "서울시 테스트구 가짜로 1", "addressDetail": "101호" },
    "items": [
      { "orderItemId": 900, "productId": 101, "productName": "수제 가죽 지갑", "unitPrice": 10000,
        "quantity": 2, "amount": 20000, "status": "ORDERED", "confirmedAt": null }
    ]
  }
]
```

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_INPUT` | 400 | `status`가 `PAYMENT_PENDING`이거나 없는 값, `page`·`size` 범위 밖 |
| `SELLER_NOT_APPROVED` | 403 | 승인된 판매자가 아님 |

### 4.10 배송 완료 처리

`POST /api/seller/orders/{sellerOrderId}/deliver` · 승인된 판매자 · FR-DLV-02
`POST /api/admin/seller-orders/{sellerOrderId}/deliver` · 관리자 · FR-DLV-02

요청 본문 없음. 배송 완료 시각을 기록하고, 이 주문의 주문 상품마다 **자동 구매 확정 예정 시각**(배송 완료 **날짜** + 7일의 00:00)을 저장합니다. (POL-09)

- 발송(`SHIPPED`) 상태에서만 됩니다.
- **판매자**는 발송 시각부터 **24시간**이 지나야 합니다 (POL-09, 10-3 결정). `delivered_by_type = SELLER`
- **관리자**는 기다리지 않고 바로 처리하고, 같은 트랜잭션에서 작업 기록(`SELLER_ORDER_DELIVER`, `SHIPPED → DELIVERED`)을 남깁니다 (E-05). `delivered_by_type = ADMIN`
- **이미 배송 완료된 주문**에 다시 요청하면(판매자·관리자 누구든) **200**이고, 처음 값(완료 시각, 자동 확정 시각)을 그대로 돌려줍니다. 작업 기록도 다시 남기지 않습니다. (2026-12-11 결정, #10 10-3)

응답 `200`

```json
{
  "success": true,
  "data": {
    "sellerOrderId": 700,
    "status": "DELIVERED",
    "deliveredAt": "2026-11-26T15:00:00",
    "autoConfirmAt": "2026-12-03T00:00:00"
  },
  "error": null
}
```

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `SELLER_ORDER_NOT_FOUND` | 404 | 없거나 내 주문이 아님 (판매자 API) |
| `SELLER_ORDER_NOT_SHIPPED` | 409 | 발송 상태가 아님 (결제 전, 결제 완료, 취소) |
| `DELIVERY_TOO_EARLY` | 409 | 판매자가 발송 후 24시간이 지나기 전에 요청함 (POL-09) |

### 4.11 구매 확정

`POST /api/order-items/{orderItemId}/confirm` · 로그인한 회원 · FR-CNF-01, 05

요청 본문 없음. 처리 순서:

```
1. 주문 상품 상태를 CONFIRMED로 변경 (WHERE status = 'ORDERED' 조건부 UPDATE)
2. SALE 정산 항목 생성 (주문 시점 요율로 수수료 계산)
3. 판매자별 주문의 첫 확정이면 SHIPPING_FEE 정산 항목 생성. 이미 있으면 무시 (POL-07)
```

1~3은 하나의 트랜잭션입니다.

- 수수료는 주문 상품에 저장된 **주문 시점 요율**로 계산하고 원 미만은 버립니다 (POL-04, POL-05). 부가세는 설정 0%로 시작하고 역시 버립니다 (POL-06).
- 배송비가 0원이면 배송비 항목을 만들지 않습니다.
- **이미 확정된 상품**(구매자 확정·자동 확정)에 다시 요청하면 **200**이고, 처음 확정 시각을 그대로 돌려줍니다. 정산 항목도 다시 만들지 않습니다. (2026-12-11 결정, #10 10-4)

응답 `200`

```json
{
  "success": true,
  "data": {
    "orderItemId": 900,
    "status": "CONFIRMED",
    "confirmedAt": "2026-11-27T10:12:00"
  },
  "error": null
}
```

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `ORDER_ITEM_NOT_FOUND` | 404 | 없거나 내 주문이 아님 |
| `ORDER_ITEM_NOT_DELIVERED` | 409 | 배송 완료 전 |
| `ORDER_ITEM_REFUND_IN_PROGRESS` | 409 | 환불 요청 진행 중 (P2) |

### 4.12 판매자 정산 요약

`GET /api/seller/settlement-summary` · 승인된 판매자 · FR-STL-10

응답 `200`

```json
{
  "success": true,
  "data": {
    "pendingBalance": 125000,
    "outstandingAmount": 0,
    "nextPayoutDate": "2026-12-02",
    "lastSettlement": {
      "settlementId": 300,
      "periodStart": "2026-11-16T00:00:00",
      "payoutAmount": 89000,
      "status": "PAID"
    }
  },
  "error": null
}
```

`pendingBalance`와 `outstandingAmount`는 같은 계산(정산 대기 항목 합계)에서 나옵니다. 합계가 음수면 `pendingBalance`는 0, `outstandingAmount`는 그 절댓값입니다. (POL-22)

정산 대기 항목은 아직 어떤 정산에도 들어가지 않은 항목(`PAYABLE`)입니다. 1차 확정으로 정산에 들어간 금액은 `lastSettlement`와 정산 내역에서 봅니다.

- `nextPayoutDate`: 지급 대기(`READY`)·보내는 중(`IN_PROGRESS`) 지급 중 가장 이른 지급일. 없으면 `null` (#11 11-3, #12 12-5 결정).
  관리자 확인 대기(`WAITING_ADMIN`)는 언제 나갈지 모르므로 넣지 않습니다
- `lastSettlement`: 정산 기간 시작이 가장 늦은 정산 (상태 무관). 정산이 없으면 `null`

### 4.13 판매자 정산 내역

`GET /api/seller/settlements?from=2026-11-01&to=2026-12-01&status=PAID&page=0&size=20` · 승인된 판매자 · FR-STL-10

`from`은 포함, `to`는 미포함입니다. (`[from, to)`)

- 기준은 **정산 기간 시작일**(`periodStart`)입니다. 예: `from=2026-11-23&to=2026-12-07`이면 11-23 주와 11-30 주 정산 (#11 11-3 결정)
- `from`·`to`는 선택입니다. 둘 다 없으면 전체, 한쪽만 보내면 400. `from`이 `to`보다 앞이어야 하고 기간은 최대 1년
- `status` 없으면 모든 상태. 날짜 형식은 `2026-11-01`
- 정렬: 기간 시작이 늦은 정산부터

응답 `200`, 페이징 형식. `content`의 각 항목:

```json
{
  "settlementId": 300,
  "periodStart": "2026-11-16T00:00:00",
  "periodEnd": "2026-11-23T00:00:00",
  "totalSaleAmount": 100000,
  "totalFeeAmount": 11000,
  "totalAdjustmentAmount": 0,
  "totalFeeVatAmount": 0,
  "carryOverAmount": 0,
  "payoutAmount": 89000,
  "payoutDate": "2026-11-25",
  "status": "PAID"
}
```


`payoutAmount = totalSaleAmount - totalFeeAmount - totalFeeVatAmount + totalAdjustmentAmount + carryOverAmount`. `payoutDate`는 2차 확정 전(`PENDING`)이면 `null`입니다.

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `INVALID_INPUT` | 400 | 기간 한쪽만, 1년 초과, `from`이 `to`보다 앞이 아님, 날짜 형식·상태 이름 오류, `size` 101 이상 |

### 4.14 판매자 정산 상세

`GET /api/seller/settlements/{settlementId}` · 승인된 판매자 · FR-STL-10

응답 `200`. 4.13의 정산 정보에 정산 항목 목록이 더해집니다.

```json
"items": [
  {
    "settlementItemId": 5001,
    "itemType": "SALE",
    "productName": "수제 가죽 지갑",
    "saleAmount": 30000,
    "feeRateBps": 1200,
    "feeAmount": 3600,
    "feeVatAmount": 0,
    "settleAmount": 26400,
    "confirmedAt": "2026-11-18T00:00:00"
  },
  {
    "settlementItemId": 5002,
    "itemType": "SHIPPING_FEE",
    "saleAmount": 3000,
    "feeAmount": 0,
    "settleAmount": 3000,
    "confirmedAt": "2026-11-18T00:00:00"
  }
]
```

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `SETTLEMENT_NOT_FOUND` | 404 | 없거나 내 정산이 아님 |

### 4.15 관리자: 수수료율 등록·이력

`POST /api/admin/fee-rates` · 관리자 · FR-ADM-01

요청

```json
{
  "categoryId": 1,
  "rateBps": 1300,
  "validFrom": "2027-01-01T00:00:00",
  "confirmLargeChange": false
}
```

처리: 새 요율 행을 추가하기만 합니다. 기존 요율 행은 건드리지 않습니다. (이전 요율의 끝은 새 요율의 시작으로 계산, POL-03)
요율 저장과 관리자 작업 기록(`FEE_RATE_CHANGE`, 직전 요율 → 새 요율)은 같은 트랜잭션입니다. (POL-36)

- `validFrom`은 지금보다 뒤여야 합니다. 초 미만은 잘라서 저장합니다.
- **새 요율이 시작하기 직전에 적용되는 요율(예약 포함)**과 5%p(500) 이상 차이 나면 `confirmLargeChange`가 `true`여야 등록됩니다. 지금 요율이 아니라 직전 요율과 비교하는 이유는 POL-03을 보세요.
  화면에서는 처음에 `false`로 보내고, `FEE_RATE_LARGE_CHANGE` 에러를 받으면 "직전 20% → 새 13%"를 보여주고 확인을 받은 뒤 `true`로 다시 보냅니다.

응답 `201`, `data`에 아래 이력 한 줄과 같은 모양.

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `FEE_RATE_INVALID` | 400 | 1(0.01%) 미만이거나 상한(설정값, 처음 3000 = 30%) 초과 |
| `INVALID_INPUT` | 400 | 카테고리·요율·시작이 빠짐 |
| `CATEGORY_NOT_FOUND` | 404 | 없는 카테고리 |
| `FEE_RATE_START_IN_PAST` | 409 | 적용 시작이 지금이거나 과거 (이미 지난 주문의 요율이 바뀌는 것을 막음) |
| `FEE_RATE_LARGE_CHANGE` | 409 | 직전 요율과 5%p 이상 차이 나는데 확인하지 않음 |
| `FEE_RATE_START_DUPLICATED` | 409 | 같은 카테고리에 같은 시작 시각의 (취소되지 않은) 요율이 이미 있음 |

**이력** `GET /api/admin/fee-rates?categoryId=1` · 관리자

`categoryId`를 빼면 전체 카테고리. 취소된 요율도 포함하고, 카테고리별로 늦게 시작하는 것부터 나옵니다. 페이징하지 않습니다.

```json
"data": [
  { "feeRateId": 7, "categoryId": 1, "rateBps": 1300, "validFrom": "2027-01-01T00:00:00", "status": "ACTIVE",
    "createdBy": 1, "createdAt": "2026-12-10T10:00:00", "canceledAt": null },
  { "feeRateId": 1, "categoryId": 1, "rateBps": 1200, "validFrom": "2026-01-01T00:00:00", "status": "ACTIVE",
    "createdBy": null, "createdAt": "2026-12-09T00:00:00", "canceledAt": null }
]
```

`createdBy`가 `null`이면 마이그레이션이 넣은 초기 요율입니다 (V6).

### 4.15-1 관리자: 예약 요율 취소 (P2)

`DELETE /api/admin/fee-rates/{feeRateId}` · 관리자 · FR-ADM-06

요청 본문 `{ "reason": "8%를 80%로 잘못 입력" }`

시작 전인 요율만 취소할 수 있습니다. `WHERE status = 'ACTIVE' AND valid_from > 지금` 조건부 UPDATE로 바꾸고, 바뀐 행이 없으면 실패합니다.
행을 지우지 않고 상태만 `CANCELED`로 바꾸며, 관리자 작업 기록을 남깁니다. (POL-03, POL-36)

| 에러 코드 | 상태 | 경우 |
|---|---|---|
| `FEE_RATE_NOT_FOUND` | 404 | |
| `FEE_RATE_ALREADY_STARTED` | 409 | 이미 시작된 요율 |
| `FEE_RATE_ALREADY_CANCELED` | 409 | 이미 취소된 요율 |

### 4.16 관리자: 정산 목록·상세, 지급 목록·상세

`GET /api/admin/settlements`, `GET /api/admin/settlements/{id}`
`GET /api/admin/payouts`, `GET /api/admin/payouts/{id}`

판매자용 정산 API와 같은 형식에 판매자 정보가 더해집니다.

- 정산 목록: 조건은 4.13과 같고 `sellerId`로 판매자를 고를 수 있습니다 (없으면 전체). 각 줄에 `sellerId`, `businessName`. 기간 시작이 늦은 정산부터, 같으면 판매자 ID 순서
- 정산 상세: 4.14 + `sellerId`, `businessName`, `firstConfirmedAt`, `secondConfirmedAt`, 2차 확정 때 고정한 `bankCode`, `accountHolder`.
  계좌번호는 보여주지 않습니다 (복호화하지 않음, 가린 계좌번호는 지급 상세에서, #11 11-3 결정). 2차 확정 전이면 계좌 칸과 `secondConfirmedAt`은 `null`

- 지급 목록 (#12 12-5): `GET /api/admin/payouts?sellerId=&status=WAITING_ADMIN&from=2026-11-01&to=2026-12-01&page=0&size=20`
  - 조건은 모두 선택. `status`는 `READY`, `IN_PROGRESS`, `PAID`, `WAITING_ADMIN` (P3: `DELAYED`, `RETURNED`)
  - `from`·`to`는 **지급일** 기준 `[from, to)`, 둘 다 보내거나 둘 다 빼고, 최대 1년 (정산 목록과 같은 규칙)
  - 지급일이 늦은 것부터, 같으면 지급 ID가 큰 것부터
  - 각 줄: `payoutId`, `settlementId`, `sellerId`, `businessName`, `amount`, `payoutDate`, `status`, `paidAt`(완료 전 `null`), `updatedAt`
- 지급 상세 (#12 12-5): 목록 한 줄 + `createdAt` + 보낸 계좌 `bankCode`, `accountNumberMasked`, `accountHolder` + `attempts`.
  계좌는 2차 확정 때 고정한 값이고, 계좌번호는 가린 값만 보여줍니다 (POL-37: 화면 때문에 복호화하지 않음. V12 전에 2차 확정된 정산이면 `null`).
  없는 지급은 `404 PAYOUT_NOT_FOUND`

시도 이력은 시도 번호 순서입니다. `idempotencyKey`는 은행에 문의할 때 쓰는 번호이고, 결과를 모르는 시도(`REQUESTED`, `UNKNOWN`)는 `respondedAt`이 `null`입니다.

```json
"accountNumberMasked": "110-***-***789",
"attempts": [
  { "attemptNo": 1, "idempotencyKey": "501-1", "status": "DEFERRED", "bankResponseCode": "MAINTENANCE",
    "bankTransactionId": null, "requestedAt": "2026-11-25T10:00:01", "respondedAt": "2026-11-25T10:00:02" },
  { "attemptNo": 2, "idempotencyKey": "501-2", "status": "SUCCEEDED", "bankResponseCode": null,
    "bankTransactionId": "MB-88231", "requestedAt": "2026-11-25T10:30:01", "respondedAt": "2026-11-25T10:30:02" }
]
```

---

## 5. 에러 코드 목록 (P1)

| 코드 | 상태 | 설명 |
|---|---|---|
| `INVALID_INPUT` | 400 | 입력값 검증 실패 (`fields`에 상세) |
| `INTERNAL_ERROR` | 500 | 예상하지 못한 서버 오류 (원인은 로그에만) |
| `NOT_FOUND` | 404 | 없는 주소 (특정 대상이 없을 때는 `PRODUCT_NOT_FOUND`처럼 대상별 코드를 씀) |
| `METHOD_NOT_ALLOWED` | 405 | 지원하지 않는 HTTP 메서드 |
| `UNAUTHORIZED` | 401 | 로그인 필요 또는 Access Token 만료 |
| `INVALID_CREDENTIALS` | 401 | 아이디 또는 비밀번호 오류 |
| `REFRESH_TOKEN_INVALID` | 401 | Refresh Token 없음, 만료, 무효 |
| `MEMBER_WITHDRAWN` | 401 | 탈퇴한 회원 |
| `FORBIDDEN` | 403 | 권한 없음 |
| `SELLER_NOT_APPROVED` | 403 | 승인되지 않은 판매자 |
| `SELLER_NOT_FOUND` | 404 | |
| `SELLER_ACCOUNT_NOT_FOUND` | 404 | 판매자 정산 계좌 없음. 지금은 2차 확정 배치의 실패 기록에만 쓰임 (11-2) |
| `CATEGORY_NOT_FOUND` | 404 | |
| `PRODUCT_NOT_FOUND` | 404 | |
| `CART_ITEM_NOT_FOUND` | 404 | |
| `PAYMENT_NOT_FOUND` | 404 | |
| `SELLER_ORDER_NOT_FOUND` | 404 | |
| `ORDER_ITEM_NOT_FOUND` | 404 | |
| `SETTLEMENT_NOT_FOUND` | 404 | |
| `PAYOUT_NOT_FOUND` | 404 | |
| `FEE_RATE_INVALID` | 400 | |
| `SELLER_ALREADY_APPLIED` | 409 | |
| `BUSINESS_NUMBER_DUPLICATED` | 409 | |
| `SELLER_NOT_PENDING` | 409 | |
| `PRODUCT_NOT_ON_SALE` | 409 | |
| `SELF_PURCHASE_NOT_ALLOWED` | 409 | 자기 상품을 장바구니에 담거나 주문함 (POL-38) |
| `DELIVERY_TOO_EARLY` | 409 | |
| `PAYMENT_AMOUNT_MISMATCH` | 409 | |
| `PAYMENT_ALREADY_FAILED` | 409 | |
| `PAYMENT_KEY_MISMATCH` | 409 | 결제에 이미 다른 `paymentKey`로 승인을 요청함, 또는 그 키를 다른 주문에서 씀 (9-5) |
| `PAYMENT_NOT_CHECKABLE` | 409 | 결제 다시 확인(4.8-3)을 요청했는데 키가 없는 결제 (결제창을 닫음) |
| `SELLER_ORDER_NOT_PAID` | 409 | |
| `SELLER_ORDER_NOT_SHIPPED` | 409 | |
| `ORDER_ITEM_NOT_DELIVERED` | 409 | |
| `ORDER_ITEM_ALREADY_CONFIRMED` | 409 | |
| `FEE_RATE_START_IN_PAST` | 409 | |
| `FEE_RATE_LARGE_CHANGE` | 409 | |
| `FEE_RATE_START_DUPLICATED` | 409 | 같은 카테고리·같은 시작 시각의 요율이 있음 (`uk_fee_rate_active`) |
| `SETTLEMENT_NOT_PAYABLE` | 409 | 지급할 금액(0원 초과)이 없는 정산. 2차 확정 배치의 실패 기록에만 쓰임, P2 이월 도입 때 없어짐 (11-2) |
| `PG_APPROVAL_FAILED` | 502 | |
| `PG_TIMEOUT` | 502 | |
| `LOGIN_ID_DUPLICATED` | 409 | |
| `IMAGE_NOT_FOUND` | 404 | |
| `IMAGE_TOO_LARGE` | 400 | |
| `IMAGE_TYPE_NOT_ALLOWED` | 400 | |
| `DEMO_PRODUCT_LIMIT` | 409 | 데모 판매자 상품 20개 초과 (S-10) |
| `DEMO_PRODUCT_PROTECTED` | 409 | 데모 기본 상품은 삭제·판매 중지할 수 없음 (S-10) |
| `TOO_MANY_LOGIN_ATTEMPTS` | 429 | 로그인 실패가 많아 잠시 막힘 (S-02) |
| `TOO_MANY_REQUESTS` | 429 | IP별 요청 수 초과 (S-02) |

P2·P3 에러 코드는 해당 기능을 만들 때 추가합니다.

---

## 6. 확인이 필요한 것

| 항목 | 내용 | 확인 시점 |
|---|---|---|
| 프론트·백엔드 도메인 | 쿠키가 막히지 않도록 Vercel rewrite로 같은 도메인처럼 쓸 수 있는지 | 걷는 뼈대 |
| 외부 공개 범위 (S-04) | 외부에는 프론트, `/api`, `/images`, 카카오 콜백만 공개. Actuator는 관리 포트로 분리, Grafana·모의 은행·MySQL은 외부 포트를 열지 않음 (방향은 추천안으로, 적용은 배포 때) | 첫 배포 |
| 프론트 배포 방식 (S-07) | (가) Vercel rewrite / (나) 프론트도 Oracle 서버의 Caddy에서 제공 | 프론트·백엔드 완성 후 첫 배포 |
| ~~Toss 거래 조회~~ | ✅ 2026-11-30 확인 완료. 거래 조회·단건 조회는 테스트 환경에서 됨, 정산 조회는 빈 목록 → 가짜 데이터로 검증 (POL-25) | 완료 |
| ~~이미지 저장소~~ | ✅ 2026-12-08 서버 디스크 + 앱이 내려줌 (8-2). `ImageStorage` 인터페이스로 나눠 두어 오브젝트 스토리지로 옮길 수 있음 | 완료 |