// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/envelope'
import { paymentsApi, type PaymentApproved } from '../../api/orders'
import { resetConfirmRequestsForTest } from './paymentConfirm'
import PaymentSuccessPage from './PaymentSuccessPage'

/**
 * 결제 성공 주소 화면 테스트 (F-1-4). 서버는 가짜로 바꾼다. 값은 모두 가짜.
 * 확인하는 것: StrictMode에서도 승인 요청은 한 번, 결과 모름이면 자동 2회 뒤 "다시 확인", 주소 값이 틀리면 묻지 않음
 */
vi.mock('../../api/orders', () => ({ paymentsApi: { confirm: vi.fn() } }))

const orderNo = 'ORD-20261223-00000000000000000000000000000001'
const url = `/payment/success?paymentKey=tgen_fake_key&orderId=${orderNo}&amount=33000`
const approved: PaymentApproved = { paymentId: 501, status: 'APPROVED', approvedAt: '2026-12-23T10:00:00', totalAmount: 33000 }

function renderAt(path: string) {
  render(
    <StrictMode>
      <MemoryRouter initialEntries={[path]}>
        <PaymentSuccessPage />
      </MemoryRouter>
    </StrictMode>,
  )
}

describe('PaymentSuccessPage', () => {
  beforeEach(() => resetConfirmRequestsForTest())
  afterEach(() => {
    cleanup()
    vi.resetAllMocks()
    vi.useRealTimers()
  })

  it('StrictMode(효과 두 번)에서도 승인 요청은 한 번. 주소 값 그대로 보낸다', async () => {
    vi.mocked(paymentsApi.confirm).mockResolvedValue(approved)
    renderAt(url)

    expect(await screen.findByText('결제가 완료되었습니다')).toBeTruthy()
    expect(screen.getByText('33,000원')).toBeTruthy()
    expect(paymentsApi.confirm).toHaveBeenCalledTimes(1)
    expect(paymentsApi.confirm).toHaveBeenCalledWith({ orderNo, paymentKey: 'tgen_fake_key', amount: 33000 })
  })

  it('결과 모름이 계속되면 3초·6초 뒤 자동으로 다시 묻고, 그래도 모르면 "다시 확인" → 승인', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    vi.mocked(paymentsApi.confirm).mockRejectedValue(new ApiError(502, 'PG_TIMEOUT', '결제를 확인하고 있습니다'))
    renderAt(url)

    await act(async () => {
      await vi.advanceTimersByTimeAsync(9500)
    })
    expect(paymentsApi.confirm).toHaveBeenCalledTimes(3)
    const retry = await screen.findByRole('button', { name: '다시 확인' })

    vi.mocked(paymentsApi.confirm).mockResolvedValue(approved)
    fireEvent.click(retry)

    expect(await screen.findByText('결제가 완료되었습니다')).toBeTruthy()
    expect(paymentsApi.confirm).toHaveBeenCalledTimes(4)
  })

  it('분명한 거절은 다시 묻지 않고 실패 안내', async () => {
    vi.mocked(paymentsApi.confirm).mockRejectedValue(new ApiError(409, 'PAYMENT_AMOUNT_MISMATCH', '결제 금액이 주문 금액과 다릅니다'))
    renderAt(url)

    expect(await screen.findByText('결제 금액이 주문 금액과 다릅니다')).toBeTruthy()
    expect(paymentsApi.confirm).toHaveBeenCalledTimes(1)
  })

  it('주소 값이 틀리면(금액이 숫자가 아님) 서버에 묻지 않는다', async () => {
    renderAt(`/payment/success?paymentKey=tgen_fake_key&orderId=${orderNo}&amount=abc`)

    expect(await screen.findByText(/결제 정보가 올바르지 않습니다/)).toBeTruthy()
    expect(paymentsApi.confirm).not.toHaveBeenCalled()
  })
})