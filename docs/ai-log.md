# AI 사용 기록

AI가 틀린 코드나 판단을 냈고, 그걸 테스트나 검토로 잡은 경우만 남깁니다. (`docs/conventions.md` 13장)
AI가 낸 결과를 그대로 쓰지 않고 검증했다는 기록입니다.

| 날짜 | 이슈 | AI가 낸 것 | 무엇이 틀렸나 | 어떻게 잡았나 |
|---|---|---|---|---|
| 2026-11-28 | 설계 재검토 | S-01 Toss 조회 결과 검증의 위험도를 🔴로 평가 | 유니크 제약과 저장 순서 때문에 실제로는 뚫기 어려움. 위험을 과대평가 | 공격 시나리오를 다시 따져보다 발견, 🟡로 정정 (`docs/reviews/design-review-01.md`) |
| 2026-12-01 | #3 뼈대 | Gradle 테스트 실패(`EOFException`)의 원인을 IntelliJ와 Gradle 버전 차이로 추정 | IntelliJ 없이 실행해도 실패. 실제 원인은 남아 있던 깨진 테스트 결과 파일 | PowerShell에서 따로 실행해 비교, `build` 삭제 후 통과 |
| 2026-12-01 | #3 뼈대 | 보안 설정이 없으면 `/actuator/health`가 401일 것이라고 안내 | Spring Boot 기본 보안 설정은 health를 공개함. 실제로는 200 | 직접 호출해서 확인, `/actuator/prometheus`가 401인 것으로 보안은 확인 |
| 2026-12-03 | #5 공통 기반 | 다른 패키지(`common.mybatis`)의 통합 테스트에서 `com.ttak.TestcontainersConfiguration`을 import하는 코드 | Initializr가 만든 이 클래스는 `public`이 아니라서 다른 패키지에서 쓸 수 없음. 접근 제한자를 확인하지 않음 | 테스트 실패 원인을 직접 찾아 `public` 추가. 다시 지워서 컴파일 오류가 나는 것으로 원인 확인 |
| 2026-12-03 | #5 공통 기반 | `ErrorCode` 상태 테스트를 API 명세 1.4 표의 6개(400, 401, 403, 404, 409, 500)로 좁히자고 제안 | 1.4 표에도 502가 있었고, 명세 5장에서는 429(로그인 제한)도 씀. 1.4 표만 일부 보고 5장을 확인하지 않음. 그대로 적용했으면 #6에서 테스트가 실패 | "400~500 범위면 되지 않나"라는 질문을 검토하며 5장을 대조해 발견. 1.4 표에 빠져 있던 429 추가 |
| 2026-12-04 | #6 인증 | 서버를 `STATELESS`로 만들었으니 카카오 로그인이 돌아오는 순간 실패한다고 안내 (설계 재검토 S-13도 같은 내용) | `STATELESS`는 로그인 상태 저장을 끄는 설정이고, `state` 기본 저장소는 직접 세션을 만들어 저장함. "실패"가 아니라 "로그인하는 동안 세션이 생김"이 정확함 | 선택지를 정리하며 공식 문서의 `STATELESS` 설명을 확인해 발견. S-13 정정, ADR 0002, V-08에서 실행으로 확인 예정 |
| 2026-12-07 | #6 인증 | `SignupServiceTest`에서 가짜 매퍼(Mock)로 `insert`를 확인하는 테스트 | 진짜 MyBatis는 INSERT 후 `memberId`를 채우지만 Mock은 채우지 않음. 서비스가 `SignupResponse(long)`로 바꿀 때 `null`이 언박싱되어 NPE | GitHub Actions에서 실패. Mock이 `insert`를 받으면 `ReflectionTestUtils`로 ID를 채우게 고침 |
| 2026-12-08 | #6 인증 | 위 NPE를 고치려고 `ReflectionTestUtils.setField(invocation.getArgument(0), ...)` | `getArgument`는 받는 쪽 타입을 따르는 제네릭 메서드라, 자바가 오버로드 중 더 구체적인 `setField(Class, ...)`를 골라 실행 중 `ClassCastException` | 내 PC에서 테스트를 돌려 발견. `Member` 변수로 먼저 받아 타입을 고정 |
| 2026-12-08 | #6 인증 | 6-7에서 `/api/me` 컨트롤러를 만들면서 `JwtAuthenticationFilterTest`를 같이 고치지 않음 | 그 테스트는 "컨트롤러가 없어서 404"에 기대고 있었음. 없는 회원 1번의 토큰이라 서비스가 401을 내서 "보안에서 막힘"으로 읽힘 | 테스트를 돌려서 발견. 진짜 회원을 만들고 200을 기대하도록 고침 |
| 2026-12-08 | #6 인증 | `MemberServiceTest`에서 `Member.signUpWithLoginId()`로 만든 회원을 조회 결과로 씀 | 저장 전이라 `memberId`가 null이고, `MeResponse`의 `long`에 넣다가 NPE. 12/7과 같은 종류의 실수 | 테스트 실패로 발견. mock으로 "DB에서 읽은 회원"을 흉내 냄 |
| 2026-12-08 | #6 인증 | api.md 변경 이력 예시에 0.6 줄을 `(기존 내용 그대로)`로 줄여서 보여 줌 | 안내 문구가 실제 문서에 그대로 들어가 0.6 내용이 지워짐 | 푸시 검토에서 발견. Git 이력에서 되살림. 예시에는 줄인 내용을 넣지 않기로 함 |
| 2026-12-08 | #6 인증 | 누락 검토에서 파일 목록만 대조하고 "코드와 테스트는 빠진 게 없다"고 답함 | `application.yml`의 `cookie-secure`가 `false`, `forward-headers-strategy`가 없음, local의 `cookie-secure` 없음. 둘은 배포 시 보안 문제 | 사용자가 다시 요청해서 설정 값까지 대조해 발견. 배포 값을 확인하는 `DeployConfigPolicyTest` 추가 |
| 2026-12-08 | #6 인증 | 6-4, 6-5c에서 `AdminAuthService`, `Admin`, `RefreshTokenProperties`, 응답 `toString()` 가리기의 테스트를 만들지 않음 | 관리자 잠금 키 `"admin:"`을 지워도 테스트가 통과하는 상태였음 | 전체 검사에서 "테스트가 없는 main 클래스"를 찾아 발견. 테스트 17개 추가 (#51) |
| 2026-12-08 | #7 판매자 | `SellerProfileControllerTest.stopTakesEffectImmediately`: 판매 중지를 `JdbcTemplate`으로 바꾸고 같은 토큰이 403이 될 것이라고 함 | `@Transactional` 테스트는 MyBatis 세션 하나를 쓰고, 1차 캐시(기본 `SESSION`)가 앞의 `APPROVED` 조회 결과를 돌려줌. 실행해 보지 않고 통과한다고 단정 | 테스트 실패로 발견. `local-cache-scope: statement`로 바꾸고 테스트는 그대로 둠 (트러블슈팅 문서, conventions 7장) |
| 2026-12-08 | #8 상품 | `ProductServiceTest`(8-3): Mock `productMapper.insert` 뒤에 서비스가 `product.getProductId()`를 `long`으로 씀 | Mock은 ID를 채우지 않아 언박싱 NPE. 12/7 `SignupServiceTest`, 12/8 `MemberServiceTest`와 같은 종류의 세 번째 실수. 위험을 알면서 경고만 하고 고치지 않은 채 줌 | 테스트 실패로 발견. `willAnswer`로 `Product` 변수에 받아 ID를 채움(12/8 `ClassCastException` 방지). 앞으로 Mock `insert` 뒤에 ID를 쓰는 테스트는 처음부터 이렇게 줌 |
|2026-12-09, 9-1 OrderTablesTest: 65자 주문번호가 CHECK에서 막힌다고 보고 테스트를 썼는데, 실제로는 VARCHAR(64) 칸 길이가 먼저 막았다. MySQL strict 모드는 칸 길이 → CHECK 순서로 검사한다. 테스트의 기대 메시지를 칸 이름으로 바꾸고, 6자·64자 통과 경계값을 추가했다.|
| 2026-12-10 | 9-7 | 요청 DTO의 `boolean` 칸을 안 보내면 400(fields 없음). Jackson 3은 `FAIL_ON_NULL_FOR_PRIMITIVES`가 기본으로 켜짐 (Jackson 2는 false로 채움). AI가 Jackson 2 기준으로 "안 보내면 false"라고 설명함 → `Boolean` + 생성자에서 null을 false로, 테스트로 고정 |
| 2026-12-10 | #10 10-0 | V9 `ck_settlement_item_fee_rate`를 `item_type IN ('SALE', …) AND fee_rate_bps BETWEEN 1 AND 10000`으로 씀 | NULL이면 `BETWEEN`이 "알 수 없음"이 되고, CHECK는 거짓일 때만 막아서 요율 없는 판매 항목이 저장됨 | `SettlementItemTablesTest.feeRateOnlyForSale` 실패로 발견. `IS NOT NULL` 추가, 0·10001 경계값 테스트 추가, conventions 18장에 규칙 |
| 2026-12-11 | #10 10-3 | `SellerOrderDeliverControllerTest`: `setUp`에서 시계를 맞추지 않고 토큰을 만든 뒤, 테스트에서 `clock.reset`·`advance(1일)` | `JwtProvider`가 테스트 시계로 만료(30분)를 계산해서 401. 공유 `TestClock`이라 결과가 테스트 순서에 따라 달라짐 | 테스트 2개 실패로 발견. 토큰을 요청마다 지금 시계로 만들고, `setUp`에서 시계를 먼저 맞춤 |
| 2026-12-14 | #11 11-0 | V10 `ck_settlement_hold_reason`을 `status = 'HELD' AND hold_reason IN (...)`으로 씀 | 10-0과 같은 NULL 함정(`NULL IN (...)`은 알 수 없음 → CHECK 통과). 규칙을 문서에 넣은 뒤에도 다시 나옴 | `SettlementTablesTest.holdReasonOnlyWhenHeld` 실패로 발견. `IS NOT NULL` 추가, conventions 18장에 연산자 목록과 PR 점검표 규칙 |