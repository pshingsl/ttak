import { Alert, Button, Paper, Stack, Typography } from '@mui/material'
import { Link as RouterLink } from 'react-router'
import type { SellerStatus } from '../api/authSchemas'

/**
 * 판매자 화면에 들어왔지만 승인된 판매자가 아닐 때 (api.md 4.2-1 sellerStatus).
 * 판매자 신청 화면(UI-S-01, /seller/apply)으로 연결한다 (F-2-1)
 */
const STATUS_MESSAGE: Partial<Record<SellerStatus, string>> = {
  PENDING: '판매자 신청을 검토하고 있습니다. 승인되면 판매자 센터를 쓸 수 있습니다.',
  REJECTED: '판매자 신청이 반려되었습니다. 사유를 확인하고 다시 신청할 수 있습니다.',
}

export default function SellerRequiredPage({ sellerStatus }: { sellerStatus: SellerStatus | null }) {
  const message = (sellerStatus && STATUS_MESSAGE[sellerStatus]) ?? '판매자로 등록한 회원만 쓸 수 있습니다.'
  return (
    <Paper sx={{ p: 4 }}>
      <Stack spacing={2}>
        <Typography variant="h5">판매자 센터</Typography>
                <Alert severity="info">{message}</Alert>
        <Button variant="contained" component={RouterLink} to="/seller/apply" sx={{ alignSelf: 'flex-start' }}>
          {sellerStatus === null ? '판매자 신청하기' : '신청 상태 보기'}
        </Button>
      </Stack>
    </Paper>
  )
}