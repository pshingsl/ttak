import { Paper, Typography } from '@mui/material'

/** 관리자 첫 화면. 판매자 신청·수수료율·정산·지급 화면(UI-A-02~06)은 F-3에서 만든다 */
export default function AdminHomePage() {
  return (
    <Paper sx={{ p: 4 }}>
      <Typography variant="h5" gutterBottom>
        관리자
      </Typography>
      <Typography color="text.secondary">판매자 신청·수수료율·정산·지급 화면은 F-3에서 만듭니다.</Typography>
    </Paper>
  )
}