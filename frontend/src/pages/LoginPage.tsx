import { Alert, Box, Button, Paper, Stack, TextField, Typography } from '@mui/material'
import { type FormEvent, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { errorMessage } from '../api/envelope'
import { loginMember } from '../auth/session'
import { safeReturnTo } from '../utils/format'

/**
 * 회원 로그인 (UI-B-01, api.md 4.1). 데모 계정은 README에 공개한 값이라 화면에도 안내한다 (FR-AUTH-07).
 * 회원가입 화면은 F-1에서 추가한다.
 */
export default function LoginPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const [loginId, setLoginId] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    if (submitting) {
      return // 두 번 눌러도 한 번만 (conventions.md 14장)
    }
    setSubmitting(true)
    setError(null)
    try {
      await loginMember({ loginId: loginId.trim(), password })
      void navigate(safeReturnTo(searchParams.get('returnTo'), '/'), { replace: true })
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <Box sx={{ display: 'flex', justifyContent: 'center', py: 4 }}>
      <Paper component="form" onSubmit={(event) => void handleSubmit(event)} sx={{ p: 4, width: '100%', maxWidth: 400 }}>
        <Stack spacing={2}>
          <Typography variant="h5">로그인</Typography>
          {error && <Alert severity="error">{error}</Alert>}
          <TextField
            label="아이디"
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
          <Alert severity="info" variant="outlined">
            데모 계정: 구매자 <b>demobuyer</b>, 판매자 <b>demoseller</b> / 비밀번호 <b>demo1234!</b>
          </Alert>
        </Stack>
      </Paper>
    </Box>
  )
}