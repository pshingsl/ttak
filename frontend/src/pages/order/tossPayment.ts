import { ANONYMOUS, loadTossPayments } from '@tosspayments/tosspayments-sdk'
import { z } from 'zod'

/**
 * Toss 결제창 열기 (SDK v2 결제창, API 개별 연동 키 test_ck/test_sk, V-13과 같은 방식).
 *
 * [키] VITE_TOSS_CLIENT_KEY는 브라우저용 **공개 키**(test_ck_…)다. 시크릿 키(test_sk_…)는 백엔드 .env에만 둔다.
 *      두 키는 같은 상점의 짝이어야 한다 (짝이 다르면 INVALID_API_KEY). 값은 frontend/.env에 넣고 커밋하지 않는다
 * [이동 방식] 결제가 끝나면 Toss가 successUrl 또는 failUrl로 **페이지를 옮긴다**. 그래서 이 함수가 성공하면 화면을 떠난다.
 *      사용자가 결제창을 닫거나 SDK가 오류를 내면 Promise가 거절(reject)된다 → TossPaymentError로 바꿔 던진다
 * [실제 결제 코드] npm 패키지(2.11.0)는 불러오기만 하고, 결제 코드는 실행할 때 js.tosspayments.com에서 받는다
 */

export const PAYMENT_SUCCESS_PATH = '/payment/success'
export const PAYMENT_FAIL_PATH = '/payment/fail'

export interface TossPaymentRequest {
  orderNo: string
  orderName: string
  /** 서버가 계산한 결제 금액 (주문 생성 응답의 totalAmount). 화면에서 계산하지 않는다 */
  amount: number
}

/** 결제창을 열지 못했거나 사용자가 닫은 경우 */
export class TossPaymentError extends Error {
  readonly code: string

  constructor(code: string, message: string) {
    super(message)
    this.name = 'TossPaymentError'
    this.code = code
  }
}

/** SDK가 던지는 오류 모양 ({ code, message }). 모양이 다르면 UNKNOWN */
const sdkErrorSchema = z.object({ code: z.string(), message: z.string().optional() })

export function tossClientKey(): string | null {
  const key = import.meta.env.VITE_TOSS_CLIENT_KEY
  return key && key.trim() !== '' ? key.trim() : null
}

export async function openTossPayment(request: TossPaymentRequest): Promise<void> {
  const clientKey = tossClientKey()
  if (clientKey === null) {
    throw new TossPaymentError('NO_CLIENT_KEY', '결제 설정이 없습니다. 관리자에게 문의해 주세요.')
  }
  try {
    const tossPayments = await loadTossPayments(clientKey)
    // 비회원 결제와 같은 방식. 회원 번호처럼 추측할 수 있는 값을 customerKey로 쓰지 말라는 Toss 안내를 따른다
    const payment = tossPayments.payment({ customerKey: ANONYMOUS })
    await payment.requestPayment({
      method: 'CARD',
      amount: { currency: 'KRW', value: request.amount },
      orderId: request.orderNo,
      orderName: request.orderName,
      successUrl: `${window.location.origin}${PAYMENT_SUCCESS_PATH}`,
      failUrl: `${window.location.origin}${PAYMENT_FAIL_PATH}`,
    })
  } catch (e) {
    const parsed = sdkErrorSchema.safeParse(e)
    const code = parsed.success ? parsed.data.code : 'UNKNOWN'
    throw new TossPaymentError(code, tossErrorMessage(code))
  }
}

/** 결제창 오류 문장. Toss 메시지를 그대로 쓰지 않고 우리 문장으로 (영문·내부 문구가 섞일 수 있어서) */
export function tossErrorMessage(code: string): string {
  switch (code) {
    case 'USER_CANCEL':
    case 'PAY_PROCESS_CANCELED':
    case 'PAYMENT_REQUEST_ABORTED':
      return '결제를 취소했습니다. 다시 결제하려면 결제하기를 눌러 주세요.'
    case 'NO_CLIENT_KEY':
      return '결제 설정이 없습니다. 관리자에게 문의해 주세요.'
    default:
      return '결제창을 열지 못했습니다. 잠시 뒤 다시 시도해 주세요.'
  }
}