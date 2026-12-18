import { Paper, Typography } from '@mui/material'
import { useAuthStore } from '../stores/authStore'

/** 판매자 센터 첫 화면. 상품·주문·정산 메뉴(UI-S-02~07)는 F-2에서 만든다 */
export default function SellerHomePage() {
  const nickname = useAuthStore((state) => (state.session?.kind === 'MEMBER' ? state.session.member.nickname : ''))
  return (
    <Paper sx={{ p: 4 }}>
      <Typography variant="h5" gutterBottom>
        판매자 센터
      </Typography>
      <Typography color="text.secondary">{nickname}님, 상품·주문·정산 화면은 다음 단계(F-2)에서 만듭니다.</Typography>
    </Paper>
  )
}