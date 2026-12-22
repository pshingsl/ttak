import { Alert, Button } from '@mui/material'
import type { ApiError } from '../api/envelope'

/**
 * 조회 실패 안내 + 다시 시도 버튼. 메시지는 서버가 사용자용으로 만든 문장이거나 http.ts의 고정 문구다
 * (서버 내부 오류 내용은 화면에 나오지 않음, api.md 1.4)
 */
export default function QueryError({ error, onRetry }: { error: ApiError; onRetry: () => void }) {
  return (
    <Alert
      severity="error"
      action={
        <Button color="inherit" size="small" onClick={onRetry}>
          다시 시도
        </Button>
      }
    >
      {error.message}
    </Alert>
  )
}