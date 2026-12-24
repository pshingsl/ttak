// @vitest-environment jsdom
import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { myOrdersApi, type OrderSummary } from '../../api/myOrders'
import OrderListPage from './OrderListPage'

/** 주문 목록 화면 테스트 (F-1-5). 서버는 가짜. 값은 모두 가짜 */
vi.mock('../../api/myOrders', () => ({ myOrdersApi: { list: vi.fn() } }))

function summary(paymentId: number, progress: OrderSummary['progress'], confirmableCount = 0): OrderSummary {
  return {
    paymentId,
    orderNo: `ORD-20261224-0000000000000000000000000000000${paymentId % 10}`,
    orderName: `테스트 주문 ${paymentId}`,
    status: 'APPROVED',
    totalAmount: 33000,
    orderedAt: '2026-12-10T14:02:40',
    approvedAt: '2026-12-10T14:03:12',
    progress,
    confirmableCount,
  }
}

function renderAt(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <OrderListPage />
    </MemoryRouter>,
  )
}

describe('OrderListPage', () => {
  afterEach(() => {
    cleanup()
    vi.resetAllMocks()
  })

  it('주문마다 진행 상태 이름, 배송 완료면 "구매 확정할 상품 N개", 상세로 가는 링크', async () => {
    vi.mocked(myOrdersApi.list).mockResolvedValue({
      content: [summary(503, 'DELIVERED', 2), summary(502, 'SHIPPING'), summary(501, 'PREPARING'), summary(500, 'CONFIRMED')],
      page: 0,
      size: 20,
      totalElements: 4,
      totalPages: 1,
    })
    renderAt('/orders')

    expect(await screen.findByText('구매 확정할 상품 2개')).toBeTruthy()
    expect(screen.getByText('배송 완료')).toBeTruthy()
    expect(screen.getByText('배송 중')).toBeTruthy()
    expect(screen.getByText('상품 준비 중')).toBeTruthy()
    expect(screen.getByText('구매 확정')).toBeTruthy()
    expect(screen.getByRole('link', { name: /테스트 주문 503/ }).getAttribute('href')).toBe('/orders/503')
    expect(myOrdersApi.list).toHaveBeenCalledWith(0, 20, expect.anything())
  })

  it('결과 모름 결제는 "결제 확인 중"과 확인 안내를 보여준다 (FR-ORD-10)', async () => {
    vi.mocked(myOrdersApi.list).mockResolvedValue({
      content: [{ ...summary(504, 'PAYMENT_CHECKING'), status: 'READY', approvedAt: null }],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    })
    renderAt('/orders')

    expect(await screen.findByText('결제 확인 중')).toBeTruthy()
    expect(screen.getByText('눌러서 결제를 확인해 주세요')).toBeTruthy()
    expect(screen.getByRole('link', { name: /테스트 주문 504/ }).getAttribute('href')).toBe('/orders/504')
  })

  it('주소의 page는 1부터, API는 0부터. 틀린 page는 1페이지로', async () => {
    vi.mocked(myOrdersApi.list).mockResolvedValue({ content: [], page: 2, size: 20, totalElements: 0, totalPages: 0 })
    renderAt('/orders?page=3')
    expect(await screen.findByText('아직 주문한 상품이 없습니다.')).toBeTruthy()
    expect(myOrdersApi.list).toHaveBeenCalledWith(2, 20, expect.anything())

    cleanup()
    renderAt('/orders?page=abc')
    await screen.findByText('아직 주문한 상품이 없습니다.')
    expect(myOrdersApi.list).toHaveBeenLastCalledWith(0, 20, expect.anything())
  })
})