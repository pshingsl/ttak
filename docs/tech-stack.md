# 기술 스택과 버전

이 프로젝트에서 쓰는 기술, 버전, 그리고 고른 이유를 적습니다.
버전을 바꾸면 맨 아래 변경 이력에 남깁니다.

---

## 1. 버전을 정한 기준

1. **지금 쓰고 있는 버전을 우선한다.** 새로 익힐 것을 줄이고, 시간은 정산 로직에 쓴다.
2. **새로 정해야 하면 안정 버전 중 최신을 쓰되, 막 나온 `.0`은 피한다.**
3. **지원 기간이 프로젝트와 면접 기간을 덮어야 한다.** 예외를 둘 때는 이유와 대책을 적는다. (MySQL)
4. **버전은 정확히 고정하고, 프로젝트 중간에는 올리지 않는다.** 보안 패치(마지막 자리)만 올린다.
   중간에 올리면 문제가 생겼을 때 버전 탓인지 내 코드 탓인지 구분할 수 없다.
5. Docker 이미지는 `latest`를 쓰지 않고 버전 태그로 고정한다.

---

## 2. 백엔드

| 기술 | 버전 | 이유 |
|---|---|---|
| Java | **21** | Ticksy와 같은 버전. 언어 버전까지 바꿀 이유가 없음 |
| Spring Boot | **4.1.3** | 4.0은 2026-12-31에 무상 지원 종료. 4.2.0은 막 나온 `.0`이고 MyBatis Starter가 아직 대응하지 않음. 4.1은 2027-07-31까지 지원 |
| Spring Batch | 6.0.x (Spring Boot가 관리) | 정산 배치 |
| MyBatis Spring Boot Starter | **4.1.0** | Spring Boot 4.1에 맞춰 나온 버전. **start.spring.io는 MyBatis를 Spring Boot 4.0.x에만 연결해 두어서(2026-11-30 기준), 프로젝트를 만든 뒤 `build.gradle`에 직접 추가** |
| Gradle | **9.9.3** | start.spring.io가 넣어준 Wrapper 버전 (2026-11-30 생성). Groovy DSL |
| MySQL | **8.0.42** | 아래 2.1 참고 |
| Flyway | Spring Boot가 관리 | 아래 2.2 참고 |
| jjwt | **0.12.5** | Ticksy와 같은 방식(jjwt + 직접 만든 `JwtFilter`) |
| spring-dotenv | **5.1.0** | Ticksy와 같은 방식. 비밀값을 `.env`에 두고 Git에 올리지 않음 |
| Spring Configuration Processor | Spring Boot가 관리 | `ttak.*` 설정 키를 yml에서 자동 완성하고 오타를 잡아줌. 컴파일할 때만 쓰고 실행 파일에는 들어가지 않음 |
| Lombok | Spring Boot가 관리 | `@Getter`, `@RequiredArgsConstructor`만 쓴다. `@Setter`, `@Data`는 쓰지 않는다 (setter로 상태 변경 금지) |
| Bucket4j (`bucket4j_jdk17-core`) | **8.23.0** | 인증 API의 IP별 요청 수 제한(1분 20회, S-02). 토큰 버킷 방식이라 시간 계산을 직접 짜지 않음. 아래 2.4 참고 |
| Caffeine | Spring Boot가 관리 | 로그인 실패 횟수(아이디+IP 5회, 15분)와 IP별 버킷을 메모리에 보관. 개수 상한과 자동 삭제가 있어 메모리가 무한히 늘지 않음 |

### Spring Boot 스타터

| 스타터 | 용도 |
|---|---|
| `spring-boot-starter-webmvc` | REST API |
| `spring-boot-starter-security` | 인증·인가 |
| `spring-boot-starter-security-oauth2-client` | 카카오 로그인 (스타터 이름은 프로젝트 생성 시 확인) |
| `spring-boot-starter-validation` | 요청값 검증 |
| `spring-boot-starter-batch-jdbc` | **배치. `-batch`가 아니라 `-batch-jdbc`** (아래 2.3 참고) |
| `spring-boot-starter-flyway` + `flyway-mysql` | DB 스키마 버전 관리. 둘 다 넣어야 함 |
| `spring-boot-starter-actuator` + `micrometer-registry-prometheus` | 모니터링 지표 |
| `mybatis-spring-boot-starter` | DB 접근 |
| `mysql-connector-j` | MySQL 드라이버 |

