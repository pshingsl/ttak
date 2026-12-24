import { describe, expect, it } from 'vitest'
import type { OrderItem, SellerOrder } from '../../api/myOrders'
import { canConfirm } from './orderStatus'

/** 값은 모두 가짜 */
const item: OrderItem = {
  orderItemId: 900,
  productId: 101,
  productName: '테스트 지갑',
  unitPrice: 10000,
  quantity: 1,
  amount: 10000,
  status: 'ORDERED',
  autoConfirmAt: null,
  confirmedAt: null,
}
const sellerOrder: SellerOrder = {
  sellerOrderId: 700,
  sellerName: '테스트공방',
  status: 'PAID',
  itemAmount: 10000,
  shippingFee: 3000,
  courier: null,
  trackingNo: null,
  shippedAt: null,
  deliveredAt: null,
  items: [item],
}

describe('canConfirm (FR-CNF-01: 배송 완료 + 아직 확정 안 한 상품만)', () => {
  it('배송 완료 + ORDERED면 확정할 수 있다', () => {
    expect(canConfirm({ ...sellerOrder, status: 'DELIVERED' }, item)).toBe(true)
  })

  it.each(['PAID', 'SHIPPED'] as const)('배송 완료 전(%s)에는 못 한다', (status) => {
    expect(canConfirm({ ...sellerOrder, status }, item)).toBe(false)
  })

  it.each(['CONFIRMED', 'REFUND_REQUESTED', 'REFUNDED'] as const)('이미 %s인 상품은 못 한다', (status) => {
    expect(canConfirm({ ...sellerOrder, status: 'DELIVERED' }, { ...item, status })).toBe(false)
  })
})