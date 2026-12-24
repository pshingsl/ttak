// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/envelope'
import { paymentsApi } from '../../api/orders'
import PaymentCheckPanel from './PaymentCheckPanel'

/**
 * "결제 확인" 테스트 (FR-ORD-10). 서버는 가짜로 바꾼다. 값은 모두 가짜 (conventions.md 16장).
 * 확인하는 것: 승인되면 onApproved, 아직 모르면 다시 누를 수 있음, 승인 안 됨이면 onFailed(문장), 두 번 눌러도 한 번
 */
vi.mock('../../api/orders', () => ({ paymentsApi: { recheck: vi.fn() } }))

const recheck = vi.mocked(paymentsApi.recheck)

function approved() {
  return { paymentId: 500, status: 'APPROVED' as const, totalAmount: 36000, approvedAt: '2026-12-25T10:00:00' }
}

const onFailed = vi.fn()

function renderPanel(onApproved = vi.fn()) {
  render(
    <StrictMode>
      <MemoryRouter>
        <PaymentCheckPanel paymentId={500} onApproved={onApproved} onFailed={onFailed} />
      </MemoryRouter>
    </StrictMode>,
  )
  return onApproved
}

beforeEach(() => {
  recheck.mockReset()
  onFailed.mockReset()
})
afterEach(() => {
  cleanup()
})

describe('PaymentCheckPanel', () => {
  it('승인되면 onApproved를 부른다', async () => {
    recheck.mockResolvedValue(approved())
    const onApproved = renderPanel()
    fireEvent.click(screen.getByRole('button', { name: '결제 확인' }))
    await waitFor(() => expect(onApproved).toHaveBeenCalledTimes(1))
    expect(recheck).toHaveBeenCalledWith(500)
  })

  it('아직 모르면(PG_TIMEOUT) 안내하고 다시 누를 수 있다', async () => {
    recheck.mockRejectedValue(new ApiError(502, 'PG_TIMEOUT', '가짜 응답 없음'))
    const onApproved = renderPanel()
    fireEvent.click(screen.getByRole('button', { name: '결제 확인' }))
    expect(await screen.findByText(/아직 결제 결과를 확인하지 못했습니다/)).toBeTruthy()
    expect(screen.getByRole('button', { name: '결제 확인' })).toHaveProperty('disabled', false)
    expect(onApproved).not.toHaveBeenCalled()
    expect(onFailed).not.toHaveBeenCalled()
  })

  it('승인되지 않았으면(PG_APPROVAL_FAILED) onFailed에 다시 주문하라는 문장', async () => {
    recheck.mockRejectedValue(new ApiError(502, 'PG_APPROVAL_FAILED', '가짜 실패'))
    const onApproved = renderPanel()
    fireEvent.click(screen.getByRole('button', { name: '결제 확인' }))
    await waitFor(() => expect(onFailed).toHaveBeenCalledWith(expect.stringMatching(/결제가 승인되지 않아/)))
    expect(onApproved).not.toHaveBeenCalled()
  })

  it('확인할 결제가 없으면(409 PAYMENT_NOT_CHECKABLE) 진행되지 않은 주문이라는 문장', async () => {
    recheck.mockRejectedValue(new ApiError(409, 'PAYMENT_NOT_CHECKABLE', '가짜'))
    renderPanel()
    fireEvent.click(screen.getByRole('button', { name: '결제 확인' }))
    await waitFor(() => expect(onFailed).toHaveBeenCalledWith(expect.stringMatching(/결제가 진행되지 않은 주문입니다/)))
  })

  it('두 번 빨리 눌러도 요청은 한 번', async () => {
    let resolve: (v: ReturnType<typeof approved>) => void = () => {}
    recheck.mockReturnValue(new Promise((r) => (resolve = r)))
    const onApproved = renderPanel()
    const button = screen.getByRole('button', { name: '결제 확인' })
    act(() => {
      fireEvent.click(button)
      fireEvent.click(button) // 같은 그리기 안에서 두 번 (disabled가 아직 안 바뀜)
    })
    expect(recheck).toHaveBeenCalledTimes(1)
    await act(async () => {
      resolve(approved())
      await Promise.resolve()
    })
    await waitFor(() => expect(onApproved).toHaveBeenCalledTimes(1))
  })
})