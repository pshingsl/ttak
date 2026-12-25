import { z } from 'zod'
import { idSchema, localDateTimeSchema, pageSchema, wonSchema } from './envelope'
import { get, post } from './http'
import { courierSchema, type Courier } from './myOrders'

/**
 * 판매자 주문 관리 API (api.md 4.9, 4.9-1, 4.10, FR-DLV-01·02·03). 승인된 판매자만 (/api/seller/**).
 * 택배사 코드는 구매자 주문(myOrders.ts)과 같은 목록을 쓴다 (백엔드 Courier 하나).
 *
 * [개인정보] 배송지는 발송 전·배송 중(PAID, SHIPPED)에만 온다 (api.md 4.9-1, 10-1 결정). 화면에만 보이고 어디에도 남기지 않는다
 */

/** 판매자가 보는 주문 상태. 결제 전(PAYMENT_PENDING)은 보이지 않고, 조건으로 보내면 400 (api.md 4.9-1) */
export const sellerOrderStatusSchema = z.enum(['PAID', 'SHIPPED', 'DELIVERED', 'CANCELED'])
export type SellerOrderStatus = z.infer<typeof sellerOrderStatusSchema>

const sellerOrderItemSchema = z.object({
  orderItemId: idSchema,
  productId: idSchema,
  /** 주문 시점 이름·가격 (POL-05) */
  productName: z.string(),
  unitPrice: wonSchema,
  quantity: z.number().int(),
  amount: wonSchema,
  status: z.enum(['ORDERED', 'CONFIRMED', 'REFUND_REQUESTED', 'REFUNDED']),
  confirmedAt: localDateTimeSchema.nullable(),
})
export type SellerOrderItem = z.infer<typeof sellerOrderItemSchema>

export const sellerOrderSchema = z.object({
  sellerOrderId: idSchema,
  orderNo: z.string(),
  status: sellerOrderStatusSchema,
  itemAmount: wonSchema,
  shippingFee: wonSchema,
  /** 결제 승인 시각 */
  paidAt: localDateTimeSchema,
  courier: courierSchema.nullable(),
  trackingNo: z.string().nullable(),
  shippedAt: localDateTimeSchema.nullable(),
  deliveredAt: localDateTimeSchema.nullable(),
  /** 발송 전·배송 중에만 있다. 배송 완료·취소면 null (개인정보 최소화) */
  shippingAddress: z
    .object({
      receiver: z.string(),
      phone: z.string(),
      zipCode: z.string(),
      address: z.string(),
      addressDetail: z.string().nullable(),
    })
    .nullable(),
  items: z.array(sellerOrderItemSchema),
})
export type SellerOrder = z.infer<typeof sellerOrderSchema>

const shipResultSchema = z.object({ sellerOrderId: idSchema, status: z.string() })
const deliverResultSchema = z.object({
  sellerOrderId: idSchema,
  status: z.string(),
  deliveredAt: localDateTimeSchema,
  /** 자동 구매 확정 예정 시각 (배송 완료 날짜 + 7일의 00:00, POL-09) */
  autoConfirmAt: localDateTimeSchema,
})

export interface ShipInput {
  courier: Courier
  /** 숫자 10~14자리 (하이픈·공백은 화면에서 지우고 보낸다) */
  trackingNo: string
}

export const sellerOrderApi = {
  /** 내 판매자별 주문 (api.md 4.9-1). 결제된 주문만, 최신순. status 없으면 모두 */
  list: (status: SellerOrderStatus | null, page: number, size: number, signal?: AbortSignal) =>
    get('/seller/orders', pageSchema(sellerOrderSchema), { params: { status: status ?? undefined, page, size }, signal }),

  /**
   * 발송 처리 (api.md 4.9). 같은 택배사·송장번호로 다시 보내면 200 (아무것도 바꾸지 않음).
   * 오류: 형식(400 INVALID_INPUT, fields: courier·trackingNo), 없거나 남의 주문(404 SELLER_ORDER_NOT_FOUND),
   *       발송할 수 없는 상태 또는 이미 다른 값으로 발송함(409 SELLER_ORDER_NOT_PAID)
   */
  ship: (sellerOrderId: number, input: ShipInput) => post(`/seller/orders/${sellerOrderId}/ship`, shipResultSchema, input),

  /**
   * 배송 완료 처리 (api.md 4.10). 이미 배송 완료면 200 + 처음 값.
   * 오류: 발송 상태가 아님(409 SELLER_ORDER_NOT_SHIPPED), 발송 후 정해진 시간 전(409 DELIVERY_TOO_EARLY, POL-09)
   */
  deliver: (sellerOrderId: number) => post(`/seller/orders/${sellerOrderId}/deliver`, deliverResultSchema),
}