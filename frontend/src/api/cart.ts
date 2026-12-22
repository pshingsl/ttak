import { z } from 'zod'
import { idSchema, wonSchema } from './envelope'
import { del, get, patch, post } from './http'

/**
 * 장바구니 API (api.md 4.6-3, FR-ORD-01, FR-ORD-09). 로그인한 회원만.
 *
 * 장바구니는 가격을 저장하지 않는다. 조회할 때마다 상품의 **지금 가격**으로 서버가 계산해 준다.
 * 화면은 서버가 준 금액(amount, itemAmount, shippingFee, totalAmount)을 그대로 보여주고 직접 더하지 않는다 (conventions.md 14장).
 */

/** 담기·수량 변경 응답. quantity는 바뀐 뒤의 수량 (담기는 이미 있으면 더한 수량) */
export const cartItemResultSchema = z.object({
  cartItemId: idSchema,
  productId: idSchema,
  quantity: z.number().int(),
})
export type CartItemResult = z.infer<typeof cartItemResultSchema>

/** 장바구니 한 줄 (백엔드 CartLineResponse) */
export const cartLineSchema = z.object({
  cartItemId: idSchema,
  productId: idSchema,
  name: z.string(),
  price: wonSchema,
  quantity: z.number().int(),
  /** 지금 가격 × 수량. 서버가 계산 */
  amount: wonSchema,
  /** 이 상품의 배송비. 묶음 배송비는 판매자 묶음의 shippingFee를 쓴다 (POL-07) */
  shippingFee: wonSchema,
  mainImageUrl: z.string().nullable(),
  /** false면 담은 뒤 판매 중지·삭제됐거나 판매자가 중지됨 → "구매 불가", 합계에서 빠짐 */
  orderable: z.boolean(),
})
export type CartLine = z.infer<typeof cartLineSchema>

/** 판매자 묶음 (백엔드 CartSellerGroupResponse). 금액은 주문할 수 있는 상품만 계산된 값 */
export const cartSellerGroupSchema = z.object({
  sellerId: idSchema,
  sellerName: z.string(),
  items: z.array(cartLineSchema),
  itemAmount: wonSchema,
  /** 그 판매자의 주문 가능 상품 배송비 중 가장 큰 값 하나 (POL-07). 주문 가능 상품이 없으면 0 */
  shippingFee: wonSchema,
})
export type CartSellerGroup = z.infer<typeof cartSellerGroupSchema>

export const cartSchema = z.object({
  sellerGroups: z.array(cartSellerGroupSchema),
  totalAmount: wonSchema,
})
export type Cart = z.infer<typeof cartSchema>

export const cartApi = {
  /** 내 장바구니 (판매자별 묶음, 최근 담은 것부터) */
  get: (signal?: AbortSignal) => get('/cart-items', cartSchema, { signal }),

  /**
   * 담기. 같은 상품이 있으면 수량을 더한다 (응답 quantity는 더한 뒤 수량).
   * 오류: 더한 수량 99 초과·종류 상한(400), 상품 없음·판매 중 아님(404), 자기 상품(409 SELF_PURCHASE_NOT_ALLOWED)
   */
  add: (productId: number, quantity: number) => post('/cart-items', cartItemResultSchema, { productId, quantity }),

  /** 수량을 이 값으로 바꾼다 (더하기 아님, 1~99) */
  changeQuantity: (cartItemId: number, quantity: number) =>
    patch(`/cart-items/${cartItemId}`, cartItemResultSchema, { quantity }),

  /** 빼기. 응답 data는 null */
  remove: (cartItemId: number) => del(`/cart-items/${cartItemId}`, z.null()),
}