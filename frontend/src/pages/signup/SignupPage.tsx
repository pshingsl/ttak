import { Alert, Box, Button, CircularProgress, InputAdornment, Link, Paper, Stack, TextField, Typography } from '@mui/material'
import { type FormEvent, useState } from 'react'
import { Link as RouterLink, useNavigate, useSearchParams } from 'react-router'
import { ApiError, errorMessage } from '../../api/envelope'
import { signupAndLogin } from '../../auth/session'
import { safeReturnTo } from '../../utils/format'
import {
  checkLoginId,
  checkNickname,
  checkPassword,
  checkPasswordConfirm,
  NICKNAME_MAX,
  PASSWORD_GUIDE,
} from './signupRules'
import { useLoginIdCheck, type LoginIdStatus } from './useLoginIdCheck'

/**
 * 회원가입 (UI-B-08, FR-AUTH-06, api.md 4.1-1).
 *  - 입력 규칙은 서버와 같게 화면에서도 검사한다 (signupRules.ts). 칸을 떠나거나 가입을 누르면 틀린 칸을 표시한다
 *  - 아이디 중복은 아이디 칸을 떠날 때 자동으로 확인한다 (F-1-2 결정, useLoginIdCheck.ts)
 *  - 가입이 끝나면 바로 로그인하고 원래 보던 화면(returnTo)으로 간다 (F-1-2 결정).
 *    로그인만 실패하면(요청 제한 등) 로그인 화면으로 보내고 아이디를 채워 둔다
 *  - 비밀번호는 화면 상태에만 두고 어디에도 남기지 않는다 (주소·저장소·콘솔 X)
 */

type Field = 'loginId' | 'password' | 'passwordConfirm' | 'nickname'
type FieldErrors = Partial<Record<Field, string>>

