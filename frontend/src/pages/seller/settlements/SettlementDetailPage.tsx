import {
  Box,
  Button,
  Chip,
  Divider,
  LinearProgress,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
  useMediaQuery,
  useTheme,
} from '@mui/material'
import { Link as RouterLink, useParams } from 'react-router'
import { z } from 'zod'
import { sellerSettlementApi, type SettlementDetail, type SettlementItem } from '../../../api/sellerSettlements'
import QueryError from '../../../components/QueryError'
import { useApiQuery } from '../../../hooks/useApiQuery'
import { formatDate, formatDateTime, formatWon } from '../../../utils/format'
import { formatPeriod, formatRate, ITEM_TYPE_LABEL, SETTLEMENT_STATUS_HELP, SETTLEMENT_STATUS_LABEL } from './settlementRules'

/**
 * 정산 상세 (UI-S-07, FR-STL-10, api.md 4.14). 승인된 판매자 (router.tsx).
 *  - 위: 기간·상태·지급일과 금액 내역(판매 − 수수료 − 수수료 부가세 + 조정 + 이월 = 지급 금액). **금액은 서버 값 그대로**,
 *    빼기 표시는 글자(−)만 붙인다. 화면에서 더하거나 빼지 않는다 (conventions.md 14장)
 *  - 아래: 정산 항목. 넓은 화면은 표, 휴대폰 폭은 항목마다 카드 (F-2-4 결정: 가로로 넘치지 않게)
 *  - 요율은 주문 시점 요율 (POL-05). 1% = 100으로 와서 %로 바꿔 보여 준다
 *  - 없거나 남의 정산이면 "찾을 수 없음" (404 SETTLEMENT_NOT_FOUND, 남의 것인지 알려주지 않음)
 */

const settlementIdSchema = z.coerce.number().int().positive()

export default function SettlementDetailPage() {
  const params = useParams()
  const parsed = settlementIdSchema.safeParse(params.settlementId)
  if (!parsed.success) {
    return <SettlementNotFound />
  }
  return <SettlementDetailView key={parsed.data} settlementId={parsed.data} />
}

function SettlementDetailView({ settlementId }: { settlementId: number }) {
  const settlement = useApiQuery(`seller-settlement-${settlementId}`, (signal) => sellerSettlementApi.detail(settlementId, signal))
  if (settlement.error?.code === 'SETTLEMENT_NOT_FOUND') {
    return <SettlementNotFound />
  }
  const data = settlement.data
  return (
    <Stack spacing={2}>
      <Box>
        <Button component={RouterLink} to="/seller/settlements">
          ← 정산 내역
        </Button>
      </Box>
      {settlement.error && <QueryError error={settlement.error} onRetry={settlement.reload} />}
      <Box sx={{ height: 4 }}>{settlement.loading && <LinearProgress aria-label="정산을 불러오는 중" />}</Box>
      {data && (
        <>
          <SettlementHeader settlement={data} />
          <ItemsSection items={data.items} />
        </>
      )}
    </Stack>
  )
}

function SettlementHeader({ settlement }: { settlement: SettlementDetail }) {
  const status = SETTLEMENT_STATUS_LABEL[settlement.status]
  // 0원인 조정·이월 줄은 감춘다 (P1에서는 대부분 0)
  const rows: { label: string; amount: number; sign: '' | '−' | '+'; hideWhenZero?: boolean }[] = [
    { label: '판매 금액', amount: settlement.totalSaleAmount, sign: '' },
    { label: '수수료', amount: settlement.totalFeeAmount, sign: '−' },
    { label: '수수료 부가세', amount: settlement.totalFeeVatAmount, sign: '−', hideWhenZero: true },
    { label: '조정', amount: settlement.totalAdjustmentAmount, sign: '+', hideWhenZero: true },
    { label: '지난 정산 이월', amount: settlement.carryOverAmount, sign: '+', hideWhenZero: true },
  ]
  return (
    <Paper sx={{ p: 3 }}>
      <Stack spacing={2}>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
          <Typography variant="h6" component="h2">
            {formatPeriod(settlement.periodStart, settlement.periodEnd)} 정산
          </Typography>
          <Chip size="small" label={status.label} color={status.color} />
        </Stack>
        <Typography variant="body2" color="text.secondary">
          {SETTLEMENT_STATUS_HELP[settlement.status]}
          {settlement.payoutDate && ` 지급일: ${formatDate(settlement.payoutDate)}`}
        </Typography>

        <Box component="dl" sx={{ m: 0, maxWidth: 420 }}>
          {rows
            .filter((row) => !(row.hideWhenZero && row.amount === 0))
            .map((row) => (
              <Box key={row.label} sx={{ display: 'flex', justifyContent: 'space-between', py: 0.5 }}>
                <Typography component="dt" variant="body2" color="text.secondary">
                  {row.label}
                </Typography>
                <Typography component="dd" variant="body2" sx={{ m: 0 }}>
                  {row.sign && `${row.sign} `}
                  {formatWon(row.amount)}
                </Typography>
              </Box>
            ))}
          <Divider sx={{ my: 1 }} />
          <Box sx={{ display: 'flex', justifyContent: 'space-between' }}>
            <Typography component="dt" sx={{ fontWeight: 700 }}>
              지급 금액
            </Typography>
            <Typography component="dd" sx={{ m: 0, fontWeight: 700 }} aria-label="지급 금액">
              {formatWon(settlement.payoutAmount)}
            </Typography>
          </Box>
        </Box>
      </Stack>
    </Paper>
  )
}

