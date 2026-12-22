import { Alert, Box, Button, Link, Paper, Stack, TextField, Typography } from '@mui/material'
import { type FormEvent, useState } from 'react'
import { Link as RouterLink, useNavigate, useSearchParams } from 'react-router'
import { errorMessage } from '../api/envelope'
import { loginMember } from '../auth/session'
import { safeReturnTo } from '../utils/format'

/**
 * 회원 로그인 (UI-B-01, api.md 4.1). 데모 계정은 README에 공개한 값이라 화면에도 안내한다 (FR-AUTH-07).
 * 회원가입 화면은 F-1에서 추가한다.
 * 회원가입 화면(F-1-2)에서 가입은 됐는데 자동 로그인만 실패하면 ?signedUp=1&loginId=... 로 이 화면에 온다.
 * 그때는 안내를 띄우고 아이디를 채워 둔다 (비밀번호는 주소로 넘기지 않으므로 다시 입력).
 */
export default function LoginPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const returnTo = safeReturnTo(searchParams.get('returnTo'), '/')
  const signedUp = searchParams.get('signedUp') === '1'
  const [loginId, setLoginId] = useState(searchParams.get('loginId') ?? '')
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
      void navigate(returnTo, { replace: true })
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
          {signedUp && !error && <Alert severity="success">가입이 끝났습니다. 로그인해 주세요.</Alert>}
          {error && <Alert severity="error">{error}</Alert>}
          <TextField
            label="아이디"
            value={loginId}
            onChange={(e) => setLoginId(e.target.value)}
            autoComplete="username"
            autoFocus={!signedUp}
            required
          />
          <TextField
            label="비밀번호"
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            autoComplete="current-password"
            autoFocus={signedUp} // 아이디가 채워져 있으면 비밀번호 칸부터
            required
          />
          <Button type="submit" variant="contained" size="large" disabled={submitting}>
            로그인
          </Button>
          <Typography variant="body2" color="text.secondary" sx={{ textAlign: 'center' }}>
            아직 회원이 아니신가요?{' '}
            <Link component={RouterLink} to={`/signup?${new URLSearchParams({ returnTo }).toString()}`}>
              회원가입
            </Link>
          </Typography>
          <Alert severity="info" variant="outlined">
            데모 계정: 구매자 <b>demobuyer</b>, 판매자 <b>demoseller</b> / 비밀번호 <b>demo1234!</b>
          </Alert>
        </Stack>
      </Paper>
    </Box>
  )
}