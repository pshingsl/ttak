import ChevronRightIcon from '@mui/icons-material/ChevronRight'
import {
  Box,
  Button,
  Card,
  CardActionArea,
  CardContent,
  Chip,
  LinearProgress,
  Pagination,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import { Link as RouterLink, useSearchParams } from 'react-router'
import { z } from 'zod'
import { myOrdersApi, type OrderSummary } from '../../api/myOrders'
import QueryError from '../../components/QueryError'
import { useApiQuery } from '../../hooks/useApiQuery'
import { formatDateTime, formatWon } from '../../utils/format'
import { PROGRESS_LABEL } from './orderStatus'

/**
 * 내 주문 내역 (UI-B-07, FR-ORD-08, api.md 4.8-1). 로그인한 회원만 (router.tsx).
 *  - 결제된 주문과 결과 모름 결제("결제 확인 중")가 보인다. 결제창을 닫은 결제는 안 보인다 (api.md 4.8-1, 2026-12-25 결정)
 *  - 주문마다 진행 상태 하나(가장 뒤처진 판매자 기준)와 "구매 확정할 상품 N개"를 보여준다 (F-1-5 결정)
 *  - 페이지 번호는 주소창에 둔다 (?page=2, 상품 목록과 같은 방식). 주소의 page는 1부터, API는 0부터
 */

const ORDER_PAGE_SIZE = 20
const pageSchema = z.coerce.number().int().positive()

export default function OrderListPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const parsedPage = pageSchema.safeParse(searchParams.get('page') ?? undefined)
  const page = parsedPage.success ? parsedPage.data : 1

  const orders = useApiQuery(`my-orders-${page}`, (signal) => myOrdersApi.list(page - 1, ORDER_PAGE_SIZE, signal))
  const data = orders.data

  function goTo(next: number) {
    setSearchParams(next > 1 ? { page: String(next) } : {})
    window.scrollTo({ top: 0 })
  }

  return (
    <Stack spacing={3}>
      <Typography variant="h5" component="h1">
        주문 내역
      </Typography>

      {orders.error && <QueryError error={orders.error} onRetry={orders.reload} />}
      <Box sx={{ height: 4 }}>{orders.loading && <LinearProgress aria-label="주문 내역을 불러오는 중" />}</Box>

      {data && data.content.length === 0 && (
        <Paper variant="outlined" sx={{ p: 6, textAlign: 'center' }}>
          <Typography color="text.secondary" gutterBottom>
            {data.totalElements > 0 ? '이 페이지에는 주문이 없습니다.' : '아직 주문한 상품이 없습니다.'}
          </Typography>
          {data.totalElements > 0 ? (
            <Button onClick={() => goTo(1)}>첫 페이지로</Button>
          ) : (
            <Button component={RouterLink} to="/">
              상품 보러 가기
            </Button>
          )}
        </Paper>
      )}

      {data && data.content.length > 0 && (
        <Stack spacing={1.5} component="ul" sx={{ listStyle: 'none', p: 0, m: 0 }}>
          {data.content.map((order) => (
            <li key={order.paymentId}>
              <OrderRow order={order} />
            </li>
          ))}
        </Stack>
      )}

      {data && data.totalPages > 1 && (
        <Box sx={{ display: 'flex', justifyContent: 'center' }}>
          <Pagination
            count={data.totalPages}
            page={Math.min(page, data.totalPages)}
            onChange={(_event, value) => goTo(value)}
            color="primary"
          />
        </Box>
      )}
    </Stack>
  )
}

function OrderRow({ order }: { order: OrderSummary }) {
  const progress = PROGRESS_LABEL[order.progress]
  return (
    <Card variant="outlined">
      <CardActionArea component={RouterLink} to={`/orders/${order.paymentId}`}>
        <CardContent sx={{ display: 'flex', alignItems: 'center', gap: 2 }}>
          <Box sx={{ flexGrow: 1, minWidth: 0 }}>
            <Typography variant="caption" color="text.secondary">
              {formatDateTime(order.orderedAt)} 주문
            </Typography>
            <Typography sx={{ fontWeight: 600 }} noWrap>
              {order.orderName}
            </Typography>
            <Typography variant="body2">{formatWon(order.totalAmount)}</Typography>
          </Box>
          <Stack spacing={0.5} sx={{ alignItems: 'flex-end', flexShrink: 0 }}>
            <Chip label={progress.label} color={progress.color} size="small" />
            {order.progress === 'PAYMENT_CHECKING' && (
              // 결과 모름: 상세에서 "결제 확인"을 눌러야 정리된다 (P1에는 결제 대사가 없음)
              <Typography variant="caption" color="warning.dark">
                눌러서 결제를 확인해 주세요
              </Typography>
            )}
            {order.confirmableCount > 0 && (
              // 배송 완료된 상품을 확정하라고 알린다 (확정하지 않아도 7일 뒤 자동 확정, POL-09)
              <Typography variant="caption" color="primary">
                구매 확정할 상품 {order.confirmableCount}개
              </Typography>
            )}
          </Stack>
          <ChevronRightIcon color="action" />
        </CardContent>
      </CardActionArea>
    </Card>
  )
}