import { Alert, Button, Stack, Typography } from '@mui/material'
import { Link as RouterLink, useSearchParams } from 'react-router'
import ResultLayout from './ResultLayout'

/**
 * 결제 결과 - 실패 주소 (UI-B-06). Toss가 결제창에서 실패·취소하면 /payment/fail?code=...&message=... 로 보낸다.
 * 이 경우 결제는 승인되지 않았다 (돈이 나가지 않음). 우리 서버의 결제는 READY로 남고 주문 내역에는 안 보인다 (api.md 4.8-1).
 *
 * [주소 값은 믿지 않는다] code·message는 누구나 주소에 넣을 수 있다. React가 글자로만 그리므로(HTML로 해석 X) 안전하지만,
 * 엉뚱한 긴 문장을 그대로 보여주지 않게 우리 문장을 먼저 쓰고, Toss 문장은 짧게 잘라 참고로만 붙인다
 */

/** 사용자가 결제를 스스로 그만둔 경우의 코드 */
const CANCEL_CODES = new Set(['PAY_PROCESS_CANCELED', 'USER_CANCEL', 'PAYMENT_REQUEST_ABORTED'])
const TOSS_MESSAGE_MAX = 120

export default function PaymentFailPage() {
  const [searchParams] = useSearchParams()
  const code = searchParams.get('code') ?? ''
  const tossMessage = (searchParams.get('message') ?? '').slice(0, TOSS_MESSAGE_MAX)
  const canceled = CANCEL_CODES.has(code)

  return (
    <ResultLayout>
      <Typography variant="h5" component="h1">
        {canceled ? '결제를 취소했습니다' : '결제하지 못했습니다'}
      </Typography>
      <Alert severity={canceled ? 'info' : 'error'}>
        결제가 진행되지 않았습니다. 장바구니의 상품은 그대로 있습니다.
        {!canceled && tossMessage !== '' && (
          <>
            <br />
            사유: {tossMessage}
          </>
        )}
      </Alert>
      <Stack direction="row" spacing={1}>
        <Button component={RouterLink} to="/order" variant="contained">
          다시 결제하기
        </Button>
        <Button component={RouterLink} to="/cart">
          장바구니로
        </Button>
      </Stack>
    </ResultLayout>
  )
}