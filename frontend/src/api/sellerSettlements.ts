import { z } from 'zod'
import { idSchema, localDateSchema, localDateTimeSchema, pageSchema, wonSchema } from './envelope'
import { get } from './http'

/**
 * 판매자 정산 조회 API (api.md 4.12, 4.13, 4.14, FR-STL-10). 승인된 판매자만 (/api/seller/**).
 *
 * [금액] 화면은 서버가 준 금액을 그대로 보여 준다. 합계·지급 금액을 화면에서 다시 계산하지 않는다 (conventions.md 14장).
 *        요율은 1% = 100인 정수(bps)로 온다 (api.md 1.6)
 */

/** 정산 상태. HELD·CARRIED_OVER는 P2라 지금은 오지 않지만, 오면 이름을 보여 줄 수 있게 받는다 */
export const settlementStatusSchema = z.enum(['PENDING', 'CONFIRMED', 'PAID', 'HELD', 'CARRIED_OVER'])
export type SettlementStatus = z.infer<typeof settlementStatusSchema>

/** 정산 항목 종류. 환불 차감·조정은 P2 */
export const settlementItemTypeSchema = z.enum(['SALE', 'SHIPPING_FEE', 'CARRY_OVER', 'REFUND_DEDUCTION', 'SHIPPING_FEE_REFUND', 'ADJUSTMENT'])
export type SettlementItemType = z.infer<typeof settlementItemTypeSchema>

export const settlementSummarySchema = z.object({
  /** 아직 어떤 정산에도 들어가지 않은 금액 합계 (음수면 0) */
  pendingBalance: wonSchema,
  /** 미수금: 정산 대기 합계가 음수일 때 그 절댓값 (POL-22) */
  outstandingAmount: wonSchema,
  /** 지급 대기·보내는 중 지급의 가장 이른 지급일. 없으면 null */
  nextPayoutDate: localDateSchema.nullable(),
  lastSettlement: z
    .object({
      settlementId: idSchema,
      periodStart: localDateTimeSchema,
      payoutAmount: wonSchema,
      status: settlementStatusSchema,
    })
    .nullable(),
})
export type SettlementSummary = z.infer<typeof settlementSummarySchema>

const settlementFields = {
  settlementId: idSchema,
  /** 정산 기간 [periodStart, periodEnd). 끝은 다음 기간의 시작이라 화면에는 하루 전 날짜로 보인다 */
  periodStart: localDateTimeSchema,
  periodEnd: localDateTimeSchema,
  totalSaleAmount: wonSchema,
  totalFeeAmount: wonSchema,
  totalFeeVatAmount: wonSchema,
  totalAdjustmentAmount: wonSchema,
  carryOverAmount: wonSchema,
  /** 지급 금액 = 판매 - 수수료 - 수수료 부가세 + 조정 + 이월 (서버가 계산한 값) */
  payoutAmount: wonSchema,
  /** 2차 확정 전(PENDING)이면 null */
  payoutDate: localDateSchema.nullable(),
  status: settlementStatusSchema,
}

export const settlementSchema = z.object(settlementFields)
export type Settlement = z.infer<typeof settlementSchema>

export const settlementItemSchema = z.object({
  settlementItemId: idSchema,
  itemType: settlementItemTypeSchema,
  /** 판매·환불 항목에만 있다. 배송비·이월 항목은 null */
  productName: z.string().nullable(),
  saleAmount: wonSchema,
  /** 주문 시점 요율 (1% = 100). 판매 항목에만 있다 */
  feeRateBps: z.number().int().nullable(),
  feeAmount: wonSchema,
  feeVatAmount: wonSchema,
  settleAmount: wonSchema,
  confirmedAt: localDateTimeSchema.nullable(),
})
export type SettlementItem = z.infer<typeof settlementItemSchema>

export const settlementDetailSchema = z.object({ ...settlementFields, items: z.array(settlementItemSchema) })
export type SettlementDetail = z.infer<typeof settlementDetailSchema>

export interface SettlementSearch {
  /** 정산 기간 시작일 기준 [from, to). 둘 다 있거나 둘 다 없다. 형식 2026-11-01 */
  from: string | null
  to: string | null
  status: SettlementStatus | null
  page: number
  size: number
}

export const sellerSettlementApi = {
  /** 정산 요약 (api.md 4.12) */
  summary: (signal?: AbortSignal) => get('/seller/settlement-summary', settlementSummarySchema, { signal }),

  /**
   * 정산 내역 (api.md 4.13). 기간 시작이 늦은 정산부터.
   * 오류: 기간 한쪽만, 최대 기간 초과, from이 to보다 앞이 아님 → 400 INVALID_INPUT (fields: from·to)
   */
  list: (search: SettlementSearch, signal?: AbortSignal) =>
    get('/seller/settlements', pageSchema(settlementSchema), {
      params: {
        from: search.from ?? undefined,
        to: search.to ?? undefined,
        status: search.status ?? undefined,
        page: search.page,
        size: search.size,
      },
      signal,
    }),

  /** 정산 상세 (api.md 4.14). 없거나 남의 정산이면 404 SETTLEMENT_NOT_FOUND */
  detail: (settlementId: number, signal?: AbortSignal) =>
    get(`/seller/settlements/${settlementId}`, settlementDetailSchema, { signal }),
}