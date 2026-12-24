import { Alert, Box, Button, Stack, Typography } from '@mui/material'
import { useRef, useState } from 'react'
import { paymentsApi } from '../../api/orders'
import { classifyConfirmError } from '../payment/paymentConfirm'

/**
 * 결과 모름 결제의 "결제 확인" (FR-ORD-10, api.md 4.8-3, 2026-12-25 결정).
 * 승인 요청에 Toss가 응답하지 않았던 결제다. 카드에서 돈이 나갔을 수 있다.
 * P1에는 결제 대사(P2)가 없어서, 구매자가 여기서 직접 확인해야 결제가 정리된다.
 *
 *  - 버튼을 누르면 서버가 저장된 키로 Toss에 묻는다. 같은 결제가 두 번 승인되지는 않는다 (서버가 조회부터 함)
 *  - 승인됨 → onApproved (상세를 다시 불러 "상품 준비 중"으로)
 *  - 아직 모름(PG_TIMEOUT 등) → 잠시 뒤 다시 누르라고 안내
 *  - 승인 안 됨 → onFailed(안내 문장). 상세 화면이 주문 내용을 치우고 안내만 보인다
 *    (주문이 목록에서 사라지고 다시 부르면 404라서, 상세를 다시 부르지 않는다)
 *  - 두 번 누름은 결제 화면과 같게 useRef로 막는다 (conventions.md 14장)
 */
interface Props {
  paymentId: number
  onApproved: () => void
  /** 승인되지 않음이 확정됐을 때. message는 화면에 그대로 보일 문장 */
  onFailed: (message: string) => void
}

export default function PaymentCheckPanel({ paymentId, onApproved, onFailed }: Props) {
  const [checking, setChecking] = useState(false)
  const [pendingMessage, setPendingMessage] = useState<string | null>(null)
  // 두 번 누름 막기: checking은 다음 그리기에서야 바뀌어서, 같은 순간 두 번 누르면 둘 다 통과한다. useRef는 바로 바뀐다
  const busy = useRef(false)

  async function check() {
    if (busy.current) {
      return
    }
    busy.current = true
    setChecking(true)
    setPendingMessage(null)
    try {
      await paymentsApi.recheck(paymentId)
      onApproved()
    } catch (e) {
      // 결제 결과 화면과 같은 분류: 명확한 실패(FAILED)인지, 아직 모름(PENDING)인지
      const outcome = classifyConfirmError(e)
      if (outcome.kind === 'FAILED') {
        onFailed(failedMessage(outcome.code))
      } else {
        setPendingMessage('아직 결제 결과를 확인하지 못했습니다. 잠시 뒤 다시 눌러 주세요.')
      }
    } finally {
      busy.current = false
      setChecking(false)
    }
  }

  return (
    <Alert severity="warning" icon={false}>
      <Stack spacing={1.5}>
        <Typography sx={{ fontWeight: 600 }}>결제 결과를 확인하지 못한 주문입니다</Typography>
        <Typography variant="body2">
          결제 중에 결제사의 응답이 늦어 결과를 받지 못했습니다. 아래 버튼을 누르면 결제사에 다시 확인합니다.
          같은 결제가 두 번 승인되지는 않으니 안심하고 눌러 주세요.
        </Typography>
        {pendingMessage && (
          <Typography variant="body2" color="warning.dark">
            {pendingMessage}
          </Typography>
        )}
        <Box>
          <Button variant="contained" color="warning" onClick={() => void check()} disabled={checking}>
            {checking ? '확인하는 중…' : '결제 확인'}
          </Button>
        </Box>
      </Stack>
    </Alert>
  )
}

/** 승인되지 않은 경우의 문장 (api.md 4.8-3 오류). 이 파일 안에서만 쓴다 (컴포넌트 파일에서 함수를 내보내면 빠른 새로고침이 안 됨) */
function failedMessage(code: string): string {
  switch (code) {
    case 'PG_APPROVAL_FAILED':
    case 'PAYMENT_ALREADY_FAILED':
      return '결제가 승인되지 않아 주문이 진행되지 않았습니다. 장바구니에서 다시 주문해 주세요.'
    case 'PAYMENT_NOT_CHECKABLE':
      return '결제가 진행되지 않은 주문입니다. 장바구니에서 다시 주문해 주세요.'
    case 'PAYMENT_NOT_FOUND':
      return '주문을 찾을 수 없습니다.'
    default:
      return '결제를 확인하지 못했습니다. 잠시 뒤 다시 시도해 주세요.'
  }
}