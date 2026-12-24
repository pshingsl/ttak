import ContentCopyIcon from '@mui/icons-material/ContentCopy'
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
  IconButton,
  LinearProgress,
  Paper,
  Snackbar,
  Stack,
  Tooltip,
  Typography,
} from '@mui/material'
import { useRef, useState } from 'react'
import { Link as RouterLink, useParams } from 'react-router'
import { z } from 'zod'
import { ApiError, errorMessage } from '../../api/envelope'
import { myOrdersApi, type OrderDetail, type OrderItem, type SellerOrder } from '../../api/myOrders'
import QueryError from '../../components/QueryError'
import { useApiQuery } from '../../hooks/useApiQuery'
import { formatDate, formatDateTime, formatShippingFee, formatWon } from '../../utils/format'
import { formatPhone } from '../order/shippingForm'
import { canConfirm, COURIER_LABEL, PAYMENT_LABEL, SELLER_ORDER_LABEL } from './orderStatus'
import PaymentCheckPanel from './PaymentCheckPanel'

/**
 * 주문 상세 (UI-B-07, FR-ORD-08, FR-CNF-01, api.md 4.8-2, 4.11). 로그인한 회원만 (router.tsx).
 *  - 판매자별로 상태·송장·상품을 보여준다. 상품 이름·가격은 **주문 시점 값** (POL-05)
 *  - 송장은 택배사 이름 + 송장번호 복사 버튼 (F-1-5 결정. 택배 조회 연동은 범위 밖)
 *  - 배송 완료된 상품마다 "구매 확정" 버튼. 누르면 **확인 창**을 띄운다 (F-1-5 결정: 되돌릴 수 없어서)
 *  - 확정하지 않아도 배송 완료 7일 뒤 자동으로 확정된다 (POL-09). 그 시각을 버튼 옆에 알린다
 *  - 결과 모름 결제(status READY)는 맨 위에 "결제 확인" (PaymentCheckPanel, 2026-12-25 결정)
 */

const paymentIdSchema = z.coerce.number().int().positive()

export default function OrderDetailPage() {
  const params = useParams()
  const parsed = paymentIdSchema.safeParse(params.paymentId)
  if (!parsed.success) {
    return <OrderNotFound />
  }
  // key: 다른 주문으로 옮기면 이전 주문 내용을 남기지 않는다
  return <OrderDetailView key={parsed.data} paymentId={parsed.data} />
}

/** 확정 확인 창에 띄울 상품 */
interface ConfirmTarget {
  orderItemId: number
  productName: string
}

