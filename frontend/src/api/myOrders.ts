import { z } from 'zod'
import { idSchema, localDateTimeSchema, pageSchema, wonSchema } from './envelope'
import { get, post } from './http'

/**
 * 내 주문 목록·상세·구매 확정 API (api.md 4.8-1, 4.8-2, 4.11, FR-ORD-08, FR-CNF-01). 로그인한 회원만.
 * 상태 값은 백엔드 enum과 같은 이름만 받는다 (모르는 값이면 INVALID_RESPONSE. 같은 저장소에서 같이 배포하므로, F-0 약점 ②)
 */

/**
 * 결제 상태. 목록·상세에는 결제된 주문과 **결과 모름**(READY + 키) 결제가 온다 (api.md 4.8-1, 2026-12-25 결정).
 * 결제창을 닫은 READY와 FAILED는 오지 않는다. 그래서 여기서 READY는 항상 "결제 확인 중"이다
 */
export const paymentStatusSchema = z.enum(['READY', 'APPROVED', 'PARTIAL_CANCELED', 'CANCELED'])
export type PaymentStatus = z.infer<typeof paymentStatusSchema>

/**
 * 목록의 진행 상태: 가장 뒤처진 판매자 주문 기준 (백엔드 OrderProgress, F-1-5 결정).
 * PAYMENT_CHECKING은 결과 모름 결제 (2026-12-25 결정). 상세에서 "결제 확인"으로 다시 확인한다
 */
export const orderProgressSchema = z.enum(['PAYMENT_CHECKING', 'PREPARING', 'SHIPPING', 'DELIVERED', 'CONFIRMED', 'CANCELED'])
export type OrderProgress = z.infer<typeof orderProgressSchema>

/** 판매자별 주문 상태 (백엔드 SellerOrderStatus). PAYMENT_PENDING은 결과 모름 결제에서만 보인다 */
export const sellerOrderStatusSchema = z.enum(['PAYMENT_PENDING', 'PAID', 'SHIPPED', 'DELIVERED', 'CANCELED'])
export type SellerOrderStatus = z.infer<typeof sellerOrderStatusSchema>

/** 주문 상품 상태 (백엔드 OrderItemStatus). 환불 두 가지는 P2 */
export const orderItemStatusSchema = z.enum(['ORDERED', 'CONFIRMED', 'REFUND_REQUESTED', 'REFUNDED'])
export type OrderItemStatus = z.infer<typeof orderItemStatusSchema>

/** 택배사 코드 (백엔드 Courier). 화면 이름은 orderStatus.ts */
export const courierSchema = z.enum(['CJ', 'HANJIN', 'LOTTE', 'EPOST', 'LOGEN'])
export type Courier = z.infer<typeof courierSchema>

export const orderSummarySchema = z.object({
  paymentId: idSchema,
  orderNo: z.string(),
  orderName: z.string(),
  status: paymentStatusSchema,
  totalAmount: wonSchema,
  orderedAt: localDateTimeSchema,
  approvedAt: localDateTimeSchema.nullable(),
  progress: orderProgressSchema,
  /** 지금 구매 확정할 수 있는 상품 수 */
  confirmableCount: z.number().int().nonnegative(),
})
export type OrderSummary = z.infer<typeof orderSummarySchema>

const orderItemSchema = z.object({
  orderItemId: idSchema,
  productId: idSchema,
  /** 주문 시점 이름·가격 (POL-05). 지금 상품 정보와 다를 수 있다 */
  productName: z.string(),
  unitPrice: wonSchema,
  quantity: z.number().int(),
  amount: wonSchema,
  status: orderItemStatusSchema,
  /** 배송 완료 때 정해지는 자동 구매 확정 시각 (POL-09). 배송 완료 전에는 null */
  autoConfirmAt: localDateTimeSchema.nullable(),
  confirmedAt: localDateTimeSchema.nullable(),
})
export type OrderItem = z.infer<typeof orderItemSchema>

const sellerOrderSchema = z.object({
  sellerOrderId: idSchema,
  sellerName: z.string(),
  status: sellerOrderStatusSchema,
  itemAmount: wonSchema,
  shippingFee: wonSchema,
  /** 발송 전에는 null */
  courier: courierSchema.nullable(),
  trackingNo: z.string().nullable(),
  shippedAt: localDateTimeSchema.nullable(),
  deliveredAt: localDateTimeSchema.nullable(),
  items: z.array(orderItemSchema),
})
export type SellerOrder = z.infer<typeof sellerOrderSchema>

export const orderDetailSchema = z.object({
  paymentId: idSchema,
  orderNo: z.string(),
  orderName: z.string(),
  status: paymentStatusSchema,
  totalAmount: wonSchema,
  orderedAt: localDateTimeSchema,
  approvedAt: localDateTimeSchema.nullable(),
  /** 내 배송지 (개인정보: 화면에만 보이고 어디에도 남기지 않는다) */
  shippingAddress: z.object({
    receiver: z.string(),
    phone: z.string(),
    zipCode: z.string(),
    address: z.string(),
    addressDetail: z.string().nullable(),
  }),
  sellerOrders: z.array(sellerOrderSchema),
})
export type OrderDetail = z.infer<typeof orderDetailSchema>

export const confirmResultSchema = z.object({
  orderItemId: idSchema,
  status: z.literal('CONFIRMED'),
  confirmedAt: localDateTimeSchema,
})

export const myOrdersApi = {
  /** 내 주문 목록. 결제된 주문 + 결과 모름 결제, 주문 시각 최신순 (api.md 4.8-1). page는 0부터 */
  list: (page: number, size: number, signal?: AbortSignal) =>
    get('/orders', pageSchema(orderSummarySchema), { params: { page, size }, signal }),

  /** 주문 상세. 없거나 남의 것이거나 보이지 않는 결제(결제창을 닫음, 실패)면 404 PAYMENT_NOT_FOUND (api.md 4.8-2) */
  detail: (paymentId: number, signal?: AbortSignal) => get(`/orders/${paymentId}`, orderDetailSchema, { signal }),

  /**
   * 구매 확정 (api.md 4.11). 되돌릴 수 없다 (판매자 정산 항목이 생김). 이미 확정된 상품에 다시 보내면 200 + 처음 확정 시각.
   * 오류: 없거나 남의 것(404 ORDER_ITEM_NOT_FOUND), 배송 완료 전(409 ORDER_ITEM_NOT_DELIVERED)
   */
  confirm: (orderItemId: number) => post(`/order-items/${orderItemId}/confirm`, confirmResultSchema),
}