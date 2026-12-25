// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../../api/envelope'
import { sellerOrderApi, type SellerOrder } from '../../../api/sellerOrders'
import SellerOrderListPage from './SellerOrderListPage'

/**
 * 주문 관리 화면 테스트 (F-2-3). 서버는 가짜로 바꾼다. 값은 모두 가짜 (conventions.md 16장).
 * 확인하는 것: 처음엔 발송 대기, 거르기는 주소창에, 발송 창의 검사와 보내는 값(숫자만), 두 번 눌러도 한 번,
 *             이미 바뀐 주문 안내, 배송 완료는 확인 창 뒤에만, 정해진 시간 전이면 서버 문장, 배송 완료 주문은 배송지를 안 보임
 */
vi.mock('../../../api/sellerOrders', () => ({ sellerOrderApi: { list: vi.fn(), ship: vi.fn(), deliver: vi.fn() } }))

const list = vi.mocked(sellerOrderApi.list)

function order(sellerOrderId: number, overrides: Partial<SellerOrder> = {}): SellerOrder {
  return {
    sellerOrderId,
    orderNo: `ORD-20261225-0000000000000000000000000000${sellerOrderId}`,
    status: 'PAID',
    itemAmount: 20000,
    shippingFee: 3000,
    paidAt: '2026-12-25T10:00:00',
    courier: null,
    trackingNo: null,
    shippedAt: null,
    deliveredAt: null,
    shippingAddress: { receiver: '홍길동', phone: '01000000000', zipCode: '01234', address: '서울 테스트구 가짜로 1', addressDetail: '101호' },
    items: [
      { orderItemId: 900, productId: 101, productName: '테스트 지갑', unitPrice: 10000, quantity: 2, amount: 20000, status: 'ORDERED', confirmedAt: null },
    ],
    ...overrides,
  }
}

function page(content: SellerOrder[]) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 }
}

function WhereAmI() {
  const location = useLocation()
  return <div data-testid="where">{`${location.pathname}${location.search}`}</div>
}

function renderAt(path = '/seller/orders') {
  render(
    <StrictMode>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route
            path="/seller/orders"
            element={
              <>
                <SellerOrderListPage />
                <WhereAmI />
              </>
            }
          />
        </Routes>
      </MemoryRouter>
    </StrictMode>,
  )
}

async function rowOf(text: string): Promise<HTMLElement> {
  const row = (await screen.findByText(text)).closest('li')
  if (!row) throw new Error('줄이 없습니다')
  return row
}

function dialogInput(name: string): HTMLInputElement {
  const element = screen.getByRole('dialog').querySelector<HTMLInputElement>(`input[name="${name}"]`)
  if (!element) throw new Error(`${name} 칸이 없습니다`)
  return element
}

afterEach(() => {
  cleanup()
  vi.resetAllMocks()
})

