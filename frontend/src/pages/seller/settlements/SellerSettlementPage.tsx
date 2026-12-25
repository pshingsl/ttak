import ChevronRightIcon from '@mui/icons-material/ChevronRight'
import {
  Alert,
  Box,
  Button,
  Card,
  CardActionArea,
  CardContent,
  Chip,
  LinearProgress,
  Link,
  Pagination,
  Paper,
  Stack,
  TextField,
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from '@mui/material'
import dayjs from 'dayjs'
import { type FormEvent, type ReactNode, useState } from 'react'
import { Link as RouterLink, useSearchParams } from 'react-router'
import { z } from 'zod'
import type { ApiError } from '../../../api/envelope'
import { sellerSettlementApi, type Settlement, type SettlementStatus, type SettlementSummary } from '../../../api/sellerSettlements'
import QueryError from '../../../components/QueryError'
import { useApiQuery } from '../../../hooks/useApiQuery'
import { formatDate, formatWon } from '../../../utils/format'
import {
  formatPeriod,
  periodOf,
  QUICK_RANGES,
  SETTLEMENT_STATUS_LABEL,
  STATUS_FILTERS,
  statusOf,
  toApiRange,
  type PeriodChoice,
} from './settlementRules'

/**
 * 정산 (UI-S-05·06, FR-STL-10, api.md 4.12, 4.13). 승인된 판매자 (router.tsx).
 * 한 화면에 위는 요약, 아래는 내역 (F-2-4 결정). 상세는 내역 줄을 눌러 /seller/settlements/:id
 *
 *  - 요약: 정산 예정 잔액, 다음 지급일, 지난 정산. 미수금이 있으면 따로 알린다 (POL-22)
 *  - 내역 기간: 빠른 선택(전체·최근 1·3·6개월) + 직접 날짜 두 칸 (F-2-4 결정, 날짜 칸은 브라우저 기본 input type=date)
 *  - 조건·쪽 번호는 주소창에 둔다. 서버가 기간을 거절하면(최대 기간 초과 등) 그 문장을 보여 준다 (정책 숫자는 화면에 두지 않음)
 *  - 금액은 서버 값 그대로 (화면에서 계산하지 않음)
 */

const SETTLEMENT_PAGE_SIZE = 20
const pageParamSchema = z.coerce.number().int().positive()

export default function SellerSettlementPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const period = periodOf(searchParams)
  const status = statusOf(searchParams)
  const parsedPage = pageParamSchema.safeParse(searchParams.get('page') ?? undefined)
  const page = parsedPage.success ? parsedPage.data : 1
  const today = dayjs().format('YYYY-MM-DD')
  const range = toApiRange(period, today)

  const summary = useApiQuery('seller-settlement-summary', (signal) => sellerSettlementApi.summary(signal))
  const settlements = useApiQuery(`seller-settlements-${range.from}-${range.to}-${status ?? 'ALL'}-${page}`, (signal) =>
    sellerSettlementApi.list({ ...range, status, page: page - 1, size: SETTLEMENT_PAGE_SIZE }, signal),
  )

  function setQuery(next: { period?: PeriodChoice; status?: SettlementStatus | null; page?: number }) {
    const nextPeriod = next.period ?? period
    const nextStatus = next.status === undefined ? status : next.status
    const params = new URLSearchParams()
    if (nextPeriod.kind === 'custom') {
      params.set('from', nextPeriod.from)
      params.set('to', nextPeriod.to)
    } else if (nextPeriod.range !== 'all') {
      params.set('range', nextPeriod.range)
    }
    if (nextStatus) params.set('status', nextStatus)
    if ((next.page ?? 1) > 1) params.set('page', String(next.page))
    setSearchParams(params)
  }

  // 서버가 기간·조건을 거절했으면(400) 칸별 이유를 보여 준다. 그 밖의 오류는 공통 안내
  const invalidReasons =
    settlements.error?.code === 'INVALID_INPUT' ? settlements.error.fields.map((field) => field.reason) : []
  const data = settlements.data

  return (
    <Stack spacing={3}>
      <SummarySection summary={summary.data} error={summary.error} onRetry={summary.reload} />

      <Stack spacing={2}>
        <Typography variant="h6" component="h2">
          정산 내역
        </Typography>
        <Paper variant="outlined" sx={{ p: 2 }}>
          <Stack spacing={2}>
            <Box sx={{ overflowX: 'auto' }}>
              <ToggleButtonGroup
                size="small"
                exclusive
                value={period.kind === 'quick' ? period.range : null}
                onChange={(_event, value: unknown) => {
                  const choice = QUICK_RANGES.find((item) => item.value === value)
                  if (choice) {
                    setQuery({ period: { kind: 'quick', range: choice.value } })
                  }
                }}
                aria-label="정산 기간 빠른 선택"
              >
                {QUICK_RANGES.map((item) => (
                  <ToggleButton key={item.value} value={item.value} sx={{ whiteSpace: 'nowrap' }}>
                    {item.label}
                  </ToggleButton>
                ))}
              </ToggleButtonGroup>
            </Box>
            <CustomPeriodForm
              // 주소창의 기간이 바뀌면 칸을 새로 채운다
              key={period.kind === 'custom' ? `${period.from}~${period.to}` : 'none'}
              initial={period.kind === 'custom' ? period : null}
              onApply={(from, to) => setQuery({ period: { kind: 'custom', from, to } })}
            />
            <Box sx={{ overflowX: 'auto' }}>
              <ToggleButtonGroup
                size="small"
                exclusive
                value={status ?? 'ALL'}
                onChange={(_event, value: unknown) => {
                  const choice = STATUS_FILTERS.find((item) => (item.value ?? 'ALL') === value)
                  if (choice) {
                    setQuery({ status: choice.value })
                  }
                }}
                aria-label="정산 상태 거르기"
              >
                {STATUS_FILTERS.map((item) => (
                  <ToggleButton key={item.value ?? 'ALL'} value={item.value ?? 'ALL'} sx={{ whiteSpace: 'nowrap' }}>
                    {item.label}
                  </ToggleButton>
                ))}
              </ToggleButtonGroup>
            </Box>
          </Stack>
        </Paper>

        {invalidReasons.length > 0 ? (
          <Alert severity="warning">조회 조건을 확인해 주세요: {invalidReasons.join(', ')}</Alert>
        ) : (
          settlements.error && <QueryError error={settlements.error} onRetry={settlements.reload} />
        )}
        <Box sx={{ height: 4 }}>{settlements.loading && <LinearProgress aria-label="정산 내역을 불러오는 중" />}</Box>

        {data && data.content.length === 0 && (
          <Paper variant="outlined" sx={{ p: 6, textAlign: 'center' }}>
            <Typography color="text.secondary">
              {period.kind === 'quick' && period.range === 'all' && status === null
                ? '아직 정산이 없습니다. 구매 확정된 주문은 매주 정산됩니다.'
                : '이 조건에 맞는 정산이 없습니다.'}
            </Typography>
          </Paper>
        )}

        {data && data.content.length > 0 && (
          <Stack spacing={1.5} component="ul" sx={{ listStyle: 'none', p: 0, m: 0 }}>
            {data.content.map((settlement) => (
              <li key={settlement.settlementId}>
                <SettlementRow settlement={settlement} />
              </li>
            ))}
          </Stack>
        )}

        {data && data.totalPages > 1 && (
          <Box sx={{ display: 'flex', justifyContent: 'center' }}>
            <Pagination
              count={data.totalPages}
              page={Math.min(page, data.totalPages)}
              onChange={(_event, value) => setQuery({ page: value })}
              color="primary"
            />
          </Box>
        )}
      </Stack>
    </Stack>
  )
}

