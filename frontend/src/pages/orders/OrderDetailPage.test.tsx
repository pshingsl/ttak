// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/envelope'
import { myOrdersApi, type OrderDetail } from '../../api/myOrders'
import { paymentsApi } from '../../api/orders'
import OrderDetailPage from './OrderDetailPage'

/**
 * 주문 상세 화면 테스트 (F-1-5). 서버는 가짜로 바꾼다. 값은 모두 가짜 (conventions.md 16장).
 * 확인하는 것: 확정 버튼은 배송 완료 + 확정 전 상품에만, 확인 창 뒤에만 확정, 두 번 눌러도 한 번, 확정 뒤 다시 불러오기,
 *             결과 모름 결제의 "결제 확인"
 */
vi.mock('../../api/myOrders', () => ({ myOrdersApi: { detail: vi.fn(), confirm: vi.fn() } }))
vi.mock('../../api/orders', () => ({ paymentsApi: { recheck: vi.fn() } }))

function detail(overrides: Partial<{ deliveredStatus: 'ORDERED' | 'CONFIRMED' }> = {}): OrderDetail {
  return {
    paymentId: 500,
    orderNo: 'ORD-20261224-00000000000000000000000000000001',
    orderName: '테스트 지갑 외 1건',
    status: 'APPROVED',
    totalAmount: 36000,
    orderedAt: '2026-12-10T14:02:40',
    approvedAt: '2026-12-10T14:03:12',
    shippingAddress: { receiver: '홍길동', phone: '01000000000', zipCode: '01234', address: '서울 테스트구 가짜로 1', addressDetail: null },
    sellerOrders: [
      {
        sellerOrderId: 700,
        sellerName: '테스트공방',
        status: 'DELIVERED',
        itemAmount: 20000,
        shippingFee: 3000,
        courier: 'CJ',
        trackingNo: '123456789012',
        shippedAt: '2026-12-11T09:00:00',
        deliveredAt: '2026-12-12T15:00:00',
        items: [
          {
            orderItemId: 900, productId: 101, productName: '테스트 지갑', unitPrice: 20000, quantity: 1, amount: 20000,
            status: overrides.deliveredStatus ?? 'ORDERED', autoConfirmAt: '2026-12-19T00:00:00',
            confirmedAt: overrides.deliveredStatus === 'CONFIRMED' ? '2026-12-13T10:00:00' : null,
          },
        ],
      },
      {
        sellerOrderId: 701,
        sellerName: '다른공방',
        status: 'SHIPPED',
        itemAmount: 10000,
        shippingFee: 3000,
        courier: 'HANJIN',
        trackingNo: '987654321098',
        shippedAt: '2026-12-11T09:00:00',
        deliveredAt: null,
        items: [
          { orderItemId: 901, productId: 102, productName: '테스트 머그컵', unitPrice: 10000, quantity: 1, amount: 10000,
            status: 'ORDERED', autoConfirmAt: null, confirmedAt: null },
        ],
      },
    ],
  }
}

function renderAt(path = '/orders/500') {
  render(
    <StrictMode>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/orders/:paymentId" element={<OrderDetailPage />} />
        </Routes>
      </MemoryRouter>
    </StrictMode>,
  )
}

