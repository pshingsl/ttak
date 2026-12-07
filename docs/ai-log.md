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
