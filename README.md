# ttak

오픈마켓 판매자 정산 시스템

구매 확정된 주문을 판매자별로 모아 수수료를 계산하고, 1차·2차 확정을 거쳐 지급하고, PG 거래 내역과 대사하는 백엔드 중심 프로젝트입니다.

> 개발 중입니다. 데모 주소는 첫 배포 후에 적습니다.

## 데모 계정

로컬(`docker compose up`)과 배포 서버에서 앱이 켜질 때 자동으로 만들어집니다 (FR-AUTH-07).

| 역할 | 아이디 | 비밀번호 |
|---|---|---|
| 구매자 | `demobuyer` | `demo1234!` |
| 판매자 (승인 완료, 정산 계좌 등록됨) | `demoseller` | `demo1234!` |

- 공개용으로 만든 가짜 계정입니다. 사업자번호·계좌번호도 형식만 맞춘 가짜 값입니다.
- 배포 서버는 **매일 04:00에 데모 데이터를 처음 상태로 되돌립니다.** 데모 계정으로 만든 주문·상품은 다음 날 사라집니다.
- 데모 판매자는 상품을 20개까지만 등록할 수 있고, 기본 상품 3개는 삭제·판매 중지할 수 없습니다.
- 관리자 계정은 공개하지 않습니다.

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
- **MySQL 계정은 데이터가 비어 있을 때 한 번만 만듭니다.** `backend/.env`·`mock-bank/.env`의 DB 계정·비밀번호를 바꾼 뒤 그냥 다시 올리면 계정은 옛 비밀번호로 남아 `Access denied`가 납니다.
  이때는 `docker compose down -v`(Compose의 MySQL 데이터 삭제, 내 PC MySQL은 그대로) 후 다시 올립니다. 초기화가 됐는지는 `docker compose logs mysql | Select-String "\[ttak\]"`에 두 줄이 보이는지로 확인합니다.
- 끄기: `docker compose down` (데이터 유지), 데이터까지 지우기: `docker compose down -v`