describe('OrderDetailPage', () => {
  beforeEach(() => vi.mocked(myOrdersApi.detail).mockResolvedValue(detail()))
  afterEach(() => {
    cleanup()
    vi.resetAllMocks()
  })

  it('확정 버튼은 배송 완료 + 확정 전 상품에만. 자동 확정 날짜와 송장(택배사 이름)을 보여준다', async () => {
    renderAt()

    expect(await screen.findAllByRole('button', { name: '구매 확정' })).toHaveLength(1) // 배송 중인 머그컵에는 없음
    expect(screen.getByText('2026-12-19 (토)에 자동으로 확정됩니다')).toBeTruthy()
    expect(screen.getByText(/CJ대한통운/)).toBeTruthy()
    expect(screen.getByText(/한진택배/)).toBeTruthy()
    expect(screen.getByText(/010-0000-0000/)).toBeTruthy() // 숫자만 온 연락처에 하이픈
  })

  it('확인 창에서 취소하면 확정하지 않는다', async () => {
    renderAt()
    fireEvent.click(await screen.findByRole('button', { name: '구매 확정' }))

    expect(await screen.findByText('구매를 확정할까요?')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: '취소' }))

    await waitFor(() => expect(screen.queryByText('구매를 확정할까요?')).toBeNull())
    expect(myOrdersApi.confirm).not.toHaveBeenCalled()
  })

  it('확인 창에서 확정을 두 번 빠르게 눌러도 요청은 하나. 확정 뒤 주문을 다시 불러와 확정 표시', async () => {
    vi.mocked(myOrdersApi.confirm).mockResolvedValue({ orderItemId: 900, status: 'CONFIRMED', confirmedAt: '2026-12-13T10:00:00' })
    renderAt()
    fireEvent.click(await screen.findByRole('button', { name: '구매 확정' }))
    const dialogConfirm = within확인창()

    vi.mocked(myOrdersApi.detail).mockResolvedValue(detail({ deliveredStatus: 'CONFIRMED' }))
    act(() => {
      fireEvent.click(dialogConfirm)
      fireEvent.click(dialogConfirm)
    })

    expect(await screen.findByText('테스트 지갑 구매를 확정했습니다.')).toBeTruthy()
    expect(myOrdersApi.confirm).toHaveBeenCalledTimes(1)
    expect(myOrdersApi.confirm).toHaveBeenCalledWith(900)
    expect(await screen.findByText('구매 확정 2026-12-13 10:00')).toBeTruthy()
    // 확인 창이 닫히는 애니메이션이 끝나면 "구매 확정" 버튼은 하나도 없어야 한다 (확정한 상품의 버튼이 사라짐)
    await waitFor(() => expect(screen.queryByRole('button', { name: '구매 확정' })).toBeNull())
  })

  it('배송 완료 전이라고 거절되면 안내하고 다시 불러온다', async () => {
    vi.mocked(myOrdersApi.confirm).mockRejectedValue(new ApiError(409, 'ORDER_ITEM_NOT_DELIVERED', '배송 완료 전입니다'))
    renderAt()
    fireEvent.click(await screen.findByRole('button', { name: '구매 확정' }))
    fireEvent.click(within확인창())

    expect(await screen.findByText('아직 배송이 끝나지 않은 상품입니다. 배송 완료 뒤 확정할 수 있습니다.')).toBeTruthy()
    await waitFor(() => expect(vi.mocked(myOrdersApi.detail).mock.calls.length).toBeGreaterThanOrEqual(2))
  })

  it('없거나 남의 주문(404)이면 "주문을 찾을 수 없습니다", 숫자가 아닌 주소는 서버에 묻지 않는다', async () => {
    vi.mocked(myOrdersApi.detail).mockRejectedValue(new ApiError(404, 'PAYMENT_NOT_FOUND', '결제를 찾을 수 없습니다'))
    renderAt()
    expect(await screen.findByText('주문을 찾을 수 없습니다')).toBeTruthy()

    cleanup()
    vi.mocked(myOrdersApi.detail).mockClear()
    renderAt('/orders/abc')
    expect(await screen.findByText('주문을 찾을 수 없습니다')).toBeTruthy()
    expect(myOrdersApi.detail).not.toHaveBeenCalled()
  })

  it('결과 모름 결제(READY)면 "결제 확인"이 보이고, 승인되면 다시 불러와 상품 준비 중으로', async () => {
    const base = detail()
    const unknown: OrderDetail = {
      ...base,
      status: 'READY',
      approvedAt: null,
      sellerOrders: base.sellerOrders.map((so) => ({
        ...so, status: 'PAYMENT_PENDING', courier: null, trackingNo: null, shippedAt: null, deliveredAt: null,
        items: so.items.map((it) => ({ ...it, status: 'ORDERED', autoConfirmAt: null, confirmedAt: null })),
      })),
    }
    vi.mocked(myOrdersApi.detail).mockResolvedValue(unknown)
    vi.mocked(paymentsApi.recheck).mockResolvedValue({ paymentId: 500, status: 'APPROVED', totalAmount: 36000, approvedAt: '2026-12-25T10:00:00' })
    renderAt()

    expect(await screen.findByText('결제 결과를 확인하지 못한 주문입니다')).toBeTruthy()
    expect(screen.queryByRole('button', { name: '구매 확정' })).toBeNull() // 결제 확인 전에는 확정 없음
    vi.mocked(myOrdersApi.detail).mockResolvedValue({ ...base, sellerOrders: base.sellerOrders.map((so) => ({ ...so, status: 'PAID' })) })
    fireEvent.click(screen.getByRole('button', { name: '결제 확인' }))

    expect(await screen.findByText('결제가 확인되었습니다.')).toBeTruthy()
    await waitFor(() => expect(screen.queryByText('결제 결과를 확인하지 못한 주문입니다')).toBeNull())
    expect(paymentsApi.recheck).toHaveBeenCalledWith(500)
  })

  it('"결제 확인"에서 승인되지 않으면 주문 내용을 치우고 안내와 장바구니·주문 내역 링크만', async () => {
    const base = detail()
    vi.mocked(myOrdersApi.detail).mockResolvedValue({ ...base, status: 'READY', approvedAt: null })
    vi.mocked(paymentsApi.recheck).mockRejectedValue(new ApiError(502, 'PG_APPROVAL_FAILED', '가짜 실패'))
    renderAt()
    fireEvent.click(await screen.findByRole('button', { name: '결제 확인' }))

    expect(await screen.findByText(/결제가 승인되지 않아/)).toBeTruthy()
    expect(screen.queryByText('테스트공방')).toBeNull() // 주문 내용이 남아 있지 않다
    expect(screen.getByRole('link', { name: '장바구니로' }).getAttribute('href')).toBe('/cart')
    expect(screen.getByRole('link', { name: '주문 내역으로' }).getAttribute('href')).toBe('/orders')
  })
})

/** 확인 창 안의 "구매 확정" 버튼 (화면의 같은 이름 버튼과 구별) */
function within확인창(): HTMLElement {
  const dialog = screen.getByRole('dialog')
  const button = Array.from(dialog.querySelectorAll('button')).find((b) => b.textContent === '구매 확정')
  if (!button) {
    throw new Error('확인 창에 구매 확정 버튼이 없습니다')
  }
  return button
}