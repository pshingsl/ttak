import { Alert, Box, Button, Paper, Stack, TextField, Typography } from '@mui/material'
import { type FormEvent, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { errorMessage } from '../../api/envelope'
import { loginAdmin } from '../../auth/session'
import { safeReturnTo } from '../../utils/format'

/**
 * 관리자 로그인 (UI-A-01, api.md 3.1). 관리자 계정은 공개하지 않는다 (FR-AUTH-07).
 * 새로고침하면 다시 로그인해야 한다 (F-0 결정 A. 관리자 Refresh Token은 F-3 직전에 추가)
 */
export default function AdminLoginPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const [loginId, setLoginId] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    if (submitting) {
      return
    }
    setSubmitting(true)
    setError(null)
    try {
      await loginAdmin({ loginId: loginId.trim(), password })
      void navigate(safeReturnTo(searchParams.get('returnTo'), '/admin'), { replace: true })
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <Box sx={{ minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center', bgcolor: 'grey.100' }}>
      <Paper component="form" onSubmit={(event) => void handleSubmit(event)} sx={{ p: 4, width: '100%', maxWidth: 400 }}>
        <Stack spacing={2}>
          <Typography variant="h5">관리자 로그인</Typography>
          {error && <Alert severity="error">{error}</Alert>}
          <TextField
            label="관리자 아이디"
            value={loginId}
            onChange={(e) => setLoginId(e.target.value)}
            autoComplete="username"
            autoFocus
            required
          />
          <TextField
            label="비밀번호"
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            autoComplete="current-password"
            required
          />
          <Button type="submit" variant="contained" size="large" disabled={submitting}>
            로그인
          </Button>
        </Stack>
      </Paper>
    </Box>
  )
}