function SummarySection({
  summary,
  error,
  onRetry,
}: {
  summary: SettlementSummary | null
  error: ApiError | null
  onRetry: () => void
}) {
  if (error) {
    return <QueryError error={error} onRetry={onRetry} />
  }
  if (!summary) {
    return <Box sx={{ height: 120 }} />
  }
  const last = summary.lastSettlement
  return (
    <Stack spacing={1.5}>
      {summary.outstandingAmount > 0 && (
        // 미수금: 환불 등으로 정산 대기 합계가 음수 (POL-22). 다음 판매 대금에서 먼저 뺀다
        <Alert severity="warning">
          미수금 {formatWon(summary.outstandingAmount)}이 있습니다. 앞으로 생기는 판매 대금에서 먼저 차감됩니다.
        </Alert>
      )}
      <Box sx={{ display: 'grid', gap: 1.5, gridTemplateColumns: { xs: '1fr', sm: 'repeat(3, 1fr)' } }}>
        <SummaryTile title="정산 예정 잔액" help="구매 확정됐지만 아직 정산에 들어가지 않은 금액">
          <Typography variant="h5" component="p" sx={{ fontWeight: 700 }}>
            {formatWon(summary.pendingBalance)}
          </Typography>
        </SummaryTile>
        <SummaryTile title="다음 지급일" help="지급이 정해진 정산 중 가장 빠른 날">
          <Typography variant="h5" component="p" sx={{ fontWeight: 700 }}>
            {summary.nextPayoutDate ? formatDate(summary.nextPayoutDate) : '-'}
          </Typography>
        </SummaryTile>
        <SummaryTile title="지난 정산" help={last ? `${formatDate(last.periodStart)} 시작 주` : '아직 정산이 없습니다'}>
          {last ? (
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
              <Link component={RouterLink} to={`/seller/settlements/${last.settlementId}`} variant="h5" sx={{ fontWeight: 700 }}>
                {formatWon(last.payoutAmount)}
              </Link>
              <Chip size="small" label={SETTLEMENT_STATUS_LABEL[last.status].label} color={SETTLEMENT_STATUS_LABEL[last.status].color} />
            </Stack>
          ) : (
            <Typography variant="h5" component="p" sx={{ fontWeight: 700 }}>
              -
            </Typography>
          )}
        </SummaryTile>
      </Box>
    </Stack>
  )
}

