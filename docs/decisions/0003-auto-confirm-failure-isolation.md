# 0003. 자동 구매 확정 배치는 Tasklet 하나에서 상품마다 따로 커밋한다

- 상태: 결정
- 날짜: 2026-12-11
- 관련: POL-29(실패 격리), POL-28(실행 인자), `conventions.md` 17장, FR-CNF-02, #10 10-5

## 상황

자동 구매 확정은 하루에 많은 주문 상품을 확정하고, 상품마다 정산 항목을 함께 만든다 (T-22 + T-30).
한 상품이 실패(데이터 어긋남, DB 오류)해도 다른 상품은 확정돼야 한다. conventions 17장은 구현 방식을 뼈대를 만들 때 정하고 여기 남기라고 했다.

## 선택지

| 선택지 | 방법 | 장점 | 단점 |
|---|---|---|---|
| 1. chunk 크기 1 + 건너뛰기 | Reader·Writer, `faultTolerant().skip(...)` | Spring Batch 표준 모양 | Spring Batch 6에서 건너뛰기 API가 크게 바뀜(`FaultTolerantStepBuilder` 지원 중단). 정산 항목까지 Writer에 넣으면 구조가 복잡 |
| 2. Tasklet + 상품마다 서비스 호출 | Tasklet이 ID를 한 쪽씩 읽고, 상품마다 `@Transactional` 서비스를 부름. 예외는 잡아서 셈 | 구매자 확정과 같은 서비스 코드를 씀. 흐름이 한눈에 보임 | 읽기·건수 기록을 직접 짬 |

## 결정

**2. Tasklet + 상품마다 서비스 호출.** Tasklet Step에는 트랜잭션 관리자를 주지 않는다.
주지 않으면 Spring Batch가 아무것도 하지 않는 `ResourcelessTransactionManager`를 써서(6.0.6 `TaskletStep`), 서비스의 `@Transactional`이 상품마다 따로 커밋한다.
DataSource 트랜잭션 관리자를 주면 Tasklet 전체가 한 트랜잭션이 되어, 마지막 한 건의 실패가 앞의 확정을 모두 되돌린다.

- 대상은 데이터 상태로 고른다 (`ORDERED`이고 `auto_confirm_at ≤ targetDate 00:00`). 마지막 ID 다음부터 100개씩 읽는다 (OFFSET 금지).
- 실패한 상품은 `ORDERED`로 남고, 같은 실행에서는 다시 읽지 않으며, 다음 실행에서 다시 대상이 된다.
- 건수는 `StepContribution`에 남긴다: 확정 = 쓰기, 실패 = 쓰기 건너뜀, 이미 확정 = 걸러짐.

## 결과

- 정산 1차·2차 확정(#11)도 판매자 한 명 = 트랜잭션 하나라서 같은 방식을 쓸 수 있다. 다만 정산은 실패를 `settlement_failure`에 남긴다 (conventions 17장).
- 한 서버 전제다. 서버가 여러 대가 되면 스케줄러를 한 대에서만 돌게 바꾼다 (ShedLock 등, `tech-stack.md` 4장).