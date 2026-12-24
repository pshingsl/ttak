# 상태 전이표

상태가 있는 테이블마다 "어떤 상태에서 어떤 상태로, 언제, 누가 바꿀 수 있는지"를 정리합니다.
상태 값은 `erd.md`에, 규칙은 `policies.md`에 흩어져 있던 것을 모았습니다.
**이 표에 없는 전이는 허용하지 않습니다.**

| 버전 | 날짜 | 내용 |
|---|---|---|
| 0.1 | 2026-11-27 | 첫 작성 (초안). 9장에 정해야 할 빈 곳 정리 |
| 0.2 | 2026-11-28 | G-01, G-02, G-04~G-07 결정. 정책 0.8, ERD 0.6, API 0.5, 요구사항 0.7에 반영 |
| 0.3 | 2026-12-10 | T-13 같은 값 다시 요청은 성공, 다른 값은 409 (#10 10-2) |
| 0.4 | 2026-12-11 | T-14 판매자 24시간, 관리자 바로, 다시 요청은 성공 (#10 10-3) |
| 0.5 | 2026-12-11 | T-21 다시 요청은 성공(200), 동시 확정은 행 잠금, 잠금 순서 (#10 10-4) |
| 0.6 | 2026-12-14 | T-40·T-31 처리 순서와 다시 실행 (#11 11-1) |
| 0.7 | 2026-12-14 | T-41 1차 확정 완료는 실행 이력으로 판단, 0원 이하는 409 `SETTLEMENT_NOT_PAYABLE`(P2 이월 전까지), 계좌 없음은 `SELLER_ACCOUNT_NOT_FOUND`로 그 판매자만 실패. T-50은 `PayoutService.createReady` (MANDATORY) (#11 11-2) |
| 0.8 | 2026-12-14 | 7장: `DEFERRED`를 P1로, `REQUESTED`는 일정 시간이 지난 것만 조회, 판단 순서(`PayoutPlan`) (#12 12-0) |
| 0.9 | 2026-12-14 | 7장 T-61: 연결 실패는 `DEFERRED`, 5xx·본문 오류는 `UNKNOWN`, 422는 `FAILED` (POL-20 표, #12 12-2) |
| 1.0 | 2026-12-14 | 6장: 지급 하나의 처리 순서(트랜잭션 두 개 + 사이의 은행 호출), 실행마다 은행 호출 한 번, T-44는 `SettlementPayoutService.markPaid` (#12 12-3) |
| 1.1 | 2026-12-15 | 5장 T-41: 가린 계좌번호도 복사 (V12, #12 12-5) |
| 1.2 | 2026-12-25 | 1장 T-02·T-03을 결제 다시 확인 API(api.md 4.8-3)에서도 일으킴, 결과 모름 결제는 구매자에게 "결제 확인 중"으로 보임 (FR-ORD-10) |

---

## 0. 읽는 법과 구현 규칙

### 표 읽는 법

- **P1 / P2 / P3**: 그 전이를 만드는 시점. P1 범위에 없는 전이는 상태 값만 미리 정해 둡니다.
- **도메인 메서드**: 이 전이를 일으키는 메서드 이름 (초안). 상태 변경은 이 메서드로만 합니다.
- **최종 상태**: 더 이상 바뀌지 않는 상태. 표에 `■`로 표시합니다.

### 구현 규칙

1. **상태는 도메인 메서드로만 바꿉니다.** `setStatus()`는 없습니다. (`conventions.md` 5장)
   메서드 안에서 현재 상태를 검사하고, 허용되지 않은 전이면 예외를 던집니다.
2. **DB에는 조건부 UPDATE로 반영합니다.**
   ```sql
   UPDATE order_item
      SET status = 'CONFIRMED', confirmed_at = #{confirmedAt}, ...
    WHERE order_item_id = #{orderItemId}
      AND status = 'ORDERED'
   ```
   바뀐 행 수가 0이면 다른 요청이나 배치가 먼저 바꾼 것입니다. 상황에 맞는 에러 코드로 응답합니다. (NFR-INT-05)
   도메인 객체의 검사는 "규칙"을 지키고, 조건부 UPDATE는 "동시에 들어온 요청"을 막습니다. 둘 다 필요합니다.
3. **상태 Enum은 허용된 다음 상태를 스스로 압니다.**
   ```java
   public enum OrderItemStatus {
       ORDERED, REFUND_REQUESTED, REFUNDED, CONFIRMED;

       public boolean canChangeTo(OrderItemStatus next) { ... }  // 이 문서의 표를 그대로 옮김
   }
   ```
4. **테스트**: 상태마다 허용된 전이 하나 이상, 허용되지 않은 전이 하나 이상을 테스트합니다. 테스트 이름에 이 문서의 전이 ID(`T-xx`)를 붙입니다.

### 한눈에 보기 (P1 흐름)

```
결제 READY → APPROVED
  └ 판매자별 주문 PAYMENT_PENDING* → PAID → SHIPPED → DELIVERED
      └ 주문 상품 ORDERED → CONFIRMED
          └ 정산 항목 (생성) PAYABLE → SETTLED
              └ 정산 (생성) PENDING → CONFIRMED → PAID
                  └ 지급 (생성) READY → IN_PROGRESS → PAID
                      └ 지급 시도 REQUESTED → SUCCEEDED
```
`*` 표시는 9장 G-01에서 새로 추가한 상태입니다.

---

## 1. 결제 (`payment`)

| 상태 | 의미 | P |
|---|---|---|
| `READY` | 주문서 생성, Toss 결제창으로 이동 전후 | P1 |
| `APPROVED` | Toss 승인 완료 | P1 |
| `FAILED` ■ | Toss 승인 실패 | P1 |
| `PARTIAL_CANCELED` | 일부 상품 환불로 일부 취소 | P2 |
| `CANCELED` ■ | 전체 취소 | P2 |

| ID | 현재 → 다음 | 언제 / 누가 | 조건 | 도메인 메서드 | 근거 |
|---|---|---|---|---|---|
| T-01 | (생성) → `READY` | 구매자 주문서 생성 | 자기 상품이 아님 | `Payment.create()` | FR-ORD, POL-38 |
| T-02 | `READY` → `APPROVED` | 결제 승인 API, 결제 다시 확인 API (api.md 4.8-3) | Toss 승인 성공, 금액 일치 | `approve(paymentKey, at)` | FR-ORD-04, 05, 10 |
| T-03 | `READY` → `FAILED` | 결제 승인 API, 결제 다시 확인 API (api.md 4.8-3) | Toss가 **명확한 실패**를 돌려줌. 응답 없음은 `READY` 그대로 | `fail(reason)` | POL-39 |
| T-04 | `APPROVED` → `PARTIAL_CANCELED` | 환불 완료 | 일부 주문 상품만 환불 | `cancelPartially()` | P2, POL-10 |
| T-05 | `APPROVED`·`PARTIAL_CANCELED` → `CANCELED` | 환불 완료 / 보상 취소 | 남은 금액 전부 취소 | `cancel()` | P2, POL-31 |

- `APPROVED`에서 같은 승인 요청이 다시 오면 상태를 바꾸지 않고 기존 결과를 돌려줍니다. (멱등, FR-ORD-05)
- `FAILED`에서 승인 요청이 오면 `PAYMENT_ALREADY_FAILED` (409).
- **Toss가 응답하지 않으면 `READY` 그대로 둡니다.** 승인 요청 전에 `pg_payment_key`를 먼저 저장해 두고, 다시 요청이 오면 Toss 결제 조회로 먼저 확인합니다. 승인돼 있으면 T-02, 아니면 승인을 다시 요청합니다. (POL-39, FR-ORD-10)
- 이 "결과 모름" 결제(`READY` + 키)는 구매자의 내 주문에 "결제 확인 중"으로 보이고, 구매자가 **결제 다시 확인 API**(api.md 4.8-3)로 같은 확인을 요청할 수 있습니다. P1에는 결제 대사(P2)가 없어서, 결제 결과 화면을 떠난 구매자가 스스로 해결할 길이 필요합니다. (2026-12-25 결정)

## 2. 판매자별 주문 (`seller_order`)

| 상태 | 의미 | P |
|---|---|---|
| `PAYMENT_PENDING` | 결제 전 (G-01) | P1 |
| `PAID` | 결제 완료, 발송 대기 | P1 |
| `SHIPPED` | 발송 | P1 |
| `DELIVERED` ■ | 배송 완료 | P1 |
| `CANCELED` ■ | 결제 실패, 또는 모든 상품 환불 | P1 / P2 |

| ID | 현재 → 다음 | 언제 / 누가 | 조건 | 도메인 메서드 | 근거 |
|---|---|---|---|---|---|
| T-10 | (생성) → `PAYMENT_PENDING` | 주문서 생성 (결제와 함께) | | `SellerOrder.create()` | ERD 0.6 |
| T-11 | `PAYMENT_PENDING` → `PAID` | 결제 승인 (T-02와 같은 트랜잭션) | | `markPaid()` | |
| T-12 | `PAYMENT_PENDING` → `CANCELED` | 결제 실패 (T-03과 같은 트랜잭션) | | `cancelByPaymentFailure()` | ERD 0.6 |
| T-13 | `PAID` → `SHIPPED` | 판매자 발송 처리 | 내 주문, 택배사·송장번호 입력 | `ship(courier, trackingNo, at)` | FR-DLV-01 |
| T-14 | `SHIPPED` → `DELIVERED` | 판매자 배송 완료 처리 | **발송 후 1일 경과** | `deliver(at)` | POL-09 |
| T-15 | `PAID`·`SHIPPED`·`DELIVERED` → `CANCELED` | 환불 완료 | 이 주문의 모든 상품이 환불됨 | `cancelByFullRefund()` | P2, POL-07 |

- T-14에서 함께 하는 일: 이 주문의 주문 상품마다 `auto_confirm_at = 배송 완료 날짜 + 7일 00:00`을 계산해 저장합니다. (POL-09)
- T-13 다시 요청: 이미 `SHIPPED`인 주문에 같은 택배사·송장번호가 오면 바꾸지 않고 성공(200), 다른 값이면 `SELLER_ORDER_NOT_PAID` (409). 행을 잠그고(`FOR UPDATE`) 읽어서 동시 요청도 하나씩 판단 (#10 10-2)
- T-14: 판매자는 발송 후 24시간부터(`DELIVERY_TOO_EARLY`), 관리자는 바로(작업 기록). 이미 `DELIVERED`인 주문에 다시 요청하면 바꾸지 않고 성공(200). 검사 순서는 상태 → 시간 (#10 10-3)
- 허용되지 않은 요청: 발송 전 배송 완료 → `SELLER_ORDER_NOT_SHIPPED`, 1일 전 배송 완료 → `DELIVERY_TOO_EARLY` (409).

## 3. 주문 상품 (`order_item`)

| 상태 | 의미 | P |
|---|---|---|
| `ORDERED` | 주문됨 (구매 확정 전) | P1 |
| `CONFIRMED` | 구매 확정 (정산 대상) | P1 |
| `REFUND_REQUESTED` | 환불 요청 처리 중 | P2 |
| `REFUNDED` ■ | 환불 완료 | P2 |

| ID | 현재 → 다음 | 언제 / 누가 | 조건 | 도메인 메서드 | 근거 |
|---|---|---|---|---|---|
| T-20 | (생성) → `ORDERED` | 주문서 생성 | 주문 시점 카테고리·요율 저장 | `OrderItem.create()` | POL-05 |
| T-21 | `ORDERED` → `CONFIRMED` | 구매자 구매 확정 | 판매자별 주문이 `DELIVERED` | `confirmManually(now)` | FR-CFM |
| T-22 | `ORDERED` → `CONFIRMED` | 자동 구매 확정 배치 | `DELIVERED`이고 `auto_confirm_at ≤ 기준 시각` | `confirmAutomatically(processedAt)` | POL-09 |
| T-23 | `ORDERED` → `REFUND_REQUESTED` | 구매자 환불 요청 | 결제 승인됨, 구매 확정 전 | `requestRefund()` | P2, POL-10 |
| T-24 | `REFUND_REQUESTED` → `ORDERED` | 판매자·관리자 환불 거절 | `auto_confirm_at = 거절 시각 + 1일` | `rejectRefund(rejectedAt)` | P2, POL-11 |
| T-25 | `REFUND_REQUESTED` → `REFUNDED` | 환불 완료 | Toss 취소 성공 | `completeRefund()` | P2 |
| T-26 | `CONFIRMED` → `REFUNDED` | **관리자만** 환불 | 정산 항목 환불 예약 성공 (또는 차감 처리) | `refundByAdmin()` | P2, POL-12 |

- **확정 시각**: T-21은 `confirmed_at = 지금`, T-22는 `confirmed_at = auto_confirm_at`(규칙상 시각)이고 실제 처리 시각은 `confirm_processed_at`에 남깁니다. (POL-09)
- T-21·T-22가 성공하면 **같은 트랜잭션에서 정산 항목을 만듭니다** (T-30). 그 판매자별 주문에서 처음 확정되는 상품이면 배송비 항목도 만듭니다. (POL-07)
- 구매자 확정과 자동 확정이 동시에 오면 주문 상품 행을 잠가서(`FOR UPDATE`) 한쪽만 처리합니다. 구매자 쪽이 늦으면 이미 확정된 값으로 **200**을 받고(10-4 결정), 배치 쪽이 늦으면 건너뜁니다. 잠금 순서는 **주문 상품 → 판매자별 주문** (#10 10-4)
- `CONFIRMED`에서 구매자는 환불을 요청할 수 없습니다. (POL-12)

## 4. 정산 항목 (`settlement_item`)

| 상태 | 의미 | P |
|---|---|---|
| `PAYABLE` | 정산 대기 (아직 어떤 정산에도 들어가지 않음) | P1 |
| `SETTLED` ■ | 정산에 들어감 (`settlement_id` 있음) | P1 |
| `REFUND_RESERVED` ■ | 관리자 환불이 예약함 (정산에서 제외) | P2 |

| ID | 현재 → 다음 | 언제 / 누가 | 조건 | 도메인 메서드 | 근거 |
|---|---|---|---|---|---|
| T-30 | (생성) → `PAYABLE` | 구매 확정 (T-21, T-22와 같은 트랜잭션) | `(order_item_id, item_type)` 유니크 | `SettlementItem.forSale()`, `forShippingFee()` | POL-04, 07 |
| T-31 | `PAYABLE` → `SETTLED` | 1차 확정 배치 | `confirmed_at < 마감 시각` | `assignTo(settlementId)` | POL-16 |
| T-32 | `PAYABLE` → `REFUND_RESERVED` | 관리자 환불 | 조건부 UPDATE 성공 | `reserveRefund()` | P2, POL-12 |
| T-33 | (생성) → `PAYABLE` | 환불 차감, 조정, 이월 | 새 기록으로만 추가 | `forRefundDeduction()` 등 | P2, POL-21, 23 |

- T-31과 T-32는 **같은 행을 두고 경쟁합니다.** 둘 다 `WHERE status = 'PAYABLE'`로 바꿔서 먼저 처리한 쪽만 성공합니다. (POL-12)
- `SETTLED`인 항목은 금액을 고치지 않습니다. 바꿀 일이 생기면 차감·조정 항목을 새로 만듭니다. (POL-27)

## 5. 정산 (`settlement`)

| 상태 | 의미 | P |
|---|---|---|
| `PENDING` | 정산 예정 (1차 확정). 금액 재계산 가능 | P1 |
| `CONFIRMED` | 정산 확정 (2차 확정). **금액 고정** | P1 |
| `PAID` ■ | 지급 완료 | P1 |
| `HELD` | 지급 보류 | P2 |
| `CARRIED_OVER` ■ | 0원 이하라 다음 정산으로 이월 | P2 |

| ID | 현재 → 다음 | 언제 / 누가 | 조건 | 도메인 메서드 | 근거 |
|---|---|---|---|---|---|
| T-40 | (생성) → `PENDING` | 1차 확정 배치 | `UNIQUE (seller_id, period_start)` | `Settlement.firstConfirm()` | POL-16 |
| T-41 | `PENDING` → `CONFIRMED` | 2차 확정 배치 | 그 기간의 1차 확정이 끝남, 금액 > 0, 보류 아님 | `secondConfirm(account, at)` | POL-17 |
| T-42 | `PENDING` → `HELD` | 2차 확정 배치 | 보류 대상 판매자 | `hold(reason)` | P2, POL-24 |
| T-43 | `PENDING` → `CARRIED_OVER` | 2차 확정 배치 | 금액 ≤ 0. 이월 항목을 `PAYABLE`로 새로 만듦 | `carryOver()` | P2, POL-21 |
| T-44 | `CONFIRMED` → `PAID` | 지급 성공 (T-53과 같은 트랜잭션) | | `markPaid(at)` | |
| T-45 | `HELD` → `CONFIRMED` | 보류 해제 | 다음 지급일에 지급 | `release()` | P2, POL-24 |

- T-40 + T-31은 판매자 한 명 = 트랜잭션 하나입니다. 대상 항목을 잠그고(`FOR UPDATE`) 읽어 합계를 내고, 정산을 저장한 뒤 그 항목들을 `SETTLED`로 바꿉니다. 바뀐 행 수가 읽은 수와 다르면 모두 되돌립니다. 이 기간 정산이 이미 있으면 건너뜁니다 (#11 11-1)
- T-41에서 함께 하는 일: 계좌 정보(은행 코드, 암호문, 가린 계좌번호, 예금주)를 정산에 복사해 고정하고, **지급(`payout`)을 `READY`로 만들고 지급일을 저장합니다.** (POL-17)
  - 계좌는 `seller` 기능의 `SellerAccountQueryService`로 받아 암호문 그대로 복사합니다 (복호화하지 않음). 계좌가 없으면 그 판매자만 실패 기록하고 PENDING으로 남깁니다 (P2: 보류 `NO_ACCOUNT`).
  - "1차 확정이 끝남"은 `settlementFirstConfirmJob`의 같은 `periodStart` COMPLETED 실행이 있는지로 봅니다 (POL-17, 11-2). 없으면 2차 확정 Job은 아무것도 하지 않고 FAILED.
- `CONFIRMED` 이후에는 금액 컬럼을 고치지 않습니다. (POL-27, NFR-INT-07)
- 지급이 관리자 확인 대기(`WAITING_ADMIN`)가 돼도 정산은 `CONFIRMED`로 남습니다.

## 6. 지급 (`payout`)

| 상태 | 의미 | P |
|---|---|---|
| `READY` | 지급 대기 | P1 |
| `IN_PROGRESS` | 은행에 보내는 중 (결과를 기다리거나 다시 보낼 차례) | P1 |
| `PAID` | 지급 완료 | P1 |
| `WAITING_ADMIN` | 자동 재시도로 해결 못 함, 관리자 확인 필요 | P1 |
| `DELAYED` | 은행 장애로 지급일을 넘김 | P3 |
| `RETURNED` ■ | 지급 후 은행이 반송 | P3 |

| ID | 현재 → 다음 | 언제 / 누가 | 조건 | 도메인 메서드 | 근거 |
|---|---|---|---|---|---|
| T-50 | (생성) → `READY` | 2차 확정 (T-41과 같은 트랜잭션) | `settlement_id` 유니크, 금액 > 0 | `Payout.create()` | POL-17 |
| T-51 | `READY` → `IN_PROGRESS` | 지급 배치 (10:00, 이후 17:00까지 30분마다) | `payout_date ≤ 오늘`, 첫 시도를 저장하고 커밋한 뒤 | `start()` | POL-18, 20 |
| T-52 | `IN_PROGRESS` → `IN_PROGRESS` | 지급 배치 재실행 | 시도가 `FAILED`(횟수 남음)·`DEFERRED`면 새 시도, `UNKNOWN`이면 결과 조회 | (지급 시도 쪽에서 처리) | POL-20 |
| T-53 | `IN_PROGRESS` → `PAID` | 시도 `SUCCEEDED` | | `markPaid(at)` | |
| T-54 | `IN_PROGRESS` → `WAITING_ADMIN` | 시도 실패 | P1: 명확한 실패 1번 / P2: 3번 (G-07) | `waitForAdmin()` | POL-20 |
| T-55 | `WAITING_ADMIN` → `READY` | 관리자 재지급 요청 | 계좌 수정 등 원인 해결 | `retryByAdmin()` | P2, G-07 |
| T-56 | `IN_PROGRESS` → `DELAYED` | 지급일이 지나도 은행 점검 계속 | | `delay()` | P3, POL-33 |
| T-57 | `PAID` → `RETURNED` | 은행 반송 알림 | | `markReturned(at)` | P3, POL-32 |

- **`PAID`는 시도 하나가 `SUCCEEDED`일 때만** 됩니다. 성공한 시도는 지급당 하나뿐입니다. (`success_payout_id` 유니크, NFR-INT-04)
- 지급 하나의 처리 순서 (`PayoutProcessService`, #12 12-3)
  1. 트랜잭션 1 (`PayoutAttemptService.prepare`): 지급을 잠그고(`FOR UPDATE`) `PayoutPlan`으로 할 일을 정함. 보낼 거면 T-51(`READY`면)과 T-60(시도 저장) 후 커밋
  2. 트랜잭션 밖에서 은행 송금 또는 결과 조회 (POL-30). 계좌번호는 이때만 복호화
  3. 트랜잭션 2 (`record`): 지급을 다시 잠그고 시도에 결과(T-61 ~ T-63). 성공이면 T-53 + 정산 T-44(`SettlementPayoutService.markPaid`, MANDATORY), 실패가 최대 횟수면 T-54
  - 실행마다 지급 하나에 은행 호출은 **한 번**입니다. 점검 중·응답 없음·실패(횟수 남음)는 `IN_PROGRESS`로 두고 다음 실행(30분 뒤)에 이어서 합니다.
  - 2와 3 사이에 앱이 멈추면 시도는 `REQUESTED`로 남고, `stale-request-after`(5분)가 지난 뒤의 실행이 조회합니다.

## 7. 지급 시도 (`payout_attempt`)

| 상태 | 의미 | 횟수에 셈 | P |
|---|---|---|---|
| `REQUESTED` | 저장 후 은행 호출 전·중 | | P1 |
| `SUCCEEDED` ■ | 은행 성공 | | P1 |
| `FAILED` ■ | 명확한 실패 | ✅ | P1 |
| `UNKNOWN` | 응답 없음. 결과를 조회해야 함 | | P1 |
| `DEFERRED` ■ | 은행 점검 중 | ❌ | P1 (#12 결정, 원래 P2) |

| ID | 현재 → 다음 | 언제 | 조건 | 근거 |
|---|---|---|---|---|
| T-60 | (생성) → `REQUESTED` | 지급 배치 | **이전 시도가 모두 결과가 정해졌고(`FAILED`·`DEFERRED`), 성공한 시도가 없음.** 새 멱등 키 `지급ID-시도번호`. 저장 후 커밋 | POL-20 |
| T-61 | `REQUESTED` → `SUCCEEDED` / `FAILED` / `DEFERRED` | 은행 응답 | 응답 코드 그대로. 연결 자체가 안 되면 `DEFERRED`(`CONNECTION_FAILED`), 422면 `FAILED`(`INVALID_REQUEST`) (#12 12-2) | POL-19, 20 |
| T-62 | `REQUESTED` → `UNKNOWN` | 은행 응답 없음 (응답 제한 시간 초과), 5xx(503 점검 중 제외), 본문을 읽을 수 없음 (#12 12-2) | | POL-20, 30 |
| T-63 | `UNKNOWN` → `SUCCEEDED` / `FAILED` | 다음 배치 실행(30분 뒤) 때 은행에 이 시도 결과 조회 | 조회 결과 그대로. **"기록 없음"(404)은 `FAILED`** | POL-20, FR-PAY-03 |

- **`UNKNOWN`인 시도가 있으면 새 시도를 만들지 않습니다.** 결과를 모르는 상태에서 새로 보내면 중복 송금이 생길 수 있습니다. (POL-20)
- `REQUESTED`로 남은 시도(앱이 은행 호출 중에 죽은 경우)는 다음 실행 때 `UNKNOWN`과 똑같이 은행에 조회합니다. 보냈는지 안 보냈는지 모르기 때문입니다.
  단, **요청한 지 일정 시간(은행 응답 제한 시간보다 길게)이 지난 것만** 조회합니다. 방금 요청한 시도는 다른 실행이 아직 보내는 중일 수 있어서, 이때 조회하면 "기록 없음"을 실패로 오판합니다. (#12 결정)
- 이번 실행에서 지급 하나를 어떻게 할지는 `PayoutPlan`이 정합니다: 성공 있음 → 완료 / `UNKNOWN` → 조회 / 오래된 `REQUESTED` → 조회, 방금 → 기다림 / 실패가 최대 횟수 → 관리자 확인 대기 / 그 밖 → 새 시도. (#12 12-0)

## 8. 기타 상태

### 판매자 (`seller`)

| ID | 현재 → 다음 | 언제 / 누가 | 조건 | 근거 | P |
|---|---|---|---|---|---|
| T-70 | (생성) → `PENDING` | 회원이 판매자 신청 | 승인 대기·승인 상태가 아님 | POL-26 | P1 |
| T-71 | `PENDING` → `APPROVED` | 관리자 승인 | | POL-26 | P1 |
| T-72 | `PENDING` → `REJECTED` | 관리자 반려 | **사유 필수** | POL-26 | P1 |
| T-73 | `REJECTED` → `PENDING` | 정보를 고쳐 다시 신청 | | POL-26 | P1 |
| T-74 | `APPROVED` ↔ `STOPPED` | 판매 중지·재개 | 누가 하는지 G-08 | | P2 |
| T-75 | `APPROVED`·`STOPPED` → `WITHDRAWN` ■ | 판매자 탈퇴 | 미지급 정산·미수금 없음 | POL-35 | P2 |

`APPROVED`가 아니면 상품 등록 불가(`SELLER_NOT_APPROVED`). `STOPPED`여도 이미 팔린 상품의 정산·지급은 계속합니다. (POL-35)

### 상품 (`product`)

| ID | 현재 → 다음 | 언제 / 누가 | P |
|---|---|---|---|
| T-80 | (생성) → `ON_SALE` | 승인된 판매자가 등록 | P1 |
| T-81 | `ON_SALE` ↔ `STOPPED` | 판매자가 판매 중지·재개 | P1 |
| T-82 | `ON_SALE`·`STOPPED` → `DELETED` ■ | 판매자 삭제 (`deleted_at` 기록) | P1 |

주문서를 만들 때 상품이 `ON_SALE`이고 판매자가 `APPROVED`인지 확인합니다. 장바구니에 담긴 뒤 판매가 중지될 수 있기 때문입니다.
결제 승인 때는 다시 확인하지 않습니다. 주문서를 만든 시점에 판매 중이었으면 주문이 성립한 것으로 봅니다. (2026-12-10 결정, #9 9-5)

### 수수료율 (`fee_rate`)

| ID | 현재 → 다음 | 조건 | 근거 | P |
|---|---|---|---|---|
| T-90 | (생성) → `ACTIVE` | 시작 시각 ≥ 지금, 0% < 요율 ≤ 30% | POL-03 | P1 |
| T-91 | `ACTIVE` → `CANCELED` ■ | **시작 시각 전에만** | POL-03 | P1 |

시작된 요율은 바꾸거나 취소할 수 없습니다(`FEE_RATE_ALREADY_STARTED`). 새 요율을 등록해서 바꿉니다.

### 회원 (`member`)

`ACTIVE` → `WITHDRAWN` ■ 하나뿐입니다. 판매자이면 판매자 탈퇴 조건(T-75)을 먼저 만족해야 합니다. (P2)

---

## 9. 정리하면서 발견한 빈 곳

상태를 한곳에 모으니 정책·ERD·API에서 정해지지 않은 곳이 보였습니다. **P1에 영향이 있는 것부터** 적었습니다.

| 결정 | 반영한 곳 |
|---|---|
| G-01 | ERD 0.6 (`seller_order.status`), API 0.5 (4.7, 4.8) |
| G-02 | 정책 0.8 (POL-39), ERD 0.6 (`pg_payment_key`), API 0.5 (4.8), 요구사항 0.7 (FR-ORD-10) |
| G-04 | 정책 0.8 (POL-17), 요구사항 0.7 (FR-STL-04) |
| G-05 | 정책 0.8 (POL-18, 설정값), 요구사항 0.7 (FR-PAY-01) |
| G-06 | 정책 0.8 (POL-20), API 0.5 (3.10) |
| G-07 | 정책 0.8 (POL-20 "P1 범위") |

| # | 빈 곳 | 문제 | 결정 / 제안 | P1 영향 | 상태 |
|---|---|---|---|---|---|
| **G-01** | 결제 전 판매자별 주문의 상태가 없음 | API 명세상 주문서를 만들 때 판매자별 주문이 함께 생기는데, 상태 값이 `PAID`부터 시작함. 결제 전인데 `PAID`가 되거나, 결제가 실패한 주문이 남음 | 판매자별 주문에 `PAYMENT_PENDING` 추가. 결제 실패 시 `CANCELED`. 주문 상품은 `ORDERED` 그대로 (배송 완료 전에는 확정할 수 없어서 문제없음) | **있음** | ✅ 결정 |
| **G-02** | Toss가 응답하지 않을 때 결제 상태 | 승인이 됐는지 모르는데 `FAILED`로 바꾸면, 돈은 나갔는데 주문은 실패가 됨 | `READY`로 둠. 구매자가 다시 요청하면 **Toss 결제 조회 API로 먼저 확인**한 뒤 승인 또는 실패 처리. 지급 시도의 `UNKNOWN`과 같은 원리 | **있음** | ✅ 결정 |
| G-03 | 결제하지 않고 떠난 주문 | `READY`와 `PAYMENT_PENDING`이 계속 쌓임 | 정산에는 영향 없음 (확정되지 않음). P3에서 "30분 지난 `READY` 정리" 배치 검토 | 없음 | ⏸ P3 |
| **G-04** | 지급을 언제 만드는지 | 정책에 없음 | **2차 확정에서 정산을 `CONFIRMED`로 바꿀 때 같은 트랜잭션에서 `READY`로 생성.** 지급 배치는 "지급일이 된 `READY`"만 처리하면 되고, 2차 확정 결과만 보면 이번 주에 무엇이 지급될지 알 수 있음 | **있음** | ✅ 결정 |
| **G-05** | 지급 배치를 하루에 한 번만 돌리면 | 10:00에 응답 없음(`UNKNOWN`)이 나면 결과 조회가 **다음 주 지급일**에야 일어남 | 지급일 10:00 첫 실행, 이후 **17:00까지 30분마다** 끝나지 않은 지급(`READY`·`IN_PROGRESS`)만 다시 처리. POL-18에 추가 | **있음** | ✅ 결정 |
| **G-06** | 결과 조회 때 은행에 "기록 없음" | 은행이 요청을 받지 못한 건지 모름 | 모의 은행은 받은 요청을 바로 기록하므로 "기록 없음" = 받지 못함 → `FAILED`. 결과 조회 API는 API 명세에 이미 있었고, "기록 없음"이면 `404`를 돌려주도록 추가 | **있음** | ✅ 결정 |
| G-07 | P1에서 지급이 실패하면 | 최대 3회 재시도(FR-PAY-04)는 P2. P1에서 `999` 계좌로 실패하면 어떻게 되는지 없음 | P1: 명확한 실패 1번이면 `WAITING_ADMIN`. P2에서 3회 재시도와 관리자 재지급(T-55) 추가 | 있음 (작음) | ✅ 결정 |
| G-08 | 판매자 `STOPPED`는 누가 | 판매자 스스로인지 관리자 제재인지 없음 | P2에서 정함. P1에서는 쓰지 않음 | 없음 | ⏸ P2 |

P1에 영향이 있는 빈 곳은 모두 정했습니다. G-03은 P3, G-08은 P2를 만들 때 정합니다.