export default function SignupPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const returnTo = safeReturnTo(searchParams.get('returnTo'), '/')

  const [values, setValues] = useState<Record<Field, string>>({
    loginId: '',
    password: '',
    passwordConfirm: '',
    nickname: '',
  })
  // 한 번이라도 떠난 칸만 오류를 보여준다 (치기 시작하자마자 빨간 글씨가 뜨지 않게)
  const [touched, setTouched] = useState<Partial<Record<Field, boolean>>>({})
  // 서버가 준 칸별 오류 (INVALID_INPUT의 fields). 그 칸을 고치면 지운다
  const [serverErrors, setServerErrors] = useState<FieldErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const loginIdCheck = useLoginIdCheck()

  const clientErrors: FieldErrors = {
    loginId: checkLoginId(values.loginId) ?? undefined,
    password: checkPassword(values.password) ?? undefined,
    passwordConfirm: checkPasswordConfirm(values.password, values.passwordConfirm) ?? undefined,
    nickname: checkNickname(values.nickname) ?? undefined,
  }
  const loginIdStatus = loginIdCheck.statusOf(values.loginId)

  function errorOf(field: Field): string | undefined {
    if (field === 'loginId' && loginIdStatus === 'taken') {
      return '이미 사용 중인 아이디입니다'
    }
    return serverErrors[field] ?? (touched[field] ? clientErrors[field] : undefined)
  }

  function change(field: Field, value: string) {
    setValues((previous) => ({ ...previous, [field]: value }))
    setServerErrors((previous) => ({ ...previous, [field]: undefined }))
  }

  function leave(field: Field) {
    setTouched((previous) => ({ ...previous, [field]: true }))
    if (field === 'loginId') {
      loginIdCheck.check(values.loginId)
    }
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    if (submitting) {
      return // 두 번 눌러도 한 번만 (conventions.md 14장)
    }
    setTouched({ loginId: true, password: true, passwordConfirm: true, nickname: true })
    const hasClientError = Object.values(clientErrors).some((message) => message !== undefined)
    if (hasClientError || loginIdStatus === 'taken') {
      return
    }

    setSubmitting(true)
    setFormError(null)
    try {
      const result = await signupAndLogin({
        loginId: values.loginId,
        password: values.password,
        nickname: values.nickname.trim(),
      })
      if (result === 'LOGGED_IN') {
        void navigate(returnTo, { replace: true })
        return
      }
      // 가입은 됐는데 로그인만 실패: 로그인 화면에서 다시 (아이디는 채워 둠, 비밀번호는 넘기지 않음)
      const params = new URLSearchParams({ signedUp: '1', loginId: values.loginId, returnTo })
      void navigate(`/login?${params.toString()}`, { replace: true })
    } catch (e) {
      handleSignupError(e)
    } finally {
      setSubmitting(false)
    }
  }

  function handleSignupError(e: unknown) {
    if (e instanceof ApiError && e.code === 'LOGIN_ID_DUPLICATED') {
      // 중복 확인을 통과한 뒤 다른 사람이 먼저 가입한 경우 (api.md 4.1-1)
      loginIdCheck.markTaken(values.loginId)
      return
    }
    if (e instanceof ApiError && e.code === 'INVALID_INPUT' && e.fields.length > 0) {
      // 화면 규칙과 서버 규칙이 어긋난 경우. 서버가 준 칸 이름이 화면 칸과 같으면 그 칸 아래에 보여준다
      const next: FieldErrors = {}
      const others: string[] = []
      for (const { field, reason } of e.fields) {
        if (field === 'loginId' || field === 'password' || field === 'nickname') {
          next[field] = reason
        } else {
          others.push(reason)
        }
      }
      setServerErrors(next)
      setFormError(others.length > 0 ? others.join(', ') : null)
      return
    }
    setFormError(errorMessage(e))
  }

  return (
    <Box sx={{ display: 'flex', justifyContent: 'center', py: 4 }}>
      <Paper
        component="form"
        noValidate // 브라우저 기본 검사 말풍선 대신 우리 규칙 문장을 보여준다
        onSubmit={(event) => void handleSubmit(event)}
        sx={{ p: 4, width: '100%', maxWidth: 440 }}
      >
        <Stack spacing={2}>
          <Typography variant="h5">회원가입</Typography>
          {formError && <Alert severity="error">{formError}</Alert>}

          <TextField
            label="아이디"
            value={values.loginId}
            onChange={(e) => change('loginId', e.target.value)}
            onBlur={() => leave('loginId')}
            error={errorOf('loginId') !== undefined}
            helperText={errorOf('loginId') ?? loginIdHelper(loginIdStatus)}
            autoComplete="username"
            autoFocus
            required
            slotProps={{
              htmlInput: { maxLength: 20, autoCapitalize: 'none', spellCheck: false },
              input: {
                endAdornment:
                  loginIdStatus === 'checking' ? (
                    <InputAdornment position="end">
                      <CircularProgress size={18} aria-label="아이디 확인 중" />
                    </InputAdornment>
                  ) : undefined,
              },
              formHelperText: { sx: loginIdStatus === 'available' ? { color: 'success.main' } : undefined },
            }}
          />
          <TextField
            label="비밀번호"
            type="password"
            value={values.password}
            onChange={(e) => change('password', e.target.value)}
            onBlur={() => leave('password')}
            error={errorOf('password') !== undefined}
            helperText={errorOf('password') ?? PASSWORD_GUIDE}
            autoComplete="new-password"
            required
            slotProps={{ htmlInput: { maxLength: 64 } }}
          />
          <TextField
            label="비밀번호 확인"
            type="password"
            value={values.passwordConfirm}
            onChange={(e) => change('passwordConfirm', e.target.value)}
            onBlur={() => leave('passwordConfirm')}
            error={errorOf('passwordConfirm') !== undefined}
            helperText={errorOf('passwordConfirm') ?? ' '}
            autoComplete="new-password"
            required
            slotProps={{ htmlInput: { maxLength: 64 } }}
          />
          <TextField
            label="닉네임"
            value={values.nickname}
            onChange={(e) => change('nickname', e.target.value)}
            onBlur={() => leave('nickname')}
            error={errorOf('nickname') !== undefined}
            helperText={errorOf('nickname') ?? `2~${NICKNAME_MAX}자`}
            autoComplete="nickname"
            required
            // 앞뒤 공백은 지우고 세므로(서버와 같음) 입력은 조금 더 받는다
            slotProps={{ htmlInput: { maxLength: NICKNAME_MAX + 10 } }}
          />

          <Button type="submit" variant="contained" size="large" disabled={submitting}>
            {submitting ? '가입하는 중…' : '가입하기'}
          </Button>
          <Typography variant="body2" color="text.secondary" sx={{ textAlign: 'center' }}>
            이미 회원이신가요?{' '}
            <Link component={RouterLink} to={`/login?${new URLSearchParams({ returnTo }).toString()}`}>
              로그인
            </Link>
          </Typography>
        </Stack>
      </Paper>
    </Box>
  )
}

/** 아이디 칸 아래 안내. 오류가 아닐 때만 쓰인다 */
function loginIdHelper(status: LoginIdStatus | null): string {
  switch (status) {
    case 'checking':
      return '사용할 수 있는지 확인하는 중…'
    case 'available':
      return '사용할 수 있는 아이디입니다'
    case 'unknown':
      return '지금은 확인하지 못했습니다. 가입할 때 다시 확인합니다'
    default:
      return '영문 소문자와 숫자로 4~20자'
  }
}