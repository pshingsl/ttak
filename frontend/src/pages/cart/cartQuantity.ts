import { z } from 'zod'

/**
 * 장바구니 수량 규칙과 "로그인 뒤 자동으로 담기" 주소 (api.md 4.6-3, F-1-3 결정).
 *
 * [로그인 뒤 자동으로 담기] 로그인하지 않은 사람이 상품 상세에서 "장바구니 담기"를 누르면
 *   /login?returnTo=/products/105?addToCart=2 로 보낸다. 로그인(또는 가입) 뒤 상품 화면으로 돌아오면
 *   주소의 addToCart를 **먼저 지우고** 한 번 담는다 (AddToCart.tsx). 그래서 새로고침·뒤로 가기를 해도 두 번 담기지 않는다.
 */

/** 수량 1~99 (백엔드 CartItem.MIN_QUANTITY, MAX_QUANTITY) */
export const QUANTITY_MIN = 1
export const QUANTITY_MAX = 99

/** 주소에 실어 보내는 "담으려던 수량" 이름 */
export const ADD_TO_CART_PARAM = 'addToCart'

const quantitySchema = z.coerce.number().int().min(QUANTITY_MIN).max(QUANTITY_MAX)

/** 주소의 addToCart 값 → 수량. 없거나 틀리면 null (사용자가 주소를 고쳤을 수 있으므로 확인) */
export function parseAddToCart(params: URLSearchParams): number | null {
  const raw = params.get(ADD_TO_CART_PARAM)
  if (raw === null) {
    return null
  }
  const parsed = quantitySchema.safeParse(raw)
  return parsed.success ? parsed.data : null
}

/** 로그인 화면으로 보낼 주소. 로그인 뒤 상품 화면으로 돌아와 이 수량을 담는다 */
export function loginUrlForAddToCart(productId: number, quantity: number): string {
  const returnTo = `/products/${productId}?${new URLSearchParams({ [ADD_TO_CART_PARAM]: String(quantity) }).toString()}`
  return `/login?${new URLSearchParams({ returnTo }).toString()}`
}