import { Paper, Typography } from '@mui/material'

/** 첫 화면. 상품 목록(UI-B-02)은 F-1에서 이 자리에 만든다 */
export default function HomePage() {
  return (
    <Paper sx={{ p: 4 }}>
      <Typography variant="h5" gutterBottom>
        딱 - 오픈마켓 판매자 정산
      </Typography>
      <Typography color="text.secondary">상품 목록은 다음 단계(F-1)에서 이 자리에 들어옵니다.</Typography>
    </Paper>
  )
}