describe('SellerOrderListPage', () => {
  it('처음엔 발송 대기만. 배송지(연락처 하이픈)·상품·금액. 전체를 누르면 주소창 status=ALL, API는 조건 없이', async () => {
    list.mockResolvedValue(page([order(700)]))
    renderAt()

    const row = await rowOf('테스트 지갑 × 2')
    expect(list).toHaveBeenCalledWith('PAID', 0, 20, expect.anything())
    expect(within(row).getByText('홍길동 · 010-0000-0000')).toBeTruthy()
    expect(within(row).getByText('(01234) 서울 테스트구 가짜로 1 101호')).toBeTruthy()
    expect(within(row).getByText('상품 20,000원 + 배송비 3,000원')).toBeTruthy()
    expect(within(row).getByRole('button', { name: '발송 처리' })).toBeTruthy()

    fireEvent.click(screen.getByRole('button', { name: '전체' }))
    await waitFor(() => expect(screen.getByTestId('where').textContent).toBe('/seller/orders?status=ALL'))
    expect(list).toHaveBeenLastCalledWith(null, 0, 20, expect.anything())
  })

  it('발송 창: 비우고 누르면 칸 오류만. 송장 하이픈은 버리고, 숫자만 보낸다. 두 번 눌러도 한 번', async () => {
    list.mockResolvedValue(page([order(700)]))
    let resolve: (v: { sellerOrderId: number; status: string }) => void = () => {}
    vi.mocked(sellerOrderApi.ship).mockReturnValue(new Promise((r) => (resolve = r)))
    renderAt()
    fireEvent.click(within(await rowOf('테스트 지갑 × 2')).getByRole('button', { name: '발송 처리' }))

    const dialog = await screen.findByRole('dialog')
    fireEvent.click(within(dialog).getByRole('button', { name: '발송 처리' }))
    expect(await within(dialog).findByText('택배사를 골라 주세요')).toBeTruthy()
    expect(within(dialog).getByText('송장번호를 숫자 10~14자리로 입력해 주세요')).toBeTruthy()
    expect(sellerOrderApi.ship).not.toHaveBeenCalled()

    fireEvent.mouseDown(within(dialog).getByRole('combobox', { name: /택배사/ }))
    fireEvent.click(within(screen.getByRole('listbox')).getByRole('option', { name: 'CJ대한통운' }))
    fireEvent.change(dialogInput('trackingNo'), { target: { value: '1234-5678-9012' } })
    expect(dialogInput('trackingNo').value).toBe('123456789012')

    const submit = within(dialog).getByRole('button', { name: '발송 처리' })
    act(() => {
      fireEvent.click(submit)
      fireEvent.click(submit)
    })
    expect(sellerOrderApi.ship).toHaveBeenCalledTimes(1)
    expect(sellerOrderApi.ship).toHaveBeenCalledWith(700, { courier: 'CJ', trackingNo: '123456789012' })

    const callsBefore = list.mock.calls.length
    await act(async () => {
      resolve({ sellerOrderId: 700, status: 'SHIPPED' })
      await Promise.resolve()
    })
    expect(await screen.findByText('발송 처리했습니다. 배송 중 목록에서 볼 수 있습니다.')).toBeTruthy()
    await waitFor(() => expect(list.mock.calls.length).toBeGreaterThan(callsBefore))
  })

  it('이미 발송했거나 바뀐 주문(409 SELLER_ORDER_NOT_PAID)이면 창을 닫고 안내', async () => {
    list.mockResolvedValue(page([order(700)]))
    vi.mocked(sellerOrderApi.ship).mockRejectedValue(new ApiError(409, 'SELLER_ORDER_NOT_PAID', '결제 완료 상태의 주문만 발송할 수 있습니다'))
    renderAt()
    fireEvent.click(within(await rowOf('테스트 지갑 × 2')).getByRole('button', { name: '발송 처리' }))
    const dialog = await screen.findByRole('dialog')
    fireEvent.mouseDown(within(dialog).getByRole('combobox', { name: /택배사/ }))
    fireEvent.click(within(screen.getByRole('listbox')).getByRole('option', { name: '한진택배' }))
    fireEvent.change(dialogInput('trackingNo'), { target: { value: '1234567890' } })
    fireEvent.click(within(dialog).getByRole('button', { name: '발송 처리' }))

    expect(await screen.findByText('이미 발송했거나 발송할 수 없는 주문입니다. 목록을 새로 불러옵니다.')).toBeTruthy()
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
  })

  it('배송 완료는 확인 창 뒤에만, 두 번 눌러도 한 번. 처리하면 서버가 준 자동 확정 날짜를 알린다', async () => {
    list.mockResolvedValue(
      page([order(701, { status: 'SHIPPED', courier: 'LOTTE', trackingNo: '987654321098', shippedAt: '2026-12-11T09:00:00' })]),
    )
    vi.mocked(sellerOrderApi.deliver).mockResolvedValue({
      sellerOrderId: 701,
      status: 'DELIVERED',
      deliveredAt: '2026-12-12T15:00:00',
      autoConfirmAt: '2026-12-19T00:00:00',
    })
    renderAt('/seller/orders?status=SHIPPED')
    const row = await rowOf('테스트 지갑 × 2')
    expect(within(row).getByText('롯데택배')).toBeTruthy()

    fireEvent.click(within(row).getByRole('button', { name: '배송 완료' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: '취소' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
    expect(sellerOrderApi.deliver).not.toHaveBeenCalled()

    fireEvent.click(within(row).getByRole('button', { name: '배송 완료' }))
    const confirm = within(await screen.findByRole('dialog')).getByRole('button', { name: '배송 완료' })
    act(() => {
      fireEvent.click(confirm)
      fireEvent.click(confirm) // 두 번 빠르게 (같은 그리기 안)
    })
    expect(await screen.findByText('배송 완료로 처리했습니다. 2026-12-19 (토)에 자동으로 구매 확정됩니다.')).toBeTruthy()
    expect(sellerOrderApi.deliver).toHaveBeenCalledTimes(1)
    expect(sellerOrderApi.deliver).toHaveBeenCalledWith(701)
  })

  it('발송 후 정해진 시간 전(409 DELIVERY_TOO_EARLY)이면 서버 문장으로 안내', async () => {
    list.mockResolvedValue(page([order(701, { status: 'SHIPPED', courier: 'CJ', trackingNo: '1234567890', shippedAt: '2026-12-25T09:00:00' })]))
    vi.mocked(sellerOrderApi.deliver).mockRejectedValue(
      new ApiError(409, 'DELIVERY_TOO_EARLY', '발송 후 정해진 시간이 지나야 배송 완료 처리를 할 수 있습니다'),
    )
    renderAt('/seller/orders?status=SHIPPED')
    fireEvent.click(within(await rowOf('테스트 지갑 × 2')).getByRole('button', { name: '배송 완료' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: '배송 완료' }))

    expect(await screen.findByText('발송 후 정해진 시간이 지나야 배송 완료 처리를 할 수 있습니다. 나중에 다시 시도해 주세요.')).toBeTruthy()
  })

  it('배송 완료된 주문은 배송지를 보이지 않고(서버도 안 줌) 버튼도 없다', async () => {
    list.mockResolvedValue(
      page([
        order(702, {
          status: 'DELIVERED',
          courier: 'CJ',
          trackingNo: '1234567890',
          shippedAt: '2026-12-11T09:00:00',
          deliveredAt: '2026-12-12T15:00:00',
          shippingAddress: null,
        }),
      ]),
    )
    renderAt('/seller/orders?status=DELIVERED')
    const row = await rowOf('테스트 지갑 × 2')
    expect(within(row).queryByText(/홍길동/)).toBeNull()
    expect(within(row).queryByRole('button')).toBeNull()
    expect(within(row).getByText('2026-12-12 15:00 배송 완료')).toBeTruthy()
  })
})