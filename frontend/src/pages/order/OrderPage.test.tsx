// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cartApi, type Cart } from '../../api/cart'
import { ordersApi, type OrderCreated } from '../../api/orders'
import OrderPage from './OrderPage'
import { openTossPayment, TossPaymentError } from './tossPayment'

/**
 * 주문서 화면 테스트 (F-1-4). 서버와 Toss는 가짜로 바꾼다. 값은 모두 가짜 (conventions.md 16장).
 * 확인하는 것: 두 번 눌러도 주문은 하나, 금액이 같으면 바로 결제창, 다르면 확인 창, 결제창을 닫으면 다시 누를 수 있음
 */
vi.mock('../../api/cart', () => ({ cartApi: { get: vi.fn() } }))
vi.mock('../../api/orders', () => ({ ordersApi: { create: vi.fn() } }))
vi.mock('./tossPayment', async (importOriginal) => ({
  ...(await importOriginal<typeof import('./tossPayment')>()),
  openTossPayment: vi.fn(),
}))

// 카카오 우편번호 검색 대신: 검색 창이 열리면 바로 가짜 주소를 고른 것으로 한다
vi.mock('./kakaoPostcode', () => ({
  embedPostcode: vi.fn((_element: HTMLElement, onSelect: (s: { zipCode: string; address: string }) => void) => {
    onSelect({ zipCode: '01234', address: '서울 테스트구 가짜로 1 (가짜동)' })
    return Promise.resolve()
  }),
}))

const cart: Cart = {
  sellerGroups: [
    {
      sellerId: 2,
      sellerName: '테스트공방',
      items: [
        { cartItemId: 12, productId: 102, name: '테스트 지갑', price: 30000, quantity: 1, amount: 30000, shippingFee: 3000, mainImageUrl: null, orderable: true },
        { cartItemId: 13, productId: 104, name: '판매 끝난 스카프', price: 20000, quantity: 1, amount: 20000, shippingFee: 3000, mainImageUrl: null, orderable: false },
      ],
      itemAmount: 30000,
      shippingFee: 3000,
    },
  ],
  totalAmount: 33000,
}

function order(totalAmount: number, n = 1): OrderCreated {
  return {
    paymentId: 500 + n,
    orderNo: `ORD-20261223-0000000000000000000000000000000${n}`,
    totalAmount,
    orderName: '테스트 지갑',
    sellerOrders: [{ sellerName: '테스트공방', itemAmount: totalAmount - 3000, shippingFee: 3000 }],
  }
}

async function renderAndFill() {
  render(
    <StrictMode>
      <MemoryRouter>
        <OrderPage />
      </MemoryRouter>
    </StrictMode>,
  )
  const pay = await screen.findByRole('button', { name: '33,000원 결제하기' })
  fireEvent.change(screen.getByRole('textbox', { name: /받는 분/ }), { target: { value: '홍길동' } })
  fireEvent.change(screen.getByRole('textbox', { name: /연락처/ }), { target: { value: '01000000000' } })
  fireEvent.click(screen.getByRole('button', { name: '주소 검색' }))
  await waitFor(() => expect(screen.getByRole('textbox', { name: /^주소/ })).toHaveProperty('value', '서울 테스트구 가짜로 1 (가짜동)'))
  return pay
}

