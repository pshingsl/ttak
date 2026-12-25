import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  Divider,
  LinearProgress,
  Pagination,
  Paper,
  Snackbar,
  Stack,
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from '@mui/material'
import { useRef, useState } from 'react'
import { useSearchParams } from 'react-router'
import { z } from 'zod'
import { ApiError, errorMessage } from '../../../api/envelope'
import { sellerOrderApi, type SellerOrder } from '../../../api/sellerOrders'
import QueryError from '../../../components/QueryError'
import { useApiQuery } from '../../../hooks/useApiQuery'
import { formatDate, formatDateTime, formatShippingFee, formatWon } from '../../../utils/format'
import { formatPhone } from '../../order/shippingForm'
import { COURIER_LABEL } from '../../orders/orderStatus'
import ShipDialog from './ShipDialog'
import { DEFAULT_FILTER, FILTERS, filterOf, SELLER_STATUS_LABEL, statusOfFilter, type OrderFilter } from './sellerOrderRules'

/**
 * 주문 관리 (UI-S-03, FR-DLV-01·02·03, api.md 4.9, 4.9-1, 4.10). 승인된 판매자 (router.tsx).
 *  - 처음에는 **발송 대기**(결제 완료)부터 보여준다 (F-2-3 결정). 거르기와 쪽 번호는 주소창에 둔다 (?status=ALL&page=2)
 *  - 한 줄에 주문 상품·금액·배송지(발송 전·배송 중만)·송장을 다 보여준다. 이 화면 하나에서 발송까지 한다 (api.md 4.9-1)
 *  - 발송: 창에서 택배사·송장번호 입력 (ShipDialog). 배송 완료: **확인 창** 뒤에 처리 (F-2-3 결정: 되돌릴 수 없음)
 *  - 배송 완료의 "발송 후 정해진 시간"은 서버가 판단한다. 버튼은 늘 누를 수 있고, 이르면 서버 안내를 그대로 보여준다 (F-2-3 결정)
 *  - 자동 구매 확정까지의 기간(POL-09)도 화면에 숫자로 두지 않는다. 처리한 뒤 서버가 준 autoConfirmAt 날짜를 알린다
 *  - 처리 중에는 모든 줄의 버튼을 막고, useRef로 두 번 누름을 막는다. 끝나면 목록을 다시 부른다
 */

const ORDER_PAGE_SIZE = 20
const pageParamSchema = z.coerce.number().int().positive()

type Notice = { kind: 'success' | 'error'; message: string }