### build.gradle 의존성 (P1)

위 표를 `build.gradle`로 옮기면 아래와 같다. 버전이 없는 줄은 Spring Boot가 버전을 관리한다.
스타터(`spring-boot-starter-*`)가 아닌 것(MyBatis, jjwt, Lombok 등)도 함께 들어간다.
**2026-11-30 start.spring.io로 생성한 결과에 맞춰 고침.** 스타터 이름은 생성된 `build.gradle`에서 확인함

```groovy
dependencies {
    // 웹, 보안, 검증
    implementation 'org.springframework.boot:spring-boot-starter-webmvc'
    implementation 'org.springframework.boot:spring-boot-starter-security'
    implementation 'org.springframework.boot:spring-boot-starter-security-oauth2-client'
    implementation 'org.springframework.boot:spring-boot-starter-validation'

    // DB, 배치
    implementation 'org.mybatis.spring.boot:mybatis-spring-boot-starter:4.1.0'
    implementation 'org.springframework.boot:spring-boot-starter-batch-jdbc'
    implementation 'org.springframework.boot:spring-boot-starter-flyway'
    implementation 'org.flywaydb:flyway-mysql'
    runtimeOnly 'com.mysql:mysql-connector-j'

    // 모니터링
    implementation 'org.springframework.boot:spring-boot-starter-actuator'
    runtimeOnly 'io.micrometer:micrometer-registry-prometheus'

    // JWT (Ticksy와 같음)
    implementation 'io.jsonwebtoken:jjwt-api:0.12.5'
    runtimeOnly 'io.jsonwebtoken:jjwt-impl:0.12.5'
    runtimeOnly 'io.jsonwebtoken:jjwt-jackson:0.12.5'

    // .env 읽기 (Ticksy와 같음)
    implementation 'me.paulschwarz:spring-dotenv:5.1.0'

    // @ConfigurationProperties 자동 완성 (컴파일할 때만)
    annotationProcessor 'org.springframework.boot:spring-boot-configuration-processor'

    // Lombok: 스타터가 아닌 별도 라이브러리. 컴파일할 때만 필요해서 compileOnly + annotationProcessor
    compileOnly 'org.projectlombok:lombok'
    annotationProcessor 'org.projectlombok:lombok'

    // 테스트 (Spring Boot 4는 기능별 테스트 스타터)
    testImplementation 'org.springframework.boot:spring-boot-starter-webmvc-test'
    testImplementation 'org.springframework.boot:spring-boot-starter-security-test'
    testImplementation 'org.springframework.boot:spring-boot-starter-security-oauth2-client-test'
    testImplementation 'org.springframework.boot:spring-boot-starter-validation-test'
    testImplementation 'org.springframework.boot:spring-boot-starter-batch-jdbc-test'
    testImplementation 'org.springframework.boot:spring-boot-starter-flyway-test'
    testImplementation 'org.mybatis.spring.boot:mybatis-spring-boot-starter-test:4.1.0'
    testImplementation 'org.springframework.boot:spring-boot-testcontainers'
    testImplementation 'org.testcontainers:testcontainers-junit-jupiter'
    testImplementation 'org.testcontainers:testcontainers-mysql'
    testCompileOnly 'org.projectlombok:lombok'
    testAnnotationProcessor 'org.projectlombok:lombok'
    testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
}
```

### 테스트

| 기술 | 비고 |
|---|---|
| `spring-boot-starter-test` | JUnit 6, AssertJ, Mockito |
| `spring-security-test` | 인증이 필요한 API 테스트 |
| `mybatis-spring-boot-starter-test` 4.1.0 | 매퍼 테스트 |
| `spring-boot-testcontainers` + `testcontainers-mysql` | 실제 MySQL로 테스트. 이미지는 `mysql:8.0.42` |