function ItemsSection({ items }: { items: SettlementItem[] }) {
  const theme = useTheme()
  const narrow = useMediaQuery(theme.breakpoints.down('sm'))
  return (
    <Stack spacing={1}>
      <Typography variant="h6" component="h2">
        정산 항목 {items.length}건
      </Typography>
      {items.length === 0 ? (
        <Paper variant="outlined" sx={{ p: 4, textAlign: 'center' }}>
          <Typography color="text.secondary">항목이 없습니다.</Typography>
        </Paper>
      ) : narrow ? (
        <Stack spacing={1} component="ul" sx={{ listStyle: 'none', p: 0, m: 0 }}>
          {items.map((item) => (
            <li key={item.settlementItemId}>
              <ItemCard item={item} />
            </li>
          ))}
        </Stack>
      ) : (
        <TableContainer component={Paper} variant="outlined">
          <Table size="small" aria-label="정산 항목">
            <TableHead>
              <TableRow>
                <TableCell>종류</TableCell>
                <TableCell>상품</TableCell>
                <TableCell align="right">판매 금액</TableCell>
                <TableCell align="right">요율</TableCell>
                <TableCell align="right">수수료</TableCell>
                <TableCell align="right">부가세</TableCell>
                <TableCell align="right">정산 금액</TableCell>
                <TableCell>구매 확정</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {items.map((item) => (
                <TableRow key={item.settlementItemId}>
                  <TableCell>{ITEM_TYPE_LABEL[item.itemType]}</TableCell>
                  <TableCell>{item.productName ?? '-'}</TableCell>
                  <TableCell align="right">{formatWon(item.saleAmount)}</TableCell>
                  <TableCell align="right">{formatRate(item.feeRateBps)}</TableCell>
                  <TableCell align="right">{formatWon(item.feeAmount)}</TableCell>
                  <TableCell align="right">{formatWon(item.feeVatAmount)}</TableCell>
                  <TableCell align="right" sx={{ fontWeight: 600 }}>
                    {formatWon(item.settleAmount)}
                  </TableCell>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDateTime(item.confirmedAt)}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </TableContainer>
      )}
    </Stack>
  )
}

/** 휴대폰 폭의 정산 항목 한 장 (표의 한 줄과 같은 값) */
function ItemCard({ item }: { item: SettlementItem }) {
  const rows: [string, string][] = [
    ['판매 금액', formatWon(item.saleAmount)],
    ['요율', formatRate(item.feeRateBps)],
    ['수수료', formatWon(item.feeAmount)],
    ['부가세', formatWon(item.feeVatAmount)],
  ]
  return (
    <Paper variant="outlined" sx={{ p: 1.5 }}>
      <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'baseline', gap: 1 }}>
        <Typography variant="body2" sx={{ fontWeight: 600 }}>
          {ITEM_TYPE_LABEL[item.itemType]}
          {item.productName && ` · ${item.productName}`}
        </Typography>
        <Typography sx={{ fontWeight: 700, whiteSpace: 'nowrap' }}>{formatWon(item.settleAmount)}</Typography>
      </Stack>
      <Box sx={{ display: 'grid', gridTemplateColumns: '1fr 1fr', columnGap: 2, mt: 0.5 }}>
        {rows.map(([label, value]) => (
          <Typography key={label} variant="caption" color="text.secondary">
            {label} {value}
          </Typography>
        ))}
      </Box>
      <Typography variant="caption" color="text.secondary">
        구매 확정 {formatDateTime(item.confirmedAt)}
      </Typography>
    </Paper>
  )
}

function SettlementNotFound() {
  return (
    <Paper sx={{ p: 4 }}>
      <Stack spacing={2} sx={{ alignItems: 'flex-start' }}>
        <Typography variant="h6">정산을 찾을 수 없습니다</Typography>
        <Button component={RouterLink} to="/seller/settlements">
          정산 내역으로
        </Button>
      </Stack>
    </Paper>
  )
}