import type { Cart } from '../../api/cart'

/** 한 주문에 담을 수 있는 장바구니 항목 수 (api.md 4.7, S-08, 백엔드 OrderSheet.MAX_LINES) */
export const ORDER_MAX_LINES = 50

/**
 * 주문할 장바구니 항목 ID: 주문 가능한 것 전체 (F-1-3 결정), 화면에 보이는 순서대로.
 * 순서가 중요하다: 서버는 첫 항목의 상품명으로 주문명("○○ 외 N건")을 만든다 (api.md 4.7)
 */
export function orderableCartItemIds(cart: Cart): number[] {
  return cart.sellerGroups.flatMap((group) =>
    group.items.filter((line) => line.orderable).map((line) => line.cartItemId),
  )
}