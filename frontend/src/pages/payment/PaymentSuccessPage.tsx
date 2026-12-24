import CheckCircleOutlineIcon from '@mui/icons-material/CheckCircleOutlined'
import { Alert, Button, CircularProgress, Stack, Typography } from '@mui/material'
import { useEffect, useState } from 'react'
import { Link as RouterLink, useSearchParams } from 'react-router'
import { z } from 'zod'
import { formatDateTime, formatWon } from '../../utils/format'
import { confirmPayment, type ConfirmOutcome } from './paymentConfirm'
import ResultLayout from './ResultLayout'

/**
 * 결제 결과 - 성공 주소 (UI-B-06, api.md 4.8). 로그인한 회원만 (router.tsx).
 * Toss가 결제창을 마치면 /payment/success?paymentKey=...&orderId=...&amount=... 로 보낸다.
 * 여기서 우리 서버에 **승인**을 요청해야 결제가 끝난다 (Toss 인증만으로는 돈이 나가지 않음).
 *
 *  - 승인 요청은 한 번만 보낸다 (paymentConfirm.ts). 새로고침해도 서버가 같은 결과를 돌려준다
 *  - amount는 주소 값이라 사용자가 고칠 수 있다. 서버가 자기 금액과 비교해 다르면 거절한다 (FR-ORD-04)
 *  - 결과를 모르면 자동으로 두 번 더 묻고, 그래도 모르면 "다시 확인" 버튼 (F-1-4 결정)
 */

/** 주소 값 확인. Toss 규칙(orderId 6~64자 영문·숫자·-·_)과 서버 규칙(paymentKey 200자 이하)에 맞춘다 */
const successQuerySchema = z.object({
  paymentKey: z.string().min(1).max(200),
  orderId: z.string().regex(/^[A-Za-z0-9_-]{6,64}$/),
  amount: z.coerce.number().int().positive(),
})

type View = { kind: 'CONFIRMING' } | ConfirmOutcome

export default function PaymentSuccessPage() {
  const [searchParams] = useSearchParams()
  const parsed = successQuerySchema.safeParse({
    paymentKey: searchParams.get('paymentKey'),
    orderId: searchParams.get('orderId'),
    amount: searchParams.get('amount'),
  })

  if (!parsed.success) {
    return (
      <ResultLayout>
        <Alert severity="error">결제 정보가 올바르지 않습니다. 결제가 끝났는지 주문 내역에서 확인해 주세요.</Alert>
        <Button component={RouterLink} to="/cart">
          장바구니로
        </Button>
      </ResultLayout>
    )
  }
  const { orderId, paymentKey, amount } = parsed.data
  // key: 다른 결제로 바뀌면(주소가 바뀌면) 상태를 새로 시작한다
  return <PaymentConfirm key={`${orderId}|${paymentKey}`} orderNo={orderId} paymentKey={paymentKey} amount={amount} />
}

/** 값(문자열·숫자)으로 받는다. 객체로 받으면 다시 그릴 때마다 새 객체라 효과가 매번 다시 돈다 */
function PaymentConfirm({ orderNo, paymentKey, amount }: { orderNo: string; paymentKey: string; amount: number }) {
  const [view, setView] = useState<View>({ kind: 'CONFIRMING' })
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let active = true // 화면을 떠났거나 StrictMode 정리 뒤에 온 결과는 버린다 (요청 자체는 confirmPayment가 하나로 묶음)
    // 첫 번째는 자동 2회 재시도, "다시 확인"(attempt > 0)은 한 번만 묻는다
    confirmPayment({ orderNo, paymentKey, amount }, attempt === 0 ? {} : { delays: [] })
      .then((outcome) => {
        if (active) {
          setView(outcome)
        }
      })
      .catch(() => undefined) // confirmPayment는 거절하지 않는다 (오류도 결과로 돌려줌)
    return () => {
      active = false
    }
  }, [orderNo, paymentKey, amount, attempt])

  function retry() {
    setView({ kind: 'CONFIRMING' })
    setAttempt((count) => count + 1)
  }

  return (
    <ResultLayout>
      {view.kind === 'CONFIRMING' && (
        <Stack spacing={2} sx={{ alignItems: 'center', py: 2 }}>
          <CircularProgress aria-label="결제 승인 중" />
          <Typography>결제를 승인하고 있습니다. 창을 닫지 말고 잠시만 기다려 주세요.</Typography>
        </Stack>
      )}

      {view.kind === 'APPROVED' && (
        <Stack spacing={2} sx={{ alignItems: 'center' }}>
          <CheckCircleOutlineIcon color="success" sx={{ fontSize: 56 }} />
          <Typography variant="h5" component="h1">
            결제가 완료되었습니다
          </Typography>
          <Typography variant="h4" component="p">
            {formatWon(view.payment.totalAmount)}
          </Typography>
          <Typography variant="body2" color="text.secondary">
            주문번호 {orderNo}
            <br />
            결제 시각 {formatDateTime(view.payment.approvedAt)}
          </Typography>
          <Stack direction="row" spacing={1}>
            <Button component={RouterLink} to={`/orders/${view.payment.paymentId}`} variant="contained">
              주문 상세 보기
            </Button>
            <Button component={RouterLink} to="/">
              쇼핑 계속하기
            </Button>
          </Stack>
        </Stack>
      )}

      {view.kind === 'PENDING' && (
        <Stack spacing={2}>
          <Alert severity="warning">{view.message}</Alert>
          <Typography variant="body2" color="text.secondary">
            카드에서 돈이 빠져나갔다면 결제는 곧 확인됩니다. 같은 결제가 두 번 승인되지는 않으니 안심하고 다시 확인해 주세요.
            지금 떠나셔도 주문 내역에 "결제 확인 중"으로 남아 있고, 그곳에서 다시 확인할 수 있습니다.
          </Typography>
          <Stack direction="row" spacing={1}>
            <Button variant="contained" onClick={retry}>
              다시 확인
            </Button>
            <Button component={RouterLink} to="/orders">
              주문 내역으로
            </Button>
          </Stack>
        </Stack>
      )}

      {view.kind === 'FAILED' && (
        <Stack spacing={2}>
          <Alert severity="error">{view.message}</Alert>
          <Typography variant="body2" color="text.secondary">
            {failureGuide(view.code)}
          </Typography>
          <Stack direction="row" spacing={1}>
            <Button component={RouterLink} to="/cart" variant="contained">
              장바구니로
            </Button>
            <Button component={RouterLink} to="/">
              쇼핑 계속하기
            </Button>
          </Stack>
        </Stack>
      )}
    </ResultLayout>
  )
}

/** 실패 코드별로 사용자가 할 일 (api.md 4.8 에러 코드) */
function failureGuide(code: string): string {
  switch (code) {
    case 'PAYMENT_AMOUNT_MISMATCH':
      return '주문 금액과 결제 금액이 달라 결제하지 않았습니다. 장바구니에서 다시 주문해 주세요.'
    case 'PG_APPROVAL_FAILED':
      return '카드사나 결제사에서 승인하지 않았습니다. 다른 결제 수단으로 다시 주문해 주세요.'
    case 'PAYMENT_ALREADY_FAILED':
      return '이미 실패한 결제입니다. 장바구니에서 다시 주문해 주세요.'
    default:
      return '장바구니의 상품은 그대로 있습니다. 다시 주문해 주세요.'
  }
}