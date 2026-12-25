import { z } from 'zod'
import type { SellerOrderStatus } from '../../../api/sellerOrders'

/**
 * 판매자 주문 관리 규칙 (api.md 4.9, 4.9-1, 4.10). 서버 규칙과 같게 맞춘다 (백엔드 SellerOrder.TRACKING_NO_REGEX).
 *
 *  - 거르기: 주소창의 status. 없으면 **발송 대기(PAID)부터** (F-2-3 결정: 판매자가 지금 할 일). 전체는 status=ALL
 *  - 송장번호: 숫자만 들어가고(하이픈·공백은 칠 때 버림) 10~14자리
 *  - 배송 완료의 "발송 후 정해진 시간"(POL-09)은 화면에 숫자를 두지 않는다. 서버가 판단하고(409 DELIVERY_TOO_EARLY) 화면은 안내만 (F-2-3 결정)
 */

export type OrderFilter = SellerOrderStatus | 'ALL'

export const DEFAULT_FILTER: OrderFilter = 'PAID'

const filterSchema = z.enum(['ALL', 'PAID', 'SHIPPED', 'DELIVERED', 'CANCELED'])

/** 주소창 값 → 거르기. 없거나 모르는 값이면 발송 대기 */
export function filterOf(value: string | null): OrderFilter {
  const parsed = filterSchema.safeParse(value)
  return parsed.success ? parsed.data : DEFAULT_FILTER
}

/** 거르기 → API 인자 (전체는 null) */
export function statusOfFilter(filter: OrderFilter): SellerOrderStatus | null {
  return filter === 'ALL' ? null : filter
}

/** 판매자 화면의 상태 이름 (구매자 화면과 다르다: 판매자에게 PAID는 "발송 대기") */
export const SELLER_STATUS_LABEL: Record<SellerOrderStatus, string> = {
  PAID: '발송 대기',
  SHIPPED: '배송 중',
  DELIVERED: '배송 완료',
  CANCELED: '취소',
}

export const FILTERS: readonly { value: OrderFilter; label: string }[] = [
  { value: 'PAID', label: '발송 대기' },
  { value: 'SHIPPED', label: '배송 중' },
  { value: 'DELIVERED', label: '배송 완료' },
  { value: 'CANCELED', label: '취소' },
  { value: 'ALL', label: '전체' },
]

export const TRACKING_NO_MIN = 10
export const TRACKING_NO_MAX = 14

/** 송장번호: 숫자만, 14자리에서 멈춘다 */
export function formatTrackingNo(value: string): string {
  return value.replace(/[^0-9]/g, '').slice(0, TRACKING_NO_MAX)
}

/** 송장번호 검사. 맞으면 null */
export function checkTrackingNo(value: string): string | null {
  if (!/^[0-9]{10,14}$/.test(value)) {
    return `송장번호를 숫자 ${TRACKING_NO_MIN}~${TRACKING_NO_MAX}자리로 입력해 주세요`
  }
  return null
}