describe('OrderPage', () => {
  beforeEach(() => {
    vi.mocked(cartApi.get).mockResolvedValue(cart)
    vi.mocked(openTossPayment).mockReturnValue(new Promise(() => undefined)) // 실제로는 페이지가 옮겨 가서 돌아오지 않음
  })
  afterEach(() => {
    cleanup()
    vi.resetAllMocks()
  })

  it('배송지가 비었으면 주문을 만들지 않고 칸 아래에 알린다', async () => {
    render(
      <MemoryRouter>
        <OrderPage />
      </MemoryRouter>,
    )
    fireEvent.click(await screen.findByRole('button', { name: '33,000원 결제하기' }))

    expect(await screen.findByText('받는 분 이름을 입력해 주세요')).toBeTruthy()
    expect(ordersApi.create).not.toHaveBeenCalled()
  })

  it('연락처는 숫자만 들어가고 자동으로 하이픈, 받는 분에 숫자를 치면 바로 안내', async () => {
    render(
      <MemoryRouter>
        <OrderPage />
      </MemoryRouter>,
    )
    await screen.findByRole('button', { name: '33,000원 결제하기' })

    const phone = screen.getByRole('textbox', { name: /연락처/ })
    fireEvent.change(phone, { target: { value: '010abc12345678' } })
    expect(phone).toHaveProperty('value', '010-1234-5678')

    fireEvent.change(screen.getByRole('textbox', { name: /받는 분/ }), { target: { value: '홍길동2' } })
    expect(screen.getByText('한글 또는 영문으로 입력해 주세요 (숫자·특수문자는 쓸 수 없어요)')).toBeTruthy()
    expect(screen.getByRole('textbox', { name: /받는 분/ })).toHaveProperty('value', '홍길동2') // 글자는 지우지 않음
  })

  it('우편번호·주소는 직접 고칠 수 없고, 고르지 않으면 "주소 검색" 안내', async () => {
    render(
      <MemoryRouter>
        <OrderPage />
      </MemoryRouter>,
    )
    fireEvent.click(await screen.findByRole('button', { name: '33,000원 결제하기' }))

    expect(screen.getByRole('textbox', { name: /^주소/ })).toHaveProperty('readOnly', true)
    expect(screen.getByRole('textbox', { name: /우편번호/ })).toHaveProperty('readOnly', true)
    expect(await screen.findByText('주소 검색으로 주소를 골라 주세요')).toBeTruthy()
    expect(ordersApi.create).not.toHaveBeenCalled()
  })

  it('두 번 빠르게 눌러도 주문은 하나. 주문 가능한 상품만, 서버 금액이 같으면 바로 결제창', async () => {
    vi.mocked(ordersApi.create).mockResolvedValue(order(33000))
    const pay = await renderAndFill()

    // 두 클릭을 화면을 다시 그리기 전에 연달아 보낸다 (act 하나 안). 버튼이 꺼지기 전이라 useRef만 막을 수 있다
    act(() => {
      fireEvent.click(pay)
      fireEvent.click(pay)
    })

    await waitFor(() => expect(openTossPayment).toHaveBeenCalledTimes(1))
    expect(ordersApi.create).toHaveBeenCalledTimes(1)
    expect(ordersApi.create).toHaveBeenCalledWith({
      cartItemIds: [12], // 구매 불가 13은 빠짐
      shippingAddress: { receiver: '홍길동', phone: '01000000000', zipCode: '01234', address: '서울 테스트구 가짜로 1 (가짜동)', addressDetail: null },
    })
    expect(openTossPayment).toHaveBeenCalledWith({ orderNo: order(33000).orderNo, orderName: '테스트 지갑', amount: 33000 })
  })

  it('서버 금액이 다르면 결제창을 열기 전에 확인 창. 확인하면 서버 금액으로 결제창', async () => {
    vi.mocked(ordersApi.create).mockResolvedValue(order(38000))
    fireEvent.click(await renderAndFill())

    expect(await screen.findByText('33,000원 → 38,000원')).toBeTruthy()
    expect(openTossPayment).not.toHaveBeenCalled()

    fireEvent.click(screen.getByRole('button', { name: '38,000원 결제하기' }))
    await waitFor(() => expect(openTossPayment).toHaveBeenCalledWith(expect.objectContaining({ amount: 38000 })))
  })

  it('결제창을 닫으면 안내하고, 다시 누르면 주문을 새로 만든다 (같은 orderNo를 다시 쓰지 않음)', async () => {
    vi.mocked(ordersApi.create).mockResolvedValueOnce(order(33000, 1)).mockResolvedValueOnce(order(33000, 2))
    vi.mocked(openTossPayment).mockRejectedValueOnce(
      new TossPaymentError('PAY_PROCESS_CANCELED', '결제를 취소했습니다. 다시 결제하려면 결제하기를 눌러 주세요.'),
    )
    const pay = await renderAndFill()

    fireEvent.click(pay)
    expect(await screen.findByText('결제를 취소했습니다. 다시 결제하려면 결제하기를 눌러 주세요.')).toBeTruthy()

    fireEvent.click(await screen.findByRole('button', { name: '33,000원 결제하기' }))
    await waitFor(() => expect(openTossPayment).toHaveBeenCalledTimes(2))
    expect(ordersApi.create).toHaveBeenCalledTimes(2)
    expect(vi.mocked(openTossPayment).mock.calls[1]?.[0].orderNo).toBe(order(33000, 2).orderNo)
  })
})