export default function SellerOrderListPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const filter = filterOf(searchParams.get('status'))
  const parsedPage = pageParamSchema.safeParse(searchParams.get('page') ?? undefined)
  const page = parsedPage.success ? parsedPage.data : 1

  const orders = useApiQuery(`seller-orders-${filter}-${page}`, (signal) =>
    sellerOrderApi.list(statusOfFilter(filter), page - 1, ORDER_PAGE_SIZE, signal),
  )

  const [shipping, setShipping] = useState<SellerOrder | null>(null)
  const [delivering, setDelivering] = useState<SellerOrder | null>(null)
  const [working, setWorking] = useState(false)
  const [notice, setNotice] = useState<Notice | null>(null)
  const busy = useRef(false)

  function setQuery(next: { filter?: OrderFilter; page?: number }) {
    const params = new URLSearchParams()
    const nextFilter = next.filter ?? filter
    const nextPage = next.page ?? 1
    if (nextFilter !== DEFAULT_FILTER) params.set('status', nextFilter)
    if (nextPage > 1) params.set('page', String(nextPage))
    setSearchParams(params)
  }

  async function deliver(order: SellerOrder) {
    if (busy.current) {
      return
    }
    busy.current = true
    setWorking(true)
    try {
      const result = await sellerOrderApi.deliver(order.sellerOrderId)
      setNotice({
        kind: 'success',
        message: `배송 완료로 처리했습니다. ${formatDate(result.autoConfirmAt)}에 자동으로 구매 확정됩니다.`,
      })
    } catch (e) {
      setNotice({ kind: 'error', message: deliverErrorMessage(e) })
    } finally {
      busy.current = false
      setWorking(false)
      setDelivering(null)
      orders.reload()
    }
  }

  const data = orders.data

  return (
    <Stack spacing={2}>
      <Box sx={{ overflowX: 'auto' }}>
        <ToggleButtonGroup
          size="small"
          exclusive
          value={filter}
          onChange={(_event, value: unknown) => {
            if (typeof value === 'string') {
              setQuery({ filter: filterOf(value) })
            }
          }}
          aria-label="주문 상태 거르기"
        >
          {FILTERS.map((item) => (
            <ToggleButton key={item.value} value={item.value} sx={{ whiteSpace: 'nowrap' }}>
              {item.label}
            </ToggleButton>
          ))}
        </ToggleButtonGroup>
      </Box>

      {orders.error && <QueryError error={orders.error} onRetry={orders.reload} />}
      <Box sx={{ height: 4 }}>{orders.loading && <LinearProgress aria-label="주문을 불러오는 중" />}</Box>

      {data && data.content.length === 0 && (
        <Paper variant="outlined" sx={{ p: 6, textAlign: 'center' }}>
          <Typography color="text.secondary">
            {filter === 'PAID' ? '발송할 주문이 없습니다.' : '이 조건에 맞는 주문이 없습니다.'}
          </Typography>
        </Paper>
      )}

      {data && data.content.length > 0 && (
        <Stack spacing={1.5} component="ul" sx={{ listStyle: 'none', p: 0, m: 0 }}>
          {data.content.map((order) => (
            <li key={order.sellerOrderId}>
              <OrderCard
                order={order}
                disabled={working}
                onShip={() => setShipping(order)}
                onDeliver={() => setDelivering(order)}
              />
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

      {shipping && (
        <ShipDialog
          key={shipping.sellerOrderId}
          order={shipping}
          onClose={() => setShipping(null)}
          onShipped={() => {
            setShipping(null)
            setNotice({ kind: 'success', message: '발송 처리했습니다. 배송 중 목록에서 볼 수 있습니다.' })
            orders.reload()
          }}
          onStale={(message) => {
            setShipping(null)
            setNotice({ kind: 'error', message })
            orders.reload()
          }}
        />
      )}

      <Dialog
        open={delivering !== null}
        onClose={() => {
          if (!working) {
            setDelivering(null)
          }
        }}
        aria-labelledby="deliver-title"
      >
        <DialogTitle id="deliver-title">배송 완료로 처리할까요?</DialogTitle>
        <DialogContent>
          <DialogContentText>
            주문번호 {delivering?.orderNo}
            <br />
            구매자가 상품을 받았는지 확인해 주세요. 처리하면 되돌릴 수 없고, 구매자가 확정하지 않아도 정해진 기간이 지나면 자동으로 구매 확정됩니다. 확정 날짜는 처리한 뒤 알려 드립니다.
          </DialogContentText>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDelivering(null)} disabled={working}>
            취소
          </Button>
          <Button
            variant="contained"
            disabled={working}
            onClick={() => {
              if (delivering) {
                void deliver(delivering)
              }
            }}
          >
            {working ? '처리하는 중…' : '배송 완료'}
          </Button>
        </DialogActions>
      </Dialog>

      <Snackbar
        open={notice !== null}
        autoHideDuration={5000}
        onClose={() => setNotice(null)}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'center' }}
      >
        {notice ? (
          <Alert severity={notice.kind} variant="filled" onClose={() => setNotice(null)}>
            {notice.message}
          </Alert>
        ) : undefined}
      </Snackbar>
    </Stack>
  )
}

/** 배송 완료 실패 문장 (api.md 4.10). 정해진 시간 전이면 서버 문장을 그대로 쓴다 (시간 숫자를 화면에 두지 않음) */
function deliverErrorMessage(e: unknown): string {
  if (e instanceof ApiError) {
    if (e.code === 'DELIVERY_TOO_EARLY') {
      return `${e.message}. 나중에 다시 시도해 주세요.`
    }
    if (e.code === 'SELLER_ORDER_NOT_SHIPPED') {
      return '배송 중인 주문이 아닙니다. 목록을 새로 불러옵니다.'
    }
  }
  return errorMessage(e)
}

function OrderCard({
  order,
  disabled,
  onShip,
  onDeliver,
}: {
  order: SellerOrder
  disabled: boolean
  onShip: () => void
  onDeliver: () => void
}) {
  const address = order.shippingAddress
  return (
    <Paper variant="outlined" component="section" aria-label={`주문 ${order.orderNo}`}>
      <Stack direction="row" sx={{ px: 2, py: 1.5, alignItems: 'center', gap: 1, flexWrap: 'wrap' }}>
        <Chip size="small" label={SELLER_STATUS_LABEL[order.status]} color={order.status === 'PAID' ? 'warning' : 'default'} />
        <Typography variant="body2" sx={{ fontWeight: 600, wordBreak: 'break-all' }}>
          {order.orderNo}
        </Typography>
        <Typography variant="caption" color="text.secondary" sx={{ ml: 'auto' }}>
          {formatDateTime(order.paidAt)} 결제
        </Typography>
      </Stack>
      <Divider />

      <Stack divider={<Divider flexItem />} sx={{ px: 2 }}>
        {order.items.map((item) => (
          <Box key={item.orderItemId} sx={{ py: 1, display: 'flex', justifyContent: 'space-between', gap: 2 }}>
            <Typography variant="body2">
              {item.productName} × {item.quantity}
            </Typography>
            <Typography variant="body2" sx={{ whiteSpace: 'nowrap' }}>
              {formatWon(item.amount)}
            </Typography>
          </Box>
        ))}
      </Stack>
      <Typography variant="body2" sx={{ px: 2, pb: 1, textAlign: 'right' }}>
        상품 {formatWon(order.itemAmount)} + {formatShippingFee(order.shippingFee)}
      </Typography>
      <Divider />

      <Stack spacing={0.5} sx={{ px: 2, py: 1.5 }}>
        {address && (
          // 배송지는 발송 전·배송 중에만 온다 (개인정보 최소화, api.md 4.9-1)
          <Box>
            <Typography variant="body2">
              {address.receiver} · {formatPhone(address.phone)}
            </Typography>
            <Typography variant="body2" color="text.secondary">
              ({address.zipCode}) {address.address}
              {address.addressDetail ? ` ${address.addressDetail}` : ''}
            </Typography>
          </Box>
        )}
        {order.courier && order.trackingNo && (
          <Typography variant="body2">
            {COURIER_LABEL[order.courier]} <strong>{order.trackingNo}</strong>
            <Typography component="span" variant="caption" color="text.secondary" sx={{ ml: 1 }}>
              {order.deliveredAt ? `${formatDateTime(order.deliveredAt)} 배송 완료` : `${formatDateTime(order.shippedAt)} 발송`}
            </Typography>
          </Typography>
        )}
        {order.status === 'PAID' && (
          <Box sx={{ pt: 0.5 }}>
            <Button variant="contained" size="small" onClick={onShip} disabled={disabled}>
              발송 처리
            </Button>
          </Box>
        )}
        {order.status === 'SHIPPED' && (
          <Box sx={{ pt: 0.5 }}>
            <Button variant="outlined" size="small" onClick={onDeliver} disabled={disabled}>
              배송 완료
            </Button>
          </Box>
        )}
      </Stack>
    </Paper>
  )
}