function SummaryTile({ title, help, children }: { title: string; help: string; children: ReactNode }) {
  return (
    <Paper variant="outlined" sx={{ p: 2 }}>
      <Typography variant="body2" color="text.secondary">
        {title}
      </Typography>
      <Box sx={{ my: 0.5 }}>{children}</Box>
      <Typography variant="caption" color="text.secondary">
        {help}
      </Typography>
    </Paper>
  )
}

/** 직접 날짜 두 칸. "끝"은 포함 날짜로 보여 주고(보낼 때 하루 더함, settlementRules.toApiRange) */
function CustomPeriodForm({
  initial,
  onApply,
}: {
  initial: { from: string; to: string } | null
  onApply: (from: string, to: string) => void
}) {
  const [from, setFrom] = useState(initial?.from ?? '')
  const [to, setTo] = useState(initial?.to ?? '')
  const [error, setError] = useState<string | null>(null)

  function apply(event: FormEvent) {
    event.preventDefault()
    if (from === '' || to === '') {
      setError('시작과 끝 날짜를 모두 골라 주세요')
      return
    }
    if (from > to) {
      setError('끝 날짜가 시작 날짜보다 앞입니다')
      return
    }
    setError(null)
    onApply(from, to)
  }

  return (
    <Box component="form" noValidate onSubmit={apply} aria-label="정산 기간 직접 고르기">
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ alignItems: { sm: 'center' } }}>
        <TextField
          type="date"
          size="small"
          name="from"
          label="시작"
          value={from}
          onChange={(event) => setFrom(event.target.value)}
          slotProps={{ inputLabel: { shrink: true } }}
        />
        <Typography sx={{ display: { xs: 'none', sm: 'block' } }}>~</Typography>
        <TextField
          type="date"
          size="small"
          name="to"
          label="끝 (포함)"
          value={to}
          onChange={(event) => setTo(event.target.value)}
          slotProps={{ inputLabel: { shrink: true } }}
        />
        <Button type="submit" variant="outlined">
          조회
        </Button>
      </Stack>
      {error && (
        <Typography variant="caption" color="error" sx={{ display: 'block', mt: 0.5 }}>
          {error}
        </Typography>
      )}
      <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 0.5 }}>
        정산 기간의 시작일로 찾습니다.
      </Typography>
    </Box>
  )
}

function SettlementRow({ settlement }: { settlement: Settlement }) {
  const status = SETTLEMENT_STATUS_LABEL[settlement.status]
  return (
    <Card variant="outlined">
      <CardActionArea component={RouterLink} to={`/seller/settlements/${settlement.settlementId}`}>
        <CardContent sx={{ display: 'flex', alignItems: 'center', gap: 2 }}>
          <Box sx={{ flexGrow: 1, minWidth: 0 }}>
            <Typography variant="caption" color="text.secondary">
              {formatPeriod(settlement.periodStart, settlement.periodEnd)}
            </Typography>
            <Typography sx={{ fontWeight: 700 }}>{formatWon(settlement.payoutAmount)}</Typography>
            <Typography variant="body2" color="text.secondary">
              {settlement.payoutDate ? `${formatDate(settlement.payoutDate)} 지급` : '지급일은 금액 확정 뒤 정해집니다'}
            </Typography>
          </Box>
          <Chip size="small" label={status.label} color={status.color} />
          <ChevronRightIcon color="action" />
        </CardContent>
      </CardActionArea>
    </Card>
  )
}