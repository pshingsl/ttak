import { z } from 'zod'
import { idSchema, localDateTimeSchema, wonSchema } from './envelope'
import { post } from './http'

/**
 * 주문 생성·결제 승인 API (api.md 4.7, 4.8, FR-ORD-02~05). 로그인한 회원만.
 *
 * 흐름: 주문 생성(결제 READY, orderNo 발급) → Toss 결제창 → successUrl로 돌아옴 → 결제 승인.
 * 금액은 항상 **서버가 계산한 값**이다. 화면은 서버 totalAmount를 결제창에 그대로 넘긴다 (FR-ORD-04).
 */

/** 배송지. 서버가 앞뒤 공백·전화번호 하이픈을 지우고 검사한다 (백엔드 ShippingAddressRequest) */
export interface ShippingAddressInput {
  receiver: string
  phone: string
  zipCode: string
  address: string
  /** 선택. 비었으면 null로 보낸다 */
  addressDetail: string | null
}

export interface OrderCreateInput {
  /** 1~50개, 겹치지 않게. 순서대로 주문명의 "첫 상품"이 정해진다 (api.md 4.7) */
  cartItemIds: number[]
  shippingAddress: ShippingAddressInput
}

/** 주문 생성 응답 (백엔드 OrderCreateResponse) */
export const orderCreatedSchema = z.object({
  paymentId: idSchema,
  /** Toss orderId로 쓴다 (ORD-yyyyMMdd-UUID, 45자) */
  orderNo: z.string().regex(/^[A-Za-z0-9_-]{6,64}$/),
  /** 서버가 지금 상품 가격으로 다시 계산한 결제 금액. 장바구니에서 본 금액과 다를 수 있다 */
  totalAmount: wonSchema,
  /** Toss 결제창에 보낼 주문명 (100자 이내로 서버가 맞춤) */
  orderName: z.string().min(1).max(100),
  sellerOrders: z.array(
    z.object({
      sellerName: z.string(),
      itemAmount: wonSchema,
      shippingFee: wonSchema,
    }),
  ),
})
export type OrderCreated = z.infer<typeof orderCreatedSchema>

export interface PaymentConfirmInput {
  orderNo: string
  paymentKey: string
  amount: number
}

/** 결제 승인 응답 (백엔드 PaymentConfirmResponse). 200이면 항상 승인 완료 */
export const paymentApprovedSchema = z.object({
  paymentId: idSchema,
  status: z.literal('APPROVED'),
  approvedAt: localDateTimeSchema,
  totalAmount: wonSchema,
})
export type PaymentApproved = z.infer<typeof paymentApprovedSchema>

/**
 * 결제 승인 요청의 제한 시간. 서버는 Toss 조회·승인을 각각 연결 3초 + 응답 10초로 부르므로(POL-30)
 * 최대 약 26초가 걸릴 수 있다. 기본 10초로 끊으면 서버는 승인했는데 화면만 "모름"이 되는 일이 잦아진다
 */
export const PAYMENT_CONFIRM_TIMEOUT_MS = 30_000

export const ordersApi = {
  /**
   * 주문 생성 (api.md 4.7). 오류: 항목 수·배송지 형식(400), 내 장바구니가 아님(404 CART_ITEM_NOT_FOUND),
   * 자기 상품(409 SELF_PURCHASE_NOT_ALLOWED), 판매 중이 아님(409 PRODUCT_NOT_ON_SALE). 실패하면 아무것도 만들지 않는다
   */
  create: (input: OrderCreateInput) => post('/orders', orderCreatedSchema, input),
}

export const paymentsApi = {
  /**
   * 결제 승인 (api.md 4.8). 같은 요청을 여러 번 보내도 서버가 한 번만 처리한다 (FR-ORD-05).
   * 502 PG_TIMEOUT이면 결과를 모르는 것이라 같은 요청을 다시 보내면 된다 (POL-39)
   */
  confirm: (input: PaymentConfirmInput) =>
    post('/payments/confirm', paymentApprovedSchema, input, { timeout: PAYMENT_CONFIRM_TIMEOUT_MS }),

  /**
   * 결제 다시 확인 (api.md 4.8-3, FR-ORD-10). 주문 내역의 "결제 확인 중" 주문에서 부른다.
   * 본문 없음: 서버가 저장된 키·금액으로 Toss에 확인한다. 응답·오류는 승인과 같다 (PG_TIMEOUT이면 아직 모름).
   * 서버가 Toss를 조회한 뒤 승인까지 부를 수 있어서 제한 시간은 승인과 같게 30초
   */
  recheck: (paymentId: number) =>
    post(`/payments/${paymentId}/recheck`, paymentApprovedSchema, undefined, { timeout: PAYMENT_CONFIRM_TIMEOUT_MS }),
}