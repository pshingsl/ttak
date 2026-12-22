import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/envelope'
import type { PaymentApproved, PaymentConfirmInput } from '../../api/orders'
import { classifyConfirmError, confirmPayment, resetConfirmRequestsForTest } from './paymentConfirm'

/** 값은 모두 가짜 */
const input: PaymentConfirmInput = {
  orderNo: 'ORD-20261223-00000000000000000000000000000001',
  paymentKey: 'tgen_fake_payment_key',
  amount: 36000,
}
const approved: PaymentApproved = { paymentId: 500, status: 'APPROVED', approvedAt: '2026-12-23T10:00:00', totalAmount: 36000 }
const pgTimeout = () => new ApiError(502, 'PG_TIMEOUT', '결제를 확인하고 있습니다')
const noSleep = () => Promise.resolve()

describe('confirmPayment (api.md 4.8)', () => {
  beforeEach(() => resetConfirmRequestsForTest())

  it('같은 승인을 여러 번 불러도 요청은 하나 (StrictMode·다시 그리기)', async () => {
    const confirm = vi.fn().mockResolvedValue(approved)

    const [a, b] = await Promise.all([confirmPayment(input, { confirm }), confirmPayment(input, { confirm })])
    const c = await confirmPayment(input, { confirm }) // 끝난 뒤 다시 불러도 같은 결과

    expect(confirm).toHaveBeenCalledTimes(1)
    expect(a).toEqual({ kind: 'APPROVED', payment: approved })
    expect(b).toBe(a)
    expect(c).toBe(a)
  })

  it('결과 모름(PG_TIMEOUT)이면 3초, 6초 뒤 자동으로 다시 보내고, 그사이 승인되면 APPROVED', async () => {
    const confirm = vi.fn().mockRejectedValueOnce(pgTimeout()).mockRejectedValueOnce(pgTimeout()).mockResolvedValue(approved)
    const sleep = vi.fn(noSleep)

    const outcome = await confirmPayment(input, { confirm, sleep })

    expect(outcome.kind).toBe('APPROVED')
    expect(confirm).toHaveBeenCalledTimes(3)
    expect(sleep.mock.calls).toEqual([[3000], [6000]])
  })

  it('세 번 모두 결과 모름이면 PENDING. 그 뒤 "다시 확인"은 새 요청을 보낸다', async () => {
    const confirm = vi.fn().mockRejectedValue(pgTimeout())

    const first = await confirmPayment(input, { confirm, sleep: noSleep })
    expect(first.kind).toBe('PENDING')
    expect(confirm).toHaveBeenCalledTimes(3)

    confirm.mockResolvedValue(approved)
    const second = await confirmPayment(input, { confirm, delays: [] })
    expect(second.kind).toBe('APPROVED')
    expect(confirm).toHaveBeenCalledTimes(4)
  })

  it('분명한 거절(금액 다름)은 다시 보내지 않고 FAILED', async () => {
    const confirm = vi.fn().mockRejectedValue(new ApiError(409, 'PAYMENT_AMOUNT_MISMATCH', '결제 금액이 주문 금액과 다릅니다'))
    const sleep = vi.fn(noSleep)

    const outcome = await confirmPayment(input, { confirm, sleep })

    expect(outcome).toEqual({ kind: 'FAILED', code: 'PAYMENT_AMOUNT_MISMATCH', message: '결제 금액이 주문 금액과 다릅니다' })
    expect(confirm).toHaveBeenCalledTimes(1)
    expect(sleep).not.toHaveBeenCalled()
  })
})

describe('classifyConfirmError', () => {
  it.each([
    ['PG_TIMEOUT', 502],
    ['TIMEOUT', 0],
    ['NETWORK_ERROR', 0],
    ['INVALID_RESPONSE', 200],
    ['HTTP_504', 504],
  ])('%s(%i)는 결과 모름', (code, status) => {
    expect(classifyConfirmError(new ApiError(status, code, 'x')).kind).toBe('PENDING')
  })

  it.each(['PG_APPROVAL_FAILED', 'PAYMENT_ALREADY_FAILED', 'PAYMENT_KEY_MISMATCH', 'PAYMENT_NOT_FOUND'])(
    '%s는 실패',
    (code) => {
      expect(classifyConfirmError(new ApiError(409, code, 'x')).kind).toBe('FAILED')
    },
  )
})