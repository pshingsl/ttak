# 프로젝트 안내 (AI 작업용)

**ttak**: 오픈마켓 판매자 정산 시스템입니다. 패키지는 `com.ttak`, 설정 키 앞부분은 `ttak`입니다. 코드를 쓰거나 고치기 전에 아래 문서를 기준으로 삼습니다.

- 정책: `docs/policies.md` (POL-xx)
- 요구사항: `docs/requirements.md` (FR-xxx)
- 코드 작성 규칙: `docs/conventions.md`
- 기술 스택과 버전: `docs/tech-stack.md`

## 기술 스택

Java 21, Spring Boot 4.1.3, Spring Batch 6.0, MyBatis Starter 4.1.0, MySQL 8.0.42, Flyway,
Spring Security(jjwt 0.12.5 + 직접 만든 JwtFilter, 카카오 OAuth), JUnit 6, Testcontainers 2.x,
React 19 + TypeScript + Vite, MUI, Zustand, axios, Docker Compose, Prometheus, Grafana

JPA는 쓰지 않습니다. DB 접근은 MyBatis XML 매퍼로만 합니다.
`docs/tech-stack.md`에 없는 라이브러리는 추가하기 전에 질문합니다. 버전은 문서에 적힌 것만 씁니다.

## Spring Boot 4 주의 (옛날 예제 방식으로 쓰지 말 것)

- 배치 스타터는 `spring-boot-starter-batch-jdbc`. `-batch`만 쓰면 실행 이력이 DB에 남지 않는다
- `JobLauncher`를 쓰지 않는다. 실행은 `JobOperator`, 이력 조회는 `JobRepository`
- Jackson 3(`tools.jackson` 패키지). `com.fasterxml.jackson.databind`를 import하지 않는다
- JUnit 6(`org.junit.jupiter`). JUnit 4를 쓰지 않는다
- Testcontainers 모듈은 `testcontainers-mysql`처럼 접두사가 붙은 이름
- 웹 스타터는 `spring-boot-starter-webmvc`
- Flyway는 `spring-boot-starter-flyway`와 `flyway-mysql`을 함께 쓴다. 적용된 마이그레이션 파일은 고치지 않고 새 파일을 추가한다

## 🔴 절대 규칙

- 설정 파일(`application*.yml`)에 비밀값을 쓰지 않는다. `${DB_URL}`처럼 환경변수로만 받고, 기본값을 넣지 않는다
- `.env` 파일, 개인정보, 민감한 정보는 GitHub에 절대 올리지 않는다 (코드, 문서, 이슈, 커밋 메시지, 로그, 스크린샷 모두)
- 테스트·데모 데이터에는 가짜 값만 쓴다
- 비밀값이 필요한 코드를 만들면 `.env.example`에 키 이름만 추가하고, 실제 값은 사용자에게 직접 넣으라고 안내한다

## 반드시 지킬 것

- 금액은 `long`(원), 요율은 1% = 100인 정수. `double`을 쓰지 않는다
- 현재 시각은 주입받은 `Clock`으로만 구한다. 시간대는 `Asia/Seoul`
- 기간은 `[시작, 끝)`. SQL에서 `BETWEEN`을 쓰지 않는다
- 패키지는 기능별 → `controller`, `service`, `domain`, `mapper`, `dto` (필요하면 `client`, `batch`)
- 규칙은 `domain` 패키지의 객체 안에 둔다. `domain`은 Spring·MyBatis를 모른다. setter로 상태를 바꾸지 않는다
- `controller`는 `mapper`를 직접 부르지 않는다. 다른 기능의 `mapper`도 직접 쓰지 않고 그 기능의 `service`를 부른다
- 외부 API(Toss, 모의 은행) 호출은 트랜잭션 밖에서, 제한 시간을 두고 한다
- MyBatis는 `#{}`만 쓴다. 상태 변경 UPDATE는 현재 상태를 조건에 넣고 바뀐 행 수를 확인한다
- 예외 객체를 만들면 반드시 `throw`한다
- 계좌번호, 토큰은 로그에 남기지 않는다
- 비밀값은 `${환경변수}`로만 쓰고 기본값을 넣지 않는다. `VITE_` 변수에 비밀값을 넣지 않는다
- 정책에 나오는 숫자는 코드에 직접 쓰지 않고 `@ConfigurationProperties`로 받는다
- 배치 Job 안에서 현재 시각을 구하지 않는다. 기간·날짜는 실행 인자로 받는다
- 처리하면 결과가 바뀌는 조건으로 `OFFSET` 페이지 읽기를 하지 않는다. 마지막 키 다음부터 읽는다
- 적용된 Flyway 파일은 고치지 않는다. `SELECT *`를 쓰지 않는다
- 완료 기준은 `docs/conventions.md` 19장
- 금액 계산은 `Money` 메서드로만. `value()`는 DB 저장·응답 DTO로 내보낼 때만 꺼낸다. DTO의 금액은 `long`
- 계좌번호 암호화는 `AccountNumberCipher` 하나에서만, IV는 매번 `SecureRandom`으로 새로, 저장 형식은 `[버전][IV][암호문+태그]` (`conventions.md` 20장)
- 계좌번호는 `AccountNumber` 타입으로 감싸고 `toString()`은 가린 값. DTO를 통째로 로그에 남기지 않는다. DB 예외의 원본 메시지를 로그에 남기지 않는다 (`conventions.md` 10장)
- 사용자에게 로그를 보여달라고 할 때는 키와 토큰을 가려서 달라고 안내한다

## 작업 방식

- 한 번에 하나의 요구사항(FR-ID)만 작업한다
- 돈 계산, 상태 전이, 멱등 처리는 테스트를 먼저 쓰고 구현한다
- 정책에 없는 상황을 발견하면 임의로 정하지 말고 질문한다
- 커밋 메시지는 `타입: 내용 (FR·POL ID) #이슈번호` 형식
- 코드 작성은 `dev`에서 만든 작업 브랜치(`feature/FR-xxx-설명` 등)에서만 한다. **`main`과 `dev`에 직접 커밋하지 않는다**
- 작업을 시작할 때 현재 브랜치를 확인하고, `main`이나 `dev`라면 작업 브랜치를 먼저 만든다
- 푸시와 PR 생성은 사용자가 요청할 때만 한다. PR의 base는 `dev` (`hotfix`만 `main`)
- 코드 묶음을 작성할 때는 마지막에 "약점과 대안" 절을 함께 쓴다. 약점마다 구체적인 장면, 대안 2개 이상과 장단점, 추천, 지금 고칠지·언제 고칠지를 적는다.