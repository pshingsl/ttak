import {
  Alert,
  Box,
  Button,
  CircularProgress,
  LinearProgress,
  MenuItem,
  Paper,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import { type FormEvent, useRef, useState } from 'react'
import { Link as RouterLink } from 'react-router'
import { ApiError, errorMessage } from '../../../api/envelope'
import { sellerApplicationApi, type MySellerApplication } from '../../../api/sellerApplication'
import { loadMe } from '../../../auth/session'
import QueryError from '../../../components/QueryError'
import { useApiQuery } from '../../../hooks/useApiQuery'
import {
  ACCOUNT_HOLDER_MAX,
  ACCOUNT_NUMBER_MAX,
  BANKS,
  bankName,
  BUSINESS_NAME_MAX,
  BUSINESS_NUMBER_LENGTH,
  checkApply,
  EMPTY_APPLY,
  fieldOfServer,
  formatAccountNumber,
  formatBusinessNumber,
  toApplicationInput,
  type ApplyErrors,
  type ApplyField,
  type ApplyValues,
} from './sellerApplyForm'

/**
 * 판매자 신청 (UI-S-01, FR-SEL-01·02·08, api.md 4.3, 4.3-1). 로그인한 회원 (router.tsx). 머리말의 "판매하기"로 들어온다.
 *
 * 내 신청 상태에 따라 다르게 보인다:
 *  - 신청한 적 없음(404 SELLER_NOT_FOUND) → 빈 신청 양식
 *  - 승인 대기(PENDING)  → 신청한 내용과 "검토 중" 안내
 *  - 반려(REJECTED)      → 반려 사유 + 이전 내용으로 채운 양식. 계좌번호는 가린 값만 있어서 다시 입력해야 한다 (api.md 4.3-1)
 *  - 승인(APPROVED)      → 판매자 센터로 가는 버튼
 *  - 판매 중지·탈퇴(P2) → 안내만
 *
 * 신청이 끝나면 내 정보(/api/me)를 다시 받아 머리말·판매자 센터 상태를 맞추고, 신청 상태를 다시 불러온다.
 * 두 번 누름은 useRef로 막는다 (conventions.md 14장).
 * [개인정보] 계좌번호 원문은 이 화면 상태에만 있다. 신청이 끝나면 지운다
 */
export default function SellerApplyPage() {
  const application = useApiQuery('my-seller-application', (signal) => sellerApplicationApi.mine(signal))
  const notApplied = application.error?.code === 'SELLER_NOT_FOUND'

  return (
    <Stack spacing={3} sx={{ maxWidth: 640, mx: 'auto' }}>
      <Typography variant="h5" component="h1">
        판매자 신청
      </Typography>
      <Box sx={{ height: 4 }}>{application.loading && <LinearProgress aria-label="신청 상태를 불러오는 중" />}</Box>
      {application.error && !notApplied && <QueryError error={application.error} onRetry={application.reload} />}

      {notApplied && <ApplyForm initial={EMPTY_APPLY} onApplied={application.reload} />}
      {application.data && <ApplicationStatus application={application.data} onApplied={application.reload} />}
    </Stack>
  )
}

function ApplicationStatus({ application, onApplied }: { application: MySellerApplication; onApplied: () => void }) {
  switch (application.status) {
    case 'PENDING':
      return (
        <Stack spacing={2}>
          <Alert severity="info">판매자 신청을 검토하고 있습니다. 승인되면 판매자 센터를 쓸 수 있습니다.</Alert>
          <ApplicationSummary application={application} />
        </Stack>
      )
    case 'REJECTED':
      return (
        <Stack spacing={2}>
          <Alert severity="warning">
            <Typography sx={{ fontWeight: 600 }}>판매자 신청이 반려되었습니다</Typography>
            {application.rejectReason && <Typography variant="body2">사유: {application.rejectReason}</Typography>}
            <Typography variant="body2">내용을 고쳐 다시 신청해 주세요. 계좌번호는 보안을 위해 다시 입력해야 합니다.</Typography>
          </Alert>
          <ApplyForm
            initial={{
              businessNumber: formatBusinessNumber(application.businessNumber),
              businessName: application.businessName,
              bankCode: application.bankCode,
              accountNumber: '', // 가린 값만 있어서 다시 입력 (api.md 4.3-1)
              accountHolder: application.accountHolder,
            }}
            onApplied={onApplied}
          />
        </Stack>
      )
    case 'APPROVED':
      return (
        <Stack spacing={2} sx={{ alignItems: 'flex-start' }}>
          <Alert severity="success" sx={{ alignSelf: 'stretch' }}>
            승인된 판매자입니다.
          </Alert>
          <Button variant="contained" component={RouterLink} to="/seller">
            판매자 센터로
          </Button>
        </Stack>
      )
    default:
      // STOPPED·WITHDRAWN (P2). 다시 신청할 수 없다 (409 SELLER_ALREADY_APPLIED)
      return <Alert severity="info">판매 중지 또는 탈퇴한 판매자입니다. 고객센터로 문의해 주세요.</Alert>
  }
}

/** 신청한 내용 (계좌번호는 가린 값) */
function ApplicationSummary({ application }: { application: MySellerApplication }) {
  const rows: [string, string][] = [
    ['사업자등록번호', formatBusinessNumber(application.businessNumber)],
    ['상호', application.businessName],
    ['정산 계좌', `${bankName(application.bankCode)} ${application.accountNumberMasked}`],
    ['예금주', application.accountHolder],
  ]
  return (
    <Paper variant="outlined" sx={{ p: 2 }}>
      <Stack spacing={1} component="dl" sx={{ m: 0 }}>
        {rows.map(([label, value]) => (
          <Box key={label} sx={{ display: 'flex', gap: 2 }}>
            <Typography component="dt" variant="body2" color="text.secondary" sx={{ width: 110, flexShrink: 0 }}>
              {label}
            </Typography>
            <Typography component="dd" variant="body2" sx={{ m: 0 }}>
              {value}
            </Typography>
          </Box>
        ))}
      </Stack>
    </Paper>
  )
}

function ApplyForm({ initial, onApplied }: { initial: ApplyValues; onApplied: () => void }) {
  const [values, setValues] = useState<ApplyValues>(initial)
  // 한 번이라도 떠난 칸만 오류를 보여준다 (치기 시작하자마자 빨간 글씨가 뜨지 않게)
  const [touched, setTouched] = useState<Partial<Record<ApplyField, boolean>>>({})
  // 서버가 준 칸별 오류. 그 칸을 고치면 지운다
  const [serverErrors, setServerErrors] = useState<ApplyErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const busy = useRef(false)

  const clientErrors = checkApply(values)
  function errorOf(field: ApplyField): string | undefined {
    return serverErrors[field] ?? (touched[field] ? clientErrors[field] : undefined)
  }

  function change(field: ApplyField, value: string) {
    setValues((previous) => ({ ...previous, [field]: value }))
    setServerErrors((previous) => ({ ...previous, [field]: undefined }))
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (busy.current) {
      return
    }
    setTouched({ businessNumber: true, businessName: true, bankCode: true, accountNumber: true, accountHolder: true })
    if (Object.keys(clientErrors).length > 0) {
      return
    }
    busy.current = true
    setSubmitting(true)
    setFormError(null)
    try {
      await sellerApplicationApi.apply(toApplicationInput(values))
      setValues((previous) => ({ ...previous, accountNumber: '' })) // 계좌번호 원문을 화면에서도 지운다
      await loadMe().catch(() => undefined) // 머리말·판매자 센터의 상태를 맞춘다. 실패해도 신청은 끝났다
      onApplied()
    } catch (e) {
      handleError(e)
    } finally {
      busy.current = false
      setSubmitting(false)
    }
  }

  function handleError(e: unknown) {
    if (e instanceof ApiError) {
      if (e.code === 'INVALID_INPUT' && e.fields.length > 0) {
        const next: ApplyErrors = {}
        for (const { field, reason } of e.fields) {
          const mine = fieldOfServer(field)
          if (mine) {
            next[mine] = reason
          }
        }
        setServerErrors(next)
        return
      }
      if (e.code === 'BUSINESS_NUMBER_DUPLICATED') {
        setServerErrors({ businessNumber: '이미 다른 판매자가 쓰고 있는 사업자등록번호입니다' })
        return
      }
      if (e.code === 'SELLER_ALREADY_APPLIED') {
        // 다른 탭에서 먼저 신청했거나 상태가 바뀌었다. 지금 상태로 다시 그린다
        onApplied()
        return
      }
    }
    setFormError(errorMessage(e))
  }

  function fieldProps(field: ApplyField) {
    const error = errorOf(field)
    return {
      name: field,
      error: error !== undefined,
      helperText: error ?? ' ',
      onBlur: () => setTouched((previous) => ({ ...previous, [field]: true })),
    }
  }

  return (
    <Paper component="form" noValidate onSubmit={(event) => void submit(event)} sx={{ p: 3 }}>
      <Stack spacing={1}>
        <Typography variant="body2" color="text.secondary" sx={{ pb: 1 }}>
          판매 대금은 매주 정산되어 아래 계좌로 들어갑니다. 관리자가 확인한 뒤 판매를 시작할 수 있습니다.
        </Typography>

        <TextField
          {...fieldProps('businessNumber')}
          label="사업자등록번호"
          placeholder="000-00-00000"
          value={values.businessNumber}
          onChange={(event) => change('businessNumber', formatBusinessNumber(event.target.value))}
          slotProps={{ htmlInput: { maxLength: BUSINESS_NUMBER_LENGTH, inputMode: 'numeric' } }}
          required
        />
        <TextField
          {...fieldProps('businessName')}
          label="상호"
          value={values.businessName}
          onChange={(event) => change('businessName', event.target.value)}
          slotProps={{ htmlInput: { maxLength: BUSINESS_NAME_MAX } }}
          required
        />

        <Typography sx={{ fontWeight: 600, pt: 1 }}>정산 계좌</Typography>
        <TextField
          {...fieldProps('bankCode')}
          select
          label="은행"
          value={values.bankCode}
          onChange={(event) => change('bankCode', event.target.value)}
          required
        >
          {/* 반려된 신청이 목록에 없는 코드를 갖고 있으면 그 값도 고를 수 있게 둔다 */}
          {values.bankCode !== '' && !BANKS.some((bank) => bank.code === values.bankCode) && (
            <MenuItem value={values.bankCode}>{bankName(values.bankCode)}</MenuItem>
          )}
          {BANKS.map((bank) => (
            <MenuItem key={bank.code} value={bank.code}>
              {bank.name}
            </MenuItem>
          ))}
        </TextField>
        <TextField
          {...fieldProps('accountNumber')}
          label="계좌번호"
          placeholder="숫자만 입력"
          value={values.accountNumber}
          onChange={(event) => change('accountNumber', formatAccountNumber(event.target.value))}
          // 브라우저가 계좌번호를 저장해 두었다가 다른 곳에 채우지 않게 (autoComplete off)
          slotProps={{ htmlInput: { maxLength: ACCOUNT_NUMBER_MAX, inputMode: 'numeric', autoComplete: 'off' } }}
          required
        />
        <TextField
          {...fieldProps('accountHolder')}
          label="예금주"
          value={values.accountHolder}
          onChange={(event) => change('accountHolder', event.target.value)}
          slotProps={{ htmlInput: { maxLength: ACCOUNT_HOLDER_MAX } }}
          required
        />

        {formError && <Alert severity="error">{formError}</Alert>}
        <Box sx={{ pt: 1 }}>
          <Button type="submit" variant="contained" size="large" disabled={submitting} fullWidth>
            {submitting ? <CircularProgress size={24} aria-label="신청하는 중" /> : '판매자 신청'}
          </Button>
        </Box>
      </Stack>
    </Paper>
  )
}