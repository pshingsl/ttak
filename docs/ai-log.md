# AI 사용 기록

AI가 틀린 코드나 판단을 냈고, 그걸 테스트나 검토로 잡은 경우만 남깁니다. (`docs/conventions.md` 13장)
AI가 낸 결과를 그대로 쓰지 않고 검증했다는 기록입니다.

| 날짜 | 이슈 | AI가 낸 것 | 무엇이 틀렸나 | 어떻게 잡았나 |
|---|---|---|---|---|
| 2026-11-28 | 설계 재검토 | S-01 Toss 조회 결과 검증의 위험도를 🔴로 평가 | 유니크 제약과 저장 순서 때문에 실제로는 뚫기 어려움. 위험을 과대평가 | 공격 시나리오를 다시 따져보다 발견, 🟡로 정정 (`docs/reviews/design-review-01.md`) |
| 2026-12-01 | #3 뼈대 | Gradle 테스트 실패(`EOFException`)의 원인을 IntelliJ와 Gradle 버전 차이로 추정 | IntelliJ 없이 실행해도 실패. 실제 원인은 남아 있던 깨진 테스트 결과 파일 | PowerShell에서 따로 실행해 비교, `build` 삭제 후 통과 |
| 2026-12-01 | #3 뼈대 | 보안 설정이 없으면 `/actuator/health`가 401일 것이라고 안내 | Spring Boot 기본 보안 설정은 health를 공개함. 실제로는 200 | 직접 호출해서 확인, `/actuator/prometheus`가 401인 것으로 보안은 확인 |
| 2026-12-03 | #5 공통 기반 | 다른 패키지(`common.mybatis`)의 통합 테스트에서 `com.ttak.TestcontainersConfiguration`을 import하는 코드 | Initializr가 만든 이 클래스는 `public`이 아니라서 다른 패키지에서 쓸 수 없음. 접근 제한자를 확인하지 않음 | 테스트 실패 원인을 직접 찾아 `public` 추가. 다시 지워서 컴파일 오류가 나는 것으로 원인 확인 |
