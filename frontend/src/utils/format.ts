import dayjs from 'dayjs'

/**
 * 화면 표시용 (conventions.md 14장: 금액은 서버 숫자를 그대로, 표시만 바꾼다. 화면에서 금액을 계산하지 않는다).
 */

/** 30000 → "30,000원" */
export function formatWon(amount: number): string {
  return `${amount.toLocaleString('ko-KR')}원`
}

/** 배송비 표시. 0이면 "무료배송" (판매자가 배송비 0원으로 등록한 상품) */
export function formatShippingFee(fee: number): string {
  return fee === 0 ? '무료배송' : `배송비 ${formatWon(fee)}`
}

/** "2026-11-30T14:00:00" → "2026-11-30 14:00". 서버 시각은 이미 한국 시간이라 바꾸지 않는다 (api.md 1.6) */
export function formatDateTime(value: string | null | undefined): string {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-'
}

/** "2026-12-02" → "2026-12-02 (수)" */
export function formatDate(value: string | null | undefined): string {
  if (!value) {
    return '-'
  }
  const day = dayjs(value)
  return `${day.format('YYYY-MM-DD')} (${'일월화수목금토'[day.day()]})`
}

/**
 * 로그인 뒤 돌아갈 주소. 우리 사이트 안의 경로(/로 시작, //로 시작하지 않음)만 받는다.
 * 그렇지 않으면 ?returnTo=https://나쁜사이트 로 로그인 뒤 다른 사이트로 보내는 데 쓰일 수 있다 (열린 리다이렉트)
 */
export function safeReturnTo(value: string | null, fallback: string): string {
  if (value && value.startsWith('/') && !value.startsWith('//') && !value.startsWith('/\\')) {
    return value
  }
  return fallback
}