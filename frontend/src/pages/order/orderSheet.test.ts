import { describe, expect, it } from 'vitest'
import type { Cart, CartLine } from '../../api/cart'
import { orderableCartItemIds } from './orderSheet'

function line(cartItemId: number, orderable: boolean): CartLine {
  return {
    cartItemId,
    productId: cartItemId + 100,
    name: `테스트 상품 ${cartItemId}`,
    price: 1000,
    quantity: 1,
    amount: 1000,
    shippingFee: 0,
    mainImageUrl: null,
    orderable,
  }
}

describe('orderableCartItemIds', () => {
  it('구매 불가 상품은 빼고, 화면 순서(판매자 묶음 → 묶음 안) 그대로', () => {
    const cart: Cart = {
      sellerGroups: [
        { sellerId: 2, sellerName: '테스트공방', items: [line(13, false), line(12, true)], itemAmount: 1000, shippingFee: 0 },
        { sellerId: 3, sellerName: '다른공방', items: [line(11, true), line(10, true)], itemAmount: 2000, shippingFee: 0 },
      ],
      totalAmount: 3000,
    }

    expect(orderableCartItemIds(cart)).toEqual([12, 11, 10])
  })
})