function OrderDetailView({ paymentId }: { paymentId: number }) {
  const order = useApiQuery(`my-order-${paymentId}`, (signal) => myOrdersApi.detail(paymentId, signal))
  const [target, setTarget] = useState<ConfirmTarget | null>(null)
  const [confirming, setConfirming] = useState(false)
  const [notice, setNotice] = useState<{ kind: 'success' | 'error'; message: string } | null>(null)
  // "결제 확인"에서 승인되지 않음이 확정되면 그 문장. 이때는 주문 내용을 치우고 안내만 보인다 (FR-ORD-10)
  const [paymentFailed, setPaymentFailed] = useState<string | null>(null)
  // 두 번 누름 막기: 상태(confirming)는 다음 그리기에서 바뀌므로 useRef로 한 번 더 (conventions.md 14장 결제 화면과 같음)
  const busy = useRef(false)

  async function confirm() {
    if (target === null || busy.current) {
      return
    }
    busy.current = true
    setConfirming(true)
    try {
      await myOrdersApi.confirm(target.orderItemId)
      setNotice({ kind: 'success', message: `${target.productName} 구매를 확정했습니다.` })
    } catch (e) {
      setNotice({ kind: 'error', message: confirmErrorMessage(e) })
    } finally {
      busy.current = false
      setConfirming(false)
      setTarget(null)
      order.reload() // 성공·실패 모두 서버의 지금 상태로 다시 그린다
    }
  }

  async function copyTrackingNo(trackingNo: string) {
    try {
      await navigator.clipboard.writeText(trackingNo)
      setNotice({ kind: 'success', message: '송장번호를 복사했습니다.' })
    } catch {
      // http 주소이거나 브라우저가 막으면 복사가 안 된다. 번호는 화면에 그대로 보인다
      setNotice({ kind: 'error', message: '복사하지 못했습니다. 송장번호를 직접 선택해 복사해 주세요.' })
    }
  }

  if (paymentFailed !== null) {
    return <PaymentFailedNotice message={paymentFailed} />
  }
  if (order.error?.code === 'PAYMENT_NOT_FOUND') {
    return <OrderNotFound />
  }
  const data = order.data

  return (
    <Stack spacing={3}>
      <Box>
        <Button component={RouterLink} to="/orders">
          ← 주문 내역
        </Button>
      </Box>
      {order.error && <QueryError error={order.error} onRetry={order.reload} />}
      <Box sx={{ height: 4 }}>{order.loading && <LinearProgress aria-label="주문을 불러오는 중" />}</Box>

      {data && (
        <>
          {data.status === 'READY' && (
            <PaymentCheckPanel
              paymentId={data.paymentId}
              onApproved={() => {
                setNotice({ kind: 'success', message: '결제가 확인되었습니다.' })
                order.reload()
              }}
              onFailed={setPaymentFailed}
            />
          )}
          <OrderHeader order={data} />
          {data.sellerOrders.map((sellerOrder) => (
            <SellerOrderCard
              key={sellerOrder.sellerOrderId}
              sellerOrder={sellerOrder}
              disabled={confirming || order.loading}
              onConfirm={(item) => setTarget({ orderItemId: item.orderItemId, productName: item.productName })}
              onCopy={(trackingNo) => void copyTrackingNo(trackingNo)}
            />
          ))}
          <ShippingAddressCard order={data} />
        </>
      )}

      <Dialog
        open={target !== null}
        onClose={() => {
          if (!confirming) {
            setTarget(null) // 확정 요청 중에는 바깥을 눌러도 닫지 않는다
          }
        }}
        aria-labelledby="confirm-title"
      >
        <DialogTitle id="confirm-title">구매를 확정할까요?</DialogTitle>
        <DialogContent>
          <DialogContentText>
            <strong>{target?.productName}</strong>
            <br />
            확정하면 되돌릴 수 없습니다. 상품을 잘 받으셨는지 확인해 주세요.
          </DialogContentText>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setTarget(null)} disabled={confirming}>
            취소
          </Button>
          <Button variant="contained" onClick={() => void confirm()} disabled={confirming}>
            {confirming ? '확정하는 중…' : '구매 확정'}
          </Button>
        </DialogActions>
      </Dialog>

      <Snackbar
        open={notice !== null}
        autoHideDuration={4000}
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

/** 결제가 승인되지 않은 주문: 주문 내용 없이 안내와 갈 곳만 (그 주문은 목록에서도 사라졌다) */
function PaymentFailedNotice({ message }: { message: string }) {
  return (
    <Paper sx={{ p: 6, textAlign: 'center' }}>
      <Typography sx={{ fontWeight: 600 }} gutterBottom>
        {message}
      </Typography>
      <Stack direction="row" spacing={1} sx={{ justifyContent: 'center', pt: 2 }}>
        <Button variant="contained" component={RouterLink} to="/cart">
          장바구니로
        </Button>
        <Button component={RouterLink} to="/orders">
          주문 내역으로
        </Button>
      </Stack>
    </Paper>
  )
}

/** 구매 확정 실패 문장 (api.md 4.11) */
function confirmErrorMessage(e: unknown): string {
  if (e instanceof ApiError) {
    if (e.code === 'ORDER_ITEM_NOT_DELIVERED') {
      return '아직 배송이 끝나지 않은 상품입니다. 배송 완료 뒤 확정할 수 있습니다.'
    }
    if (e.code === 'ORDER_ITEM_NOT_FOUND') {
      return '주문 상품을 찾을 수 없습니다. 화면을 새로 불러옵니다.'
    }
  }
  return errorMessage(e)
}

function OrderHeader({ order }: { order: OrderDetail }) {
  return (
    <Paper sx={{ p: 3 }}>
      <Stack spacing={0.5}>
        <Typography variant="h5" component="h1">
          {order.orderName}
        </Typography>
        <Typography variant="body2" color="text.secondary">
          주문번호 {order.orderNo}
        </Typography>
        <Typography variant="body2" color="text.secondary">
          {formatDateTime(order.orderedAt)} 주문 · {PAYMENT_LABEL[order.status]}
        </Typography>
        <Typography variant="h6" component="p" sx={{ pt: 1 }}>
          결제 금액 {formatWon(order.totalAmount)}
        </Typography>
      </Stack>
    </Paper>
  )
}

function SellerOrderCard({
  sellerOrder,
  disabled,
  onConfirm,
  onCopy,
}: {
  sellerOrder: SellerOrder
  disabled: boolean
  onConfirm: (item: OrderItem) => void
  onCopy: (trackingNo: string) => void
}) {
  return (
    <Paper variant="outlined" component="section" aria-label={`${sellerOrder.sellerName} 주문`}>
      <Stack direction="row" sx={{ px: 2, py: 1.5, alignItems: 'center', justifyContent: 'space-between' }}>
        <Typography sx={{ fontWeight: 600 }}>{sellerOrder.sellerName}</Typography>
        <Chip size="small" label={SELLER_ORDER_LABEL[sellerOrder.status]} />
      </Stack>

      {sellerOrder.courier && sellerOrder.trackingNo && (
        <Stack direction="row" sx={{ px: 2, pb: 1, alignItems: 'center', gap: 1, flexWrap: 'wrap' }}>
          <Typography variant="body2">
            {COURIER_LABEL[sellerOrder.courier]} <strong>{sellerOrder.trackingNo}</strong>
          </Typography>
          <Tooltip title="송장번호 복사">
            <IconButton size="small" aria-label="송장번호 복사" onClick={() => sellerOrder.trackingNo && onCopy(sellerOrder.trackingNo)}>
              <ContentCopyIcon fontSize="small" />
            </IconButton>
          </Tooltip>
          <Typography variant="caption" color="text.secondary">
            {sellerOrder.deliveredAt
              ? `${formatDateTime(sellerOrder.deliveredAt)} 배송 완료`
              : `${formatDateTime(sellerOrder.shippedAt)} 발송`}
          </Typography>
        </Stack>
      )}

      <Divider />
      <Stack divider={<Divider />}>
        {sellerOrder.items.map((item) => (
          <ItemRow
            key={item.orderItemId}
            item={item}
            confirmable={canConfirm(sellerOrder, item)}
            disabled={disabled}
            onConfirm={() => onConfirm(item)}
          />
        ))}
      </Stack>
      <Divider />
      <Typography variant="body2" sx={{ px: 2, py: 1.5, textAlign: 'right' }}>
        상품 {formatWon(sellerOrder.itemAmount)} + {formatShippingFee(sellerOrder.shippingFee)}
      </Typography>
    </Paper>
  )
}

function ItemRow({
  item,
  confirmable,
  disabled,
  onConfirm,
}: {
  item: OrderItem
  confirmable: boolean
  disabled: boolean
  onConfirm: () => void
}) {
  return (
    <Box sx={{ px: 2, py: 1.5, display: 'flex', gap: 2, alignItems: 'center', flexWrap: 'wrap' }}>
      <Box sx={{ flexGrow: 1, minWidth: 180 }}>
        {/* 주문 시점 이름 (POL-05). 지금 상품 화면으로 가는 링크는 둔다 (판매가 끝났으면 상세에서 "찾을 수 없음") */}
        <Typography component={RouterLink} to={`/products/${item.productId}`} sx={{ color: 'inherit' }}>
          {item.productName}
        </Typography>
        <Typography variant="body2" color="text.secondary">
          {formatWon(item.unitPrice)} × {item.quantity} = {formatWon(item.amount)}
        </Typography>
      </Box>
      <ItemStatus item={item} confirmable={confirmable} disabled={disabled} onConfirm={onConfirm} />
    </Box>
  )
}

function ItemStatus({
  item,
  confirmable,
  disabled,
  onConfirm,
}: {
  item: OrderItem
  confirmable: boolean
  disabled: boolean
  onConfirm: () => void
}) {
  if (item.status === 'CONFIRMED') {
    return <Chip size="small" color="success" label={`구매 확정 ${formatDateTime(item.confirmedAt)}`} />
  }
  if (item.status === 'REFUND_REQUESTED') {
    return <Chip size="small" color="warning" label="환불 요청 중" />
  }
  if (item.status === 'REFUNDED') {
    return <Chip size="small" label="환불됨" />
  }
  if (!confirmable) {
    return null // 배송 완료 전: 버튼 없음 (판매자별 상태 칩으로 알 수 있음)
  }
  return (
    <Stack spacing={0.5} sx={{ alignItems: 'flex-end' }}>
      <Button variant="contained" size="small" onClick={onConfirm} disabled={disabled}>
        구매 확정
      </Button>
      {item.autoConfirmAt && (
        <Typography variant="caption" color="text.secondary">
          {formatDate(item.autoConfirmAt)}에 자동으로 확정됩니다
        </Typography>
      )}
    </Stack>
  )
}

function ShippingAddressCard({ order }: { order: OrderDetail }) {
  const a = order.shippingAddress
  return (
    <Paper variant="outlined" sx={{ p: 2 }}>
      <Typography sx={{ fontWeight: 600, mb: 1 }}>배송지</Typography>
      <Typography variant="body2">
        {a.receiver} · {formatPhone(a.phone) /* 서버는 숫자만 준다. 주문서와 같은 자동 하이픈 규칙 */}
      </Typography>
      <Typography variant="body2" color="text.secondary">
        ({a.zipCode}) {a.address}
        {a.addressDetail ? ` ${a.addressDetail}` : ''}
      </Typography>
    </Paper>
  )
}

function OrderNotFound() {
  return (
    <Paper sx={{ p: 4 }}>
      <Stack spacing={2} sx={{ alignItems: 'flex-start' }}>
        <Typography variant="h6">주문을 찾을 수 없습니다</Typography>
        <Typography color="text.secondary">없는 주문이거나 결제가 끝나지 않은 주문입니다.</Typography>
        <Button component={RouterLink} to="/orders">
          주문 내역으로
        </Button>
      </Stack>
    </Paper>
  )
}