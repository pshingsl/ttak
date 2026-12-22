import { ApiError, errorMessage } from '../../api/envelope'
import { paymentsApi, type PaymentApproved, type PaymentConfirmInput } from '../../api/orders'

/**
 * 결제 승인 요청 보내기 (api.md 4.8, FR-ORD-05, POL-39).
 *
 * [한 번만] 같은 승인(orderNo + paymentKey + amount)은 화면이 몇 번 그려지든 **요청 하나**만 보낸다.
 *   개발 모드 StrictMode는 효과를 두 번 돌리고, 사용자는 새로고침할 수 있다 (Ticksy에서 결제 승인이 두 번 나간 경험).
 *   서버도 같은 요청을 한 번만 처리하지만(4.8 2단계), 프론트에서도 막는다 (conventions.md 14장)
 * [결과 모름이면 다시] 502 PG_TIMEOUT, 응답 시간 초과, 연결 끊김은 "결과를 모름"이다. 실패로 단정하지 않고
 *   3초, 6초 뒤 같은 요청을 자동으로 다시 보낸다 (F-1-4 결정). 그래도 모르면 PENDING → 화면이 "다시 확인" 버튼
 * [실패로 단정하는 것] 서버가 분명한 이유로 거절한 경우만 (금액 다름, 승인 거절, 이미 실패한 결제 등)
 */

export type ConfirmOutcome =
  | { kind: 'APPROVED'; payment: PaymentApproved }
  | { kind: 'PENDING'; message: string }
  | { kind: 'FAILED'; code: string; message: string }

/** 결과를 모를 때 자동으로 다시 보내기 전에 기다리는 시간 (F-1-4 결정: 자동 2회) */
export const RETRY_DELAYS_MS: readonly number[] = [3000, 6000]

interface ConfirmOptions {
  delays?: readonly number[]
  sleep?: (ms: number) => Promise<void>
  /** 테스트에서 가짜 승인 함수를 넣는다 */
  confirm?: (input: PaymentConfirmInput) => Promise<PaymentApproved>
}

/** 진행 중이거나 끝난 승인. 끝난 결과(승인·실패)는 남겨서, 다시 그려도 같은 결과를 쓴다. 결과 모름은 지워서 다시 물을 수 있게 */
const requests = new Map<string, Promise<ConfirmOutcome>>()

export function confirmPayment(input: PaymentConfirmInput, options: ConfirmOptions = {}): Promise<ConfirmOutcome> {
  const key = `${input.orderNo}|${input.paymentKey}|${input.amount}`
  const existing = requests.get(key)
  if (existing) {
    return existing
  }
  const request = run(input, options).then((outcome) => {
    if (outcome.kind === 'PENDING') {
      requests.delete(key) // "다시 확인"을 누르면 새로 묻는다
    }
    return outcome
  })
  requests.set(key, request)
  return request
}

async function run(input: PaymentConfirmInput, options: ConfirmOptions): Promise<ConfirmOutcome> {
  const delays = options.delays ?? RETRY_DELAYS_MS
  const sleep = options.sleep ?? defaultSleep
  const confirm = options.confirm ?? paymentsApi.confirm

  for (let attempt = 0; ; attempt++) {
    const outcome = await confirm(input).then(
      (payment): ConfirmOutcome => ({ kind: 'APPROVED', payment }),
      (e: unknown) => classifyConfirmError(e),
    )
    const delay = delays[attempt]
    if (outcome.kind !== 'PENDING' || delay === undefined) {
      return outcome
    }
    await sleep(delay)
  }
}

/** 승인 실패를 "결과 모름(PENDING)"과 "실패(FAILED)"로 나눈다. 애매하면 PENDING (다시 물어도 서버가 한 번만 처리) */
export function classifyConfirmError(e: unknown): ConfirmOutcome {
  if (!(e instanceof ApiError)) {
    return { kind: 'PENDING', message: errorMessage(e) }
  }
  const unknownResult =
    e.code === 'PG_TIMEOUT' || // 서버가 Toss 결과를 모름 (POL-39)
    e.code === 'TIMEOUT' || // 우리 서버 응답이 늦음. 서버는 승인했을 수도 있다
    e.code === 'NETWORK_ERROR' ||
    e.code === 'INVALID_RESPONSE' || // 응답은 왔는데 모양이 다름. 승인됐을 수도 있다
    (e.status >= 500 && e.code.startsWith('HTTP_')) // 프록시 오류 화면 등 우리 형식이 아닌 5xx
  if (unknownResult) {
    return { kind: 'PENDING', message: '결제 결과를 확인하고 있습니다. 잠시 뒤 다시 확인해 주세요.' }
  }
  return { kind: 'FAILED', code: e.code, message: e.message }
}

function defaultSleep(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

/** 테스트용: 기억한 승인 요청을 지운다 */
export function resetConfirmRequestsForTest(): void {
  requests.clear()
}