Testcontainers 2.x부터 모듈 이름 앞에 `testcontainers-`가 붙는다. (`org.testcontainers:mysql` → `org.testcontainers:testcontainers-mysql`)

### P2에 추가

| 기술 | 용도 | 비고 |
|---|---|---|
| springdoc-openapi | Swagger 화면 | Ticksy에서 3.0.3을 Spring Boot 4.0으로 사용. 4.1 지원 버전은 추가할 때 확인 |
| JaCoCo | 테스트 커버리지 | NFR-MNT-03 |
| WireMock | Toss 응답을 흉내 내는 테스트 | **9-4에서는 추가하지 않음.** 요청·응답 분류는 `MockRestServiceServer`(spring-test), 실제 제한 시간은 JDK 내장 `HttpServer`로 확인. 대사(#12)처럼 여러 응답을 차례로 흉내 내야 하면 그때 Spring Boot 4.1 지원 확인 후 추가 |
| Apache POI | 엑셀 다운로드 | FR-STL-11 |

### 2.1 MySQL 8.0.42를 고른 이유

- **선택 이유**: 이미 로컬에 설치해 쓰고 있는 버전이라 환경 구성과 학습 부담이 가장 적다.
- **알고 있는 위험**: MySQL 8.0은 2026년 4월(8.0.46)에 지원이 끝나 보안 패치를 더 받을 수 없다.
- **위험 줄이기**: 배포 서버에서 DB 포트(3306)를 외부에 열지 않는다. Docker 내부 네트워크에서 앱만 접근한다.
- **버전 맞추기**: 로컬, 테스트(Testcontainers), 배포 서버 모두 8.0.42를 쓴다.
- **향후 과제**: 8.4 LTS로 올리는 절차를 별도 문서로 정리한다.
- ERD에서 쓰는 기능(CHECK 제약, 생성 컬럼을 이용한 부분 유니크, `utf8mb4_0900_ai_ci`)은 모두 8.0.42에서 동작한다.

### 2.2 Flyway를 넣은 이유

- 설계 단계에서 ERD가 이미 5번 바뀌었다. 개발 중에도 바뀔 텐데, `schema.sql` 하나로 관리하면 로컬, 테스트, 서버의 DB가 서로 달라지기 쉽다.
- Ticksy에서 `data.sql`이 서버를 켤 때마다 다시 실행되는 문제를 겪었다. Flyway는 이미 적용한 변경을 DB에 기록해서 두 번 실행하지 않는다.
- 파일 이름 규칙: `V1__create_member.sql`처럼 `V번호__설명.sql`. **한 번 적용한 파일은 고치지 않고, 새 파일을 추가한다.**
- **Spring Batch 메타 테이블도 Flyway 파일로 만든다.** (`spring.batch.jdbc.initialize-schema: never`)
  Spring Batch가 제공하는 MySQL용 생성 SQL을 첫 마이그레이션 파일에 넣는다. 테이블을 만드는 주체를 Flyway 하나로 두기 위해서다. (V-04에서 확인)
- 데모 계정 데이터(FR-AUTH-07)는 스키마와 섞지 않고 `db/seed/`에 따로 둔다. (`conventions.md` 18장)

### 2.3 Spring Boot 4에서 주의할 것

인터넷 예제나 AI가 만든 코드는 Spring Boot 3 방식인 경우가 많다. 아래는 그대로 쓰면 안 된다.

| 주의할 것 | 내용 |
|---|---|
| **배치 실행 이력이 저장되지 않음** | `spring-boot-starter-batch`만 쓰면 이력을 메모리에만 두는 저장소가 쓰인다. 오류 없이 재시작과 실행 이력(POL-28, 29)만 조용히 동작하지 않는다. **`spring-boot-starter-batch-jdbc`를 쓴다** |
| `JobLauncher`는 쓰지 않음 | 지원 중단 예정. 배치 실행은 `JobOperator`, 이력 조회는 `JobRepository`를 쓴다 |
| JSON 라이브러리가 Jackson 3 | 패키지가 `tools.jackson`으로 바뀌었다. 예제의 `com.fasterxml.jackson` import를 그대로 쓰지 않는다. (어노테이션은 예외가 있으니 컴파일 결과로 확인) |
| 테스트는 JUnit 6 | JUnit 4(`org.junit.Test`)를 쓰지 않는다 |
| Testcontainers 2.x | 모듈 이름에 `testcontainers-` 접두사 |
| 스타터 이름 변경 | `spring-boot-starter-web`이 아니라 `spring-boot-starter-webmvc` |

### 2.4 요청 수 제한을 Bucket4j + Caffeine으로 정한 이유 (#6)

| 선택지 | 판단 |
|---|---|
| Caffeine만 | IP별 1분 20회를 `expireAfterWrite`로 만들면, 횟수를 올릴 때마다 1분을 다시 세서 50초마다 요청하는 정상 사용자가 17분 뒤 막힘. 막으려면 `Expiry`를 직접 구현해야 하고, 고정 창이라 경계에서 2초에 40번까지 통과함 |
| **Bucket4j + Caffeine (선택)** | 시간 계산은 Bucket4j의 토큰 버킷이 하고, Caffeine은 버킷과 실패 횟수를 보관하고 상한을 넘으면 지움. 추가 의존성 1개(다른 라이브러리에 의존하지 않음) |
| 직접 구현 (`ConcurrentHashMap`) | 스스로 지우지 않아서, 아이디를 바꿔 가며 보내는 공격에 메모리가 계속 늘어남 |
| Resilience4j `RateLimiter` | 서버 전체에 하나를 거는 도구라 "IP마다 20회"에 맞지 않음 |

로그인 실패(아이디+IP 5회 → 15분)는 "마지막 실패로부터 15분"이라 Caffeine의 `expireAfterWrite`가 원하는 동작 그대로라서 Caffeine만 씁니다.

**한계**: 기록은 앱 메모리에 있어서 재시작하면 지워지고(API 4.1에서 받아들임), 개수 상한을 넘으면 오래된 기록부터 지워집니다.
IP를 아주 많이 쓰는 공격이면 잠긴 기록이 밀려나 잠금이 풀릴 수 있지만, IP 하나로는 1분에 20개까지만 만들 수 있어 서버 1대 규모에서는 받아들입니다.

---

### 백엔드에 넣지 않은 것

| 기술 | 넣지 않은 이유 |
|---|---|
| Spring Boot Docker Compose Support | 서버를 켤 때 `docker-compose.yml`을 자동으로 띄워줌. 로컬 DB는 설치된 MySQL 8.0.42를 쓰고 테스트는 Testcontainers를 써서 필요 없음. 넣으면 로컬 MySQL과 포트가 겹칠 수 있음 |
| Spring Boot Admin (Server) | 앱 상태와 설정을 보여주는 관리 화면을 서버에 띄움. 운영 정보를 외부에 열지 않기로 한 S-04와 어긋나고, 모니터링은 Prometheus·Grafana로 함 |
| Spring Boot DevTools | 코드를 바꾸면 서버를 자동으로 다시 켬. 배치와 스케줄러가 재시작마다 다시 등록돼 헷갈릴 수 있음 |
| Spring Batch (JDBC 아닌 것) | 실행 이력이 DB에 남지 않음 (2.3). **반드시 Spring Batch JDBC** |

---

## 3. 프론트엔드

프론트는 이 프로젝트의 평가 대상이 아니다. **새로 배우는 시간을 최소로** 하는 것을 기준으로, Ticksy에서 쓴 조합을 그대로 쓴다.
빌드 도구만 바뀐다. Ticksy에서 쓴 Create React App은 지원이 중단됐기 때문에 Vite로 간다.

| 기술 | 버전 | 이유 |
|---|---|---|
| Node.js | **22.15.0** | 지금 쓰는 버전. Vite 8의 조건(22.12 이상)을 만족. 2027년 4월까지 지원 |
| npm | **10.9.2** | 지금 쓰는 버전 |
| Vite | **8.4.4** | `create-vite@9.4.1`의 `react-ts` 템플릿으로 생성 (F-0) |
| React, React DOM | **19.3.1** | Ticksy와 같음 |
| TypeScript | **6.0.3** | 템플릿 기본값은 7.0(Go로 새로 짠 컴파일러, 2026-07 첫 주버전)이지만, IntelliJ 지원이 안정적인 기존 컴파일러의 마지막 주버전으로 (F-0 결정). `strict` 모드 사용 |
| React Router | **7.18.8** | Ticksy와 같은 7.x의 마지막 (최신은 8.x. 새로 배우는 시간을 줄이려고 7 유지) |
| **MUI** (`@mui/material`, `@mui/icons-material`) | **9.6.0** | Ticksy와 같음. `@emotion/react` 11.14.0, `@emotion/styled` 11.14.1. **9부터 `Stack` 등의 시스템 속성(`alignItems=` 등)이 빠져 `sx`로 씀**. 관리자 표는 무료인 MUI X Data Grid(정렬, 필터, 페이지 나누기)를 쓴다 (V-09) |
| **Zustand** | **5.1.0** | Ticksy와 같음. 로그인 정보처럼 화면에만 있는 상태 |
| axios | **1.22.0** | Ticksy와 같음. API 호출은 `src/api/`에 모은다 |
| dayjs | **1.11.23** | Ticksy와 같음. 날짜 표시 |
| Toss Payments SDK | **2.11.0** (`@tosspayments/tosspayments-sdk`) | 결제창 (SDK v2, API 개별 연동 키 `test_ck`/`test_sk`, V-13과 같은 방식). 의존 패키지 없음, MIT. npm 패키지는 불러오기만 하고 결제 코드는 실행할 때 `js.tosspayments.com/v2/standard`에서 받는다 (F-1-4 결정) |
| Vitest | **5.1.2** | 테스트 (핵심 로직·화면만). 순수 로직(`.test.ts`)은 `environment: node`, 화면(`.test.tsx`)은 파일 첫 줄 `// @vitest-environment jsdom` |
| 카카오(다음) 우편번호 서비스 | 버전 없음 (`t1.kakaocdn.net/.../postcode.v2.js`) | 배송지 주소 검색 (2026-12-23 결정). 무료, 키 없음. npm 라이브러리 없이 스크립트 태그만 넣는다. 카카오가 버전 고정 파일을 주지 않아 실행할 때마다 최신을 받는다. 옛 주소 `daumcdn.net`은 카카오가 리소스 제공을 끝내는 중이라 쓰지 않는다 |
| @testing-library/react | **16.3.3** | 화면 테스트 (F-1-4 결정). React 19 지원(peer `^18 \|\| ^19`), `@testing-library/dom ^10` 필요 |
| @testing-library/dom | **10.4.2** | 위의 peer |
| jsdom | **29.1.1** | 화면 테스트용 가짜 브라우저. **최신 30·31은 Node 22.22.2 이상**을 요구해 `.nvmrc`(22.15.0)와 맞지 않아 29를 쓴다 (29는 `^22.13.0`). Node를 올릴 때 같이 올린다 |
| oxlint | **1.97.0** | 템플릿 기본 린터 (ESLint 대신). 설정은 `frontend/.oxlintrc.json` |
| oxlint-tsgolint | **7.0.2009** | oxlint의 타입 정보 검사(`--type-aware`). 라이브러리에서 새어 들어온 `any`, 근거 없는 `as`를 잡는다 (F-0 결정). oxlint 1.97.0이 요구하는 7.0.2008 이상. 윈도우·리눅스 실행 파일 포함. 개발 도구라 빌드 결과물에는 들어가지 않음 |
| **zod** | **4.6.7** | 서버 응답을 실행 중에도 검사 (F-0 결정). 모양은 스키마 한 곳에 쓰고 타입은 `z.infer`로 꺼낸다. 의존 패키지 없음 |
| @types/node | **22.20.8** | 템플릿은 26.x지만, 실제로 쓰는 Node 22에 맞춤 |

- 버전은 `package.json`에 `^` 없이 정확히 적고(`npm install --save-exact`), `package-lock.json`을 커밋한다. CI는 `npm ci`로 그대로 설치한다.
- 각 버전이 npm에 있는지, 서로의 요구 버전(peerDependencies)이 맞는지 `npm view`로 확인하고, 작업 공간에서 설치·타입 검사·린트·테스트·빌드를 실제로 돌려 확인했다 (V-15).

**넣지 않은 것**

| 기술 | 넣지 않은 이유 |
|---|---|
| Ant Design | 관리자 화면에는 잘 맞지만 새로 익혀야 함. MUI로도 충분함 |
| TanStack Query | 서버 데이터 관리에 좋지만 새로 익혀야 함. Ticksy 방식(axios + 상태)으로도 충분함. 화면 코드가 반복되어 불편해지면 그때 다시 검토 |
| Redux | 화면끼리 공유하는 상태가 적어서 할 일이 없음. Zustand로 충분함 |
| Tailwind | MUI가 스타일까지 제공함. 함께 쓰면 스타일 방식이 두 가지가 되고 서로 부딪힘 |

---

## 4. 인프라와 운영

| 기술 | 버전 | 비고 |
|---|---|---|
| Docker | **28.5.1** (로컬 Docker Desktop) | 배포 서버도 28.x로 맞춘다. 최신(29.x)이 설치되지 않게 버전을 지정해서 설치 |
| Docker Compose | **2.40.3** | MySQL, 앱, 모의 은행, Prometheus, Grafana, Caddy |
| 앱 실행 이미지 | `eclipse-temurin:21` 계열 | 태그는 배포할 때 고정. ARM 지원 |
| MySQL 이미지 | `mysql:8.0.42` | 로컬 설치 버전과 같음 |
| Caddy | 추가할 때 최신 안정 버전으로 고정 | HTTPS 인증서 자동 발급 |
| DuckDNS | - | 무료 도메인 |
| GitHub Actions | - | 테스트 자동 실행, 배포 |
| Prometheus, Grafana | 추가할 때 최신 안정 버전으로 고정 | 모니터링, 알림 |
| k6 | **2.4.0** | 성능 측정 |
| 배포 서버 | Oracle Cloud 무료 ARM (2 OCPU, 12GB) | 서버의 CPU가 ARM이라 Docker 이미지가 ARM을 지원해야 함 |
| 프론트 배포 | Vercel | |

**앱은 1개만 띄운다.** 무료 서버 1대의 메모리를 컨테이너끼리 나눠 쓰기 때문이다 (NFR-ENV-01).
이 전제로 정한 것: 로그인 실패 기록과 요청 수 제한을 메모리에 둠(S-02, 2.4), 배치를 `@Scheduled`로 실행.
앱을 늘리려면: 실패 기록과 요청 수 제한은 Redis로(Bucket4j의 Redis 연동), 배치는 한 서버에서만 실행되게(ShedLock 등) 바꾼다. 이때 ADR을 쓴다.

---

## 5. 개발 환경

| 항목 | 내용 |
|---|---|
| OS | Windows |
| JDK | 터미널: Oracle JDK 21.0.2 / IntelliJ 프로젝트 SDK·Gradle JVM: Oracle OpenJDK 21.0.2 (둘 다 Java 21.0.2) |
| IDE | IntelliJ IDEA 2025.1.4.1 Community |
| DB 도구 | MySQL Workbench |

**JDK 참고**: 로컬은 Oracle JDK 21.0.2, 서버는 Temurin 21 이미지를 쓴다.
둘 다 같은 OpenJDK 소스로 만든 Java 21이라 코드 동작은 같다.
로컬 JDK는 보안 패치가 오래된 버전이지만 개발용으로만 쓰고, 외부에 공개되는 서버는 최신 패치가 들어간 이미지를 쓴다.

---

## 6. 검증 상태

버전 조합은 문서로 확인했지만, 실제로 빌드하거나 실행해서 확인한 것은 아니다.
확인하면 상태를 바꾸고 날짜를 적는다. 안 되면 원인과 바꾼 버전을 변경 이력에 남긴다.

| # | 확인할 것 | 언제 | 상태 |
|---|---|---|---|
| V-01 | **Oracle 무료 ARM 서버를 실제로 만들 수 있는지** (자리가 없어서 생성이 안 되는 경우가 흔함) | 지금 | ⬜ 미확인 |
| V-02 | Spring Boot 4.1.3 + MyBatis Starter 4.1.0 + `batch-jdbc` + Java 21로 서버가 켜지는지 | 프로젝트 생성 | ✅ 2026-11-30. 서버 시작, `/actuator/health` 200, `/actuator/prometheus` 401 |
| V-03 | Flyway + MySQL 8.0.42로 마이그레이션이 되는지 (무료판의 오래된 DB 버전 지원 정책, `flyway-mysql` 모듈) | 프로젝트 생성 | ✅ 2026-11-30. `V1` 적용, `flyway_schema_history` 기록 확인. 무료판에서 8.0.42 경고·오류 없음 |
| V-04 | Spring Batch 메타데이터 테이블이 DB에 생기고 실행 이력이 남는지 | 프로젝트 생성 | ✅ 2026-12-11. `BATCH_*` 테이블 생성(11-30) + 첫 Job(`purchaseAutoConfirmJob`) 실행 이력이 `BATCH_JOB_INSTANCE`에 남는 것을 테스트로 확인 (#10 10-5) |
| V-05 | IntelliJ 2025.1에서 Gradle 프로젝트가 정상으로 불러와지는지 | 프로젝트 생성 | ✅ 2026-11-30. Gradle 9.9.3 불러오기, IntelliJ에서 실행 |
| V-06 | Testcontainers로 `mysql:8.0.42`를 띄우는 테스트가 Windows Docker Desktop에서 도는지 | 프로젝트 생성 | ✅ 2026-12-01 (로컬). `mysql:8.0.42` 컨테이너, Flyway V1 적용, `contextLoads` 통과. 처음 실행은 `build/test-results`의 깨진 임시 파일 때문에 `EOFException`·`NoSuchFileException`으로 실패 → `gradlew --stop` 후 `build` 삭제하고 다시 실행해 해결. GitHub Actions(`.env` 없음)에서도 통과 ✅ 2026-12-01 |
| V-07 | jjwt 0.12.5, spring-dotenv 5.1.0이 Spring Boot 4.1에서 동작하는지 (Ticksy는 4.0.6) | 프로젝트 생성 | ✅ spring-dotenv 2026-11-30 (`backend/.env`의 DB 값을 읽음). jjwt 2026-12-07 (HS256 발급·검증, 우리 Clock으로 만료 확인. 서명 없는 토큰, 다른 키, 내용 조작, exp 없는 토큰 거부, #6 6-2) |
| V-08 | 카카오 로그인 스타터 이름과 설정 방식 | 로그인 기능 개발 | 🔶 스타터 이름 확인 (`spring-boot-starter-security-oauth2-client`, 2026-11-30). 로그인 개발 때 확인할 것: 카카오 설정 방식, `STATELESS`와 함께 로그인이 성공하는지, 로그인 뒤 세션이 지워지는지 (ADR 0002) |
| V-09 | MUI 9과 맞는 MUI X Data Grid 버전 | 프론트 생성 | ⬜ 미확인 |
| V-10 | springdoc, WireMock, Apache POI의 Spring Boot 4.1 지원 | P2 추가 시 | ⬜ 미확인 |
| V-11 | `mysql:8.0.42`, Caddy, Prometheus, Grafana 이미지가 ARM에서 도는지 | 배포 | ⬜ 미확인 |
| V-12 | 카카오 리다이렉트 주소가 로컬과 DuckDNS 주소 모두에서 동작하는지 | 배포 | ⬜ 미확인 |
| V-13 | Toss 테스트 키로 실제 결제 → 우리 승인 API | #9 9-8 | ✅ 2026-12-10. 결제창(SDK v2, API 개별 연동 키) → `POST /api/payments/confirm` → `APPROVED`. 같은 승인 두 번 → 같은 결과, 산 상품만 장바구니에서 제거, 내 주문 목록에 `APPROVED`, **100원 결제 승인됨**(상품 최소 가격 S-08 유지). 주문명 100자·orderId 규칙·조회 404 `NOT_FOUND_PAYMENT`는 Toss 문서로 확인 |
| V-14 | `docker compose up --build`로 MySQL·정산 서버·모의 은행이 뜨고, 정산 서버가 모의 은행에 송금하는지 (윈도우 Docker Desktop) | #12 12-7 | ✅ 2026-12-15 (윈도우 Docker Desktop). 세 컨테이너 기동, MySQL 초기화 스크립트로 앱별 계정 생성, 정산 서버 V1~V12·모의 은행 V1 적용, health UP, 모의 은행 송금 SUCCEEDED·조회 확인. `.env` 비밀번호를 바꾼 뒤 `down -v` 없이 올리면 `Access denied` (README에 안내) |
| V-15 | 프론트 조합(Vite 8.4.4 + TypeScript 6.0.3 + React 19.3.1 + MUI 9.6.0 + React Router 7.18.8 + Vitest 5.1.2)으로 설치·타입 검사·린트·테스트·빌드 | F-0 | ✅ 2026-12-18 (작업 공간 Node 22). `npm ci`, `tsc -b`, `oxlint --type-aware`, `vitest run`(16개), `vite build` 통과. 가짜 백엔드 + Chrome으로 로그인·재발급·복원 15가지 흐름 확인. 번들 614kB(gzip 198kB)라 500kB 경고 → 화면이 늘면 화면별 나눠 불러오기 검토 |

V-02부터 V-07까지는 **빈 프로젝트를 만들어 서버를 켜고 테스트 하나를 돌리면** 한 번에 확인된다. 프로젝트 뼈대를 만들 때 첫 작업으로 한다.
---

## 변경 이력

| 버전 | 날짜 | 내용 |
|---|---|---|
| 0.1 | 2026-11-26 | 첫 작성 |
| 0.2 | 2026-11-26 | build.gradle 의존성 블록 추가 (스타터와 일반 라이브러리 구분이 헷갈리지 않도록) |
| 0.3 | 2026-11-26 | 배치 메타 테이블을 Flyway로 관리하기로 결정, 데모 데이터 위치 확정 |
| 0.4 | 2026-11-30 | start.spring.io 확인: 기본값이 4.2.0이 됨(4.1.3 유지), MyBatis는 직접 추가, Configuration Processor 추가, Docker Compose Support·DevTools·Spring Boot Admin은 넣지 않음. Gradle 9.9.3 기록, 테스트 스타터 이름 반영 |
| 0.5 | 2026-11-30 | 검증 결과 기록: V-02, V-03, V-05 완료, V-04·V-07 일부 완료 |
| 0.6 | 2026-12-01 | V-06 로컬 통과와 첫 실행 실패 원인 기록 |
| 0.7 | 2026-12-01 | V-06 GitHub Actions 통과 기록 (뼈대 검증 완료) |
| 0.8 | 2026-12-04 | 요청 수 제한 라이브러리 결정: Bucket4j 8.23.0 + Caffeine (2.4). 앱 1개 전제와 늘릴 때 바꿀 것 명시 (#6 시작 전 결정) |
| 0.9 | 2026-12-18 | 3장 프론트 버전 고정: TypeScript 6.0.3(템플릿 기본 7.0 대신), React Router 7.18.8, oxlint, @types/node 22. V-15 통과 (F-0) |
| 1.0 | 2026-12-18 | 3장: `any` 금지를 위해 oxlint-tsgolint 7.0.2009(타입 정보 검사), 서버 응답 실행 중 검사를 위해 zod 4.6.7 추가 (F-0 결정) |
| 1.1 | 2026-12-23 | 3장: Toss SDK 2.11.0 고정, 화면 테스트 @testing-library/react 16.3.3·dom 10.4.2·jsdom 29.1.1(Node 22.15 때문에 30·31 대신) 추가. 모든 의존 패키지가 Node 22.15.0 조건을 만족하는지 package-lock으로 확인. 카카오 우편번호 서비스(외부 스크립트) 추가 (F-1-4) |