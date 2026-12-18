import { Button, Paper, Stack, Typography } from '@mui/material'
import { Link as RouterLink } from 'react-router'

export default function NotFoundPage() {
  return (
    <Paper sx={{ p: 4 }}>
      <Stack spacing={2} sx={{ alignItems: 'flex-start' }}>
        <Typography variant="h5">페이지를 찾을 수 없습니다</Typography>
        <Button component={RouterLink} to="/">
          처음으로
        </Button>
      </Stack>
    </Paper>
  )
}