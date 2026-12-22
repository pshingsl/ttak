import { Box, Paper, Stack } from '@mui/material'
import type { ReactNode } from 'react'

/** 결제 결과 화면(성공·실패)의 가운데 상자 */
export default function ResultLayout({ children }: { children: ReactNode }) {
  return (
    <Box sx={{ display: 'flex', justifyContent: 'center', py: 4 }}>
      <Paper sx={{ p: 4, width: '100%', maxWidth: 520 }}>
        <Stack spacing={2}>{children}</Stack>
      </Paper>
    </Box>
  )
}