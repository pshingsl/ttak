# ttak

오픈마켓 판매자 정산 시스템

구매 확정된 주문을 판매자별로 모아 수수료를 계산하고, 1차·2차 확정을 거쳐 지급하고, PG 거래 내역과 대사하는 백엔드 중심 프로젝트입니다.

> 개발 중입니다. 데모 주소와 데모 계정은 첫 배포 후에 적습니다.

## 문서

| 문서 | 내용 |
|---|---|
| [정책](docs/policies.md) | 정산 규칙 (POL-xx) |
| [요구사항](docs/requirements.md) | 기능·비기능 요구사항 (FR-xxx, NFR-xxx) |
| [ERD](docs/erd.md) | 테이블 설계 |
| [API 명세](docs/api.md) | 엔드포인트, 요청·응답, 에러 코드 |
| [상태 전이표](docs/state-machines.md) | 상태가 바뀌는 규칙 |
| [기술 스택](docs/tech-stack.md) | 버전과 선택 이유 |
| [개발 규칙](docs/conventions.md) | 코드·Git·로그·보안 규칙 |
| [설계 결정](docs/decisions/) | ADR |
| [설계 재검토](docs/reviews/) | 약점·대안·보안 검토 기록 |

## 로컬에서 전체 실행 (Docker Compose)

MySQL, 정산 서버, 모의 은행을 한 번에 띄웁니다 (NFR-MNT-04). 내 PC의 MySQL·IntelliJ 실행과는 따로 도는 별도 DB입니다.

1. Docker Desktop을 켭니다.
2. `backend/.env`와 `mock-bank/.env`를 만듭니다. 키 목록은 각 폴더의 `.env.example`에 있고, 값은 직접 넣습니다 (Git에 올리지 않음).
   - 값을 따옴표로 감싸지 않고, 값 뒤에 주석을 달지 않습니다 (Compose가 줄을 그대로 읽음).
   - DB 비밀번호에 작은따옴표(`'`)를 쓰지 않습니다.
3. 저장소 맨 위에서 실행합니다.

```powershell
docker compose up --build
```

| 주소 | 내용 |
|---|---|
| http://localhost:8080 | 정산 서버 (`/actuator/health`로 확인) |
| http://localhost:8090 | 모의 은행 |
| `localhost:3307` | MySQL (내 PC MySQL 3306과 겹치지 않게). 계정은 `.env`의 앱 전용 계정 |

- IntelliJ에서 정산 서버나 모의 은행을 켜 둔 상태면 포트(8080, 8090)가 겹칩니다. 먼저 끕니다.
- MySQL 계정은 데이터가 비어 있을 때 한 번만 만듭니다. `.env`의 DB 계정·비밀번호를 바꿨다면 `docker compose down -v`(데이터 삭제) 후 다시 올립니다.
- 끄기: `docker compose down` (데이터 유지), 데이터까지 지우기: `docker compose down -v`
