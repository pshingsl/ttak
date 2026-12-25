import dayjs from 'dayjs'
import { z } from 'zod'
import { settlementStatusSchema, type SettlementItemType, type SettlementStatus } from '../../../api/sellerSettlements'

/**
 * 판매자 정산 화면 규칙 (api.md 4.12~4.14, F-2-4 결정).
 *
 * [기간 검색] 기준은 정산 기간 **시작일**, 보낼 때는 [from, to) (to는 미포함, conventions.md 6장).
 *  - 빠른 선택: 전체 / 최근 1·3·6개월. "최근 N개월" = 오늘에서 N개월 전 ~ 오늘(포함)
 *  - 직접 날짜: 화면의 "끝 날짜"는 **포함**으로 보여 주고, 보낼 때 하루를 더한다 (사람은 11-01 ~ 11-30을 "11월"로 읽는다)
 *  - 최대 조회 기간(정책 숫자)은 화면에 두지 않는다. 넘으면 서버가 400 INVALID_INPUT(fields.to)로 막고 화면은 그 문장을 보여 준다
 *  - 주소창에 둔다: ?range=3m 또는 ?from=2026-11-01&to=2026-11-30 (to는 포함 날짜), ?status=PAID, ?page=2
 *
 * [금액] 화면은 서버 금액을 그대로 보여 준다. 여기 있는 함수는 표시용(요율 %, 날짜)뿐이고 돈을 계산하지 않는다
 */

export type QuickRange = 'all' | '1m' | '3m' | '6m'

export const QUICK_RANGES: readonly { value: QuickRange; label: string; months: number | null }[] = [
  { value: 'all', label: '전체', months: null },
  { value: '1m', label: '최근 1개월', months: 1 },
  { value: '3m', label: '최근 3개월', months: 3 },
  { value: '6m', label: '최근 6개월', months: 6 },
]

/** 화면이 보는 기간. custom이면 from·to(포함)를 사람이 고른 것 */
export type PeriodChoice = { kind: 'quick'; range: QuickRange } | { kind: 'custom'; from: string; to: string }

const dateSchema = z.iso.date()
const rangeSchema = z.enum(['all', '1m', '3m', '6m'])

/** 주소창 → 기간. 직접 날짜가 맞으면 그것, 아니면 빠른 선택, 그것도 아니면 전체 */
export function periodOf(params: URLSearchParams): PeriodChoice {
  const from = dateSchema.safeParse(params.get('from'))
  const to = dateSchema.safeParse(params.get('to'))
  if (from.success && to.success && from.data <= to.data) {
    return { kind: 'custom', from: from.data, to: to.data }
  }
  const range = rangeSchema.safeParse(params.get('range'))
  return { kind: 'quick', range: range.success ? range.data : 'all' }
}

/** 주소창 → 상태 (없거나 모르는 값이면 전체 = null) */
export function statusOf(params: URLSearchParams): SettlementStatus | null {
  const parsed = settlementStatusSchema.safeParse(params.get('status'))
  return parsed.success ? parsed.data : null
}

/**
 * 기간 → API의 [from, to). today는 'YYYY-MM-DD' (화면이 오늘 날짜를 넘긴다. 테스트에서 고정하려고 인자로 받음)
 * 전체면 둘 다 null
 */
export function toApiRange(period: PeriodChoice, today: string): { from: string | null; to: string | null } {
  if (period.kind === 'custom') {
    return { from: period.from, to: dayjs(period.to).add(1, 'day').format('YYYY-MM-DD') }
  }
  const months = QUICK_RANGES.find((item) => item.value === period.range)?.months ?? null
  if (months === null) {
    return { from: null, to: null }
  }
  return {
    from: dayjs(today).subtract(months, 'month').format('YYYY-MM-DD'),
    to: dayjs(today).add(1, 'day').format('YYYY-MM-DD'), // 오늘 포함
  }
}

/** 정산 기간 표시: [2026-11-16T00:00, 2026-11-23T00:00) → "2026-11-16 ~ 2026-11-22" (끝은 미포함이라 하루 전) */
export function formatPeriod(periodStart: string, periodEnd: string): string {
  return `${dayjs(periodStart).format('YYYY-MM-DD')} ~ ${dayjs(periodEnd).subtract(1, 'day').format('YYYY-MM-DD')}`
}

/** 요율 표시: 1200 → "12%", 1250 → "12.5%", null → "-" (표시만. 수수료는 서버가 계산한 값을 쓴다) */
export function formatRate(bps: number | null): string {
  if (bps === null) {
    return '-'
  }
  return `${(bps / 100).toLocaleString('ko-KR', { maximumFractionDigits: 2 })}%`
}

export const SETTLEMENT_STATUS_LABEL: Record<SettlementStatus, { label: string; color: 'default' | 'info' | 'primary' | 'success' | 'warning' }> = {
  PENDING: { label: '정산 예정', color: 'default' },
  CONFIRMED: { label: '지급 대기', color: 'info' },
  PAID: { label: '지급 완료', color: 'success' },
  HELD: { label: '지급 보류', color: 'warning' },
  CARRIED_OVER: { label: '다음 정산으로 이월', color: 'default' },
}

/** 정산 상태의 쉬운 설명 (상세 화면에서 보여 줌) */
export const SETTLEMENT_STATUS_HELP: Record<SettlementStatus, string> = {
  PENDING: '구매 확정된 주문을 모은 정산입니다. 금액이 확정되면 지급일이 정해집니다.',
  CONFIRMED: '금액이 확정되었습니다. 지급일에 정산 계좌로 보냅니다.',
  PAID: '정산 계좌로 보냈습니다.',
  HELD: '지급이 보류되었습니다. 고객센터로 문의해 주세요.',
  CARRIED_OVER: '지급할 금액이 없어 다음 정산으로 넘겼습니다.',
}

/** 상태 거르기 버튼 (P1에 생기는 상태만) */
export const STATUS_FILTERS: readonly { value: SettlementStatus | null; label: string }[] = [
  { value: null, label: '전체' },
  { value: 'PENDING', label: '정산 예정' },
  { value: 'CONFIRMED', label: '지급 대기' },
  { value: 'PAID', label: '지급 완료' },
]

export const ITEM_TYPE_LABEL: Record<SettlementItemType, string> = {
  SALE: '판매',
  SHIPPING_FEE: '배송비',
  CARRY_OVER: '지난 정산 이월',
  REFUND_DEDUCTION: '환불 차감',
  SHIPPING_FEE_REFUND: '배송비 환불',
  ADJUSTMENT: '조정',
}