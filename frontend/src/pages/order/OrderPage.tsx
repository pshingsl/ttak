import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  LinearProgress,
  Paper,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import { type FormEvent, type RefObject, useCallback, useRef, useState } from 'react'
import { Link as RouterLink } from 'react-router'
import { cartApi, type Cart, type CartSellerGroup } from '../../api/cart'
import { ApiError, errorMessage } from '../../api/envelope'
import { ordersApi, type OrderCreated } from '../../api/orders'
import QueryError from '../../components/QueryError'
import { useApiQuery } from '../../hooks/useApiQuery'
import { formatShippingFee, formatWon } from '../../utils/format'
import AddressSearchDialog from './AddressSearchDialog'
import type { AddressSelection } from './kakaoPostcode'
import {
  ADDRESS_MAX,
  checkShipping,
  EMPTY_SHIPPING,
  formatPhone,
  liveReceiverError,
  PHONE_MAX_LENGTH,
  RECEIVER_MAX,
  toShippingInput,
  type ShippingErrors,
  type ShippingField,
  type ShippingValues,
} from './shippingForm'
import { ORDER_MAX_LINES, orderableCartItemIds } from './orderSheet'
import { openTossPayment, TossPaymentError } from './tossPayment'

/**
 * 주문서 (UI-B-05, FR-ORD-02~05, api.md 4.7). 로그인한 회원만 (router.tsx).
 *  1) 장바구니의 **주문 가능한 상품 전체**를 보여준다 (F-1-3 결정)
 *  2) 배송지를 받는다 (shippingForm.ts 규칙). 연락처는 자동 하이픈, 주소·우편번호는 우편번호 검색으로만 (2026-12-23 결정)
 *  3) "결제하기" → 주문 생성. 서버가 지금 가격으로 금액을 다시 계산한다
 *  4) 서버 금액이 장바구니에서 본 금액과 **같으면 바로** Toss 결제창, **다르면 확인 창** (F-1-4 결정)
 *  5) 결제창이 끝나면 Toss가 /payment/success 또는 /payment/fail로 보낸다 (PaymentSuccessPage)
 *
 * [두 번 누름] 주문 생성은 누를 때마다 결제(READY)가 하나씩 생긴다. 버튼을 막는 것과 별도로 useRef로 한 번 더 막는다
 *   (useState는 다음 그리기에서야 바뀌어서, 아주 빠른 두 번 클릭은 둘 다 통과할 수 있다)
 * [결제창을 닫으면] 같은 orderNo를 다시 쓰지 않고, 다음 "결제하기"에서 주문을 새로 만든다.
 *   닫힌 주문은 READY로 남지만 주문 내역에 보이지 않는다 (api.md 4.8-1)
 */

type Phase = 'idle' | 'creating' | 'confirmingAmount' | 'opening'

export default function OrderPage() {
  const cart = useApiQuery('order-cart', (signal) => cartApi.get(signal))
  const [values, setValues] = useState<ShippingValues>(EMPTY_SHIPPING)
  const [submitted, setSubmitted] = useState(false)
  // 한 번이라도 떠난 칸 (치기 시작하자마자 "입력해 주세요"가 뜨지 않게)
  const [touched, setTouched] = useState<Partial<Record<ShippingField, boolean>>>({})
  const [searchOpen, setSearchOpen] = useState(false)
  const detailRef = useRef<HTMLInputElement>(null)
  const [serverErrors, setServerErrors] = useState<ShippingErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [phase, setPhase] = useState<Phase>('idle')
  const [changedOrder, setChangedOrder] = useState<OrderCreated | null>(null)
  const busy = useRef(false)

  const data = cart.data
  const orderableIds = data ? orderableCartItemIds(data) : []
  const clientErrors = checkShipping(values)

  function errorOf(field: ShippingField): string | undefined {
    if (serverErrors[field] !== undefined) {
      return serverErrors[field]
    }
    // 받는 분의 숫자·특수문자는 치는 즉시 알린다 (글자는 지우지 않음, shippingForm.ts 주석)
    const live = field === 'receiver' ? liveReceiverError(values.receiver) : null
    return live ?? (submitted || touched[field] ? clientErrors[field] : undefined)
  }

  function change(field: ShippingField, value: string) {
    // 연락처는 숫자만 남기고 하이픈을 자동으로 넣는다
    const next = field === 'phone' ? formatPhone(value) : value
    setValues((previous) => ({ ...previous, [field]: next }))
    setServerErrors((previous) => ({ ...previous, [field]: undefined }))
  }

  function leave(field: ShippingField) {
    setTouched((previous) => ({ ...previous, [field]: true }))
  }

  // 검색에서 주소를 고르면 우편번호·주소를 채우고, 상세 주소 칸으로 옮긴다
  const selectAddress = useCallback((selection: AddressSelection) => {
    setValues((previous) => ({ ...previous, zipCode: selection.zipCode, address: selection.address }))
    setServerErrors((previous) => ({ ...previous, zipCode: undefined, address: undefined }))
    setTouched((previous) => ({ ...previous, address: true }))
    setSearchOpen(false)
    setTimeout(() => detailRef.current?.focus(), 0) // 창이 닫힌 뒤 (창이 닫히며 포커스를 되돌리므로 다음 차례에)
  }, [])

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setSubmitted(true)
    if (busy.current || !data || orderableIds.length === 0 || orderableIds.length > ORDER_MAX_LINES) {
      return
    }
    if (Object.keys(clientErrors).length > 0) {
      return
    }
    busy.current = true
    setPhase('creating')
    setFormError(null)
    try {
      const created = await ordersApi.create({ cartItemIds: orderableIds, shippingAddress: toShippingInput(values) })
      if (created.totalAmount !== data.totalAmount) {
        // 장바구니를 본 뒤 가격·판매 상태가 바뀌었다. 바뀐 금액을 보여주고 확인을 받는다 (api.md 4.7)
        setChangedOrder(created)
        setPhase('confirmingAmount')
        return // busy는 확인 창이 끝날 때 푼다
      }
      await pay(created)
    } catch (e) {
      handleCreateError(e)
      busy.current = false
      setPhase('idle')
    }
  }

  /** 결제창 열기. 성공하면 Toss가 페이지를 옮기므로 돌아오지 않는다. 닫거나 실패하면 다시 누를 수 있게 푼다 */
  async function pay(order: OrderCreated) {
    setPhase('opening')
    try {
      await openTossPayment({ orderNo: order.orderNo, orderName: order.orderName, amount: order.totalAmount })
    } catch (e) {
      setFormError(e instanceof TossPaymentError ? e.message : errorMessage(e))
      busy.current = false
      setPhase('idle')
    }
  }

  function handleCreateError(e: unknown) {
    if (e instanceof ApiError) {
      if (e.code === 'INVALID_INPUT' && e.fields.length > 0) {
        // 배송지 칸 오류는 그 칸 아래에 (서버 칸 이름: shippingAddress.phone 등)
        const next: ShippingErrors = {}
        const others: string[] = []
        for (const { field, reason } of e.fields) {
          const name = field.replace(/^shippingAddress\./, '')
          if (isShippingField(name)) {
            next[name] = reason
          } else {
            others.push(reason)
          }
        }
        setServerErrors(next)
        setFormError(others.length > 0 ? `주문할 수 없습니다: ${others.join(', ')}` : null)
        return
      }
      if (['CART_ITEM_NOT_FOUND', 'PRODUCT_NOT_ON_SALE', 'SELF_PURCHASE_NOT_ALLOWED'].includes(e.code)) {
        // 장바구니가 바뀌었다 (다른 탭에서 뺐거나, 판매가 끝났거나). 다시 받아 지금 상태를 보여준다
        setFormError(`${e.message} 장바구니를 다시 확인해 주세요.`)
        cart.reload()
        return
      }
    }
    setFormError(errorMessage(e))
  }

  function cancelChangedOrder() {
    // 확인 창에서 취소: 만든 주문(READY)은 그대로 두고(내역에 안 보임), 바뀐 금액이 보이게 장바구니를 다시 받는다
    setChangedOrder(null)
    busy.current = false
    setPhase('idle')
    cart.reload()
  }

  function acceptChangedOrder() {
    if (changedOrder) {
      const order = changedOrder
      setChangedOrder(null)
      void pay(order)
    }
  }

  return (
    <Stack spacing={3} component="form" noValidate onSubmit={(event) => void handleSubmit(event)}>
      <Typography variant="h5" component="h1">
        주문·결제
      </Typography>

      {cart.error && <QueryError error={cart.error} onRetry={cart.reload} />}
      <Box sx={{ height: 4 }}>{cart.loading && <LinearProgress aria-label="주문할 상품을 불러오는 중" />}</Box>

      {data && orderableIds.length === 0 && (
        <Alert
          severity="info"
          action={
            <Button color="inherit" component={RouterLink} to="/cart">
              장바구니로
            </Button>
          }
        >
          주문할 수 있는 상품이 없습니다.
        </Alert>
      )}
      {orderableIds.length > ORDER_MAX_LINES && (
        <Alert severity="warning">
          한 번에 {ORDER_MAX_LINES}개 상품까지 주문할 수 있습니다. 장바구니에서 일부를 빼 주세요.
        </Alert>
      )}

      {data && orderableIds.length > 0 && (
        <>
          <OrderItems cart={data} />
          <ShippingForm
            values={values}
            errorOf={errorOf}
            onChange={change}
            onLeave={leave}
            onSearchAddress={() => setSearchOpen(true)}
            detailRef={detailRef}
            disabled={phase !== 'idle'}
          />

          <Paper sx={{ p: 3 }}>
            <Stack spacing={2}>
              <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'baseline' }}>
                <Typography>결제 금액</Typography>
                <Typography variant="h5" component="p">
                  {formatWon(data.totalAmount)}
                </Typography>
              </Stack>
              <Typography variant="caption" color="text.secondary">
                결제하기를 누르면 지금 가격으로 금액을 다시 계산합니다. 금액이 달라지면 결제 전에 알려 드립니다.
              </Typography>
              {formError && <Alert severity="error">{formError}</Alert>}
              <Button
                type="submit"
                variant="contained"
                size="large"
                disabled={phase !== 'idle' || cart.loading || orderableIds.length > ORDER_MAX_LINES}
              >
                {phase === 'idle' ? `${formatWon(data.totalAmount)} 결제하기` : '결제를 준비하는 중…'}
              </Button>
            </Stack>
          </Paper>
        </>
      )}

      <AddressSearchDialog open={searchOpen} onClose={() => setSearchOpen(false)} onSelect={selectAddress} />
      <AmountChangedDialog
        order={changedOrder}
        previousAmount={data?.totalAmount ?? 0}
        onCancel={cancelChangedOrder}
        onAccept={acceptChangedOrder}
      />
    </Stack>
  )
}

function isShippingField(name: string): name is ShippingField {
  return ['receiver', 'phone', 'zipCode', 'address', 'addressDetail'].includes(name)
}

/** 주문할 상품 (주문 가능한 것만, 판매자별). 금액은 모두 서버 값 */
function OrderItems({ cart }: { cart: Cart }) {
  const groups = cart.sellerGroups.filter((group) => group.items.some((line) => line.orderable))
  return (
    <Paper variant="outlined">
      <Typography sx={{ px: 2, py: 1.5, fontWeight: 600 }}>주문 상품</Typography>
      <Divider />
      <Stack divider={<Divider />}>
        {groups.map((group) => (
          <SellerLines key={group.sellerId} group={group} />
        ))}
      </Stack>
    </Paper>
  )
}

function SellerLines({ group }: { group: CartSellerGroup }) {
  return (
    <Box sx={{ px: 2, py: 1.5 }}>
      <Typography variant="body2" color="text.secondary" gutterBottom>
        {group.sellerName}
      </Typography>
      {group.items
        .filter((line) => line.orderable)
        .map((line) => (
          <Stack key={line.cartItemId} direction="row" sx={{ justifyContent: 'space-between', py: 0.25 }}>
            <Typography variant="body2">
              {line.name} × {line.quantity}
            </Typography>
            <Typography variant="body2">{formatWon(line.amount)}</Typography>
          </Stack>
        ))}
      <Typography variant="body2" color="text.secondary" sx={{ textAlign: 'right', mt: 0.5 }}>
        {formatShippingFee(group.shippingFee)}
      </Typography>
    </Box>
  )
}

function ShippingForm({
  values,
  errorOf,
  onChange,
  onLeave,
  onSearchAddress,
  detailRef,
  disabled,
}: {
  values: ShippingValues
  errorOf: (field: ShippingField) => string | undefined
  onChange: (field: ShippingField, value: string) => void
  onLeave: (field: ShippingField) => void
  onSearchAddress: () => void
  detailRef: RefObject<HTMLInputElement | null>
  disabled: boolean
}) {
  // 공통 속성. 개인정보라 브라우저 자동 완성 이름을 정확히 준다 (저장은 브라우저가 사용자 동의로 함. 우리는 저장하지 않음)
  const common = (name: ShippingField) => ({
    value: values[name],
    error: errorOf(name) !== undefined,
    helperText: errorOf(name) ?? ' ',
    disabled,
    fullWidth: true,
    onBlur: () => onLeave(name),
  })

  return (
    <Paper variant="outlined" sx={{ p: 2 }}>
      <Typography sx={{ fontWeight: 600, mb: 2 }}>배송지</Typography>
      <Box sx={{ display: 'grid', gap: 1, gridTemplateColumns: { xs: '1fr', sm: '1fr 1fr' } }}>
        <TextField
          {...common('receiver')}
          label="받는 분"
          required
          autoComplete="shipping name"
          onChange={(event) => onChange('receiver', event.target.value)}
          slotProps={{ htmlInput: { maxLength: RECEIVER_MAX } }}
        />
        <TextField
          {...common('phone')}
          label="연락처"
          required
          placeholder="010-0000-0000"
          autoComplete="shipping tel"
          onChange={(event) => onChange('phone', event.target.value)}
          slotProps={{ htmlInput: { maxLength: PHONE_MAX_LENGTH, inputMode: 'numeric' } }}
        />

        {/* 우편번호·주소는 검색 결과로만 채운다 (직접 고칠 수 없음). 비었을 때 안내는 주소 칸 아래 하나 */}
        <Stack direction="row" spacing={1} sx={{ alignItems: 'flex-start' }}>
          <TextField
            {...common('zipCode')}
            label="우편번호"
            required
            placeholder="주소 검색"
            onClick={onSearchAddress}
            slotProps={{ htmlInput: { readOnly: true } }}
          />
          <Button variant="outlined" onClick={onSearchAddress} disabled={disabled} sx={{ flexShrink: 0, height: 56 }}>
            주소 검색
          </Button>
        </Stack>
        <Box sx={{ display: { xs: 'none', sm: 'block' } }} />
        <TextField
          {...common('address')}
          label="주소"
          required
          placeholder="주소 검색으로 채워집니다"
          onClick={onSearchAddress}
          slotProps={{ htmlInput: { readOnly: true } }}
        />
        <TextField
          {...common('addressDetail')}
          label="상세 주소 (선택)"
          placeholder="동·호수 등"
          autoComplete="shipping address-line2"
          inputRef={detailRef}
          onChange={(event) => onChange('addressDetail', event.target.value)}
          slotProps={{ htmlInput: { maxLength: ADDRESS_MAX } }}
        />
      </Box>
    </Paper>
  )
}

/** 서버가 다시 계산한 금액이 장바구니에서 본 금액과 다를 때 (F-1-4 결정: 다를 때만 확인) */
function AmountChangedDialog({
  order,
  previousAmount,
  onCancel,
  onAccept,
}: {
  order: OrderCreated | null
  previousAmount: number
  onCancel: () => void
  onAccept: () => void
}) {
  return (
    <Dialog open={order !== null} onClose={onCancel} aria-labelledby="amount-changed-title">
      <DialogTitle id="amount-changed-title">결제 금액이 바뀌었습니다</DialogTitle>
      {order && (
        <DialogContent>
          <Typography gutterBottom>
            장바구니를 본 뒤 상품 가격이나 판매 상태가 바뀌었습니다.
          </Typography>
          <Typography variant="h6" component="p" gutterBottom>
            {formatWon(previousAmount)} → {formatWon(order.totalAmount)}
          </Typography>
          <Stack spacing={0.5}>
            {order.sellerOrders.map((sellerOrder, index) => (
              // 같은 상호의 판매자가 둘일 수 있어 순서를 key에 넣는다 (sellerOrders는 서버가 준 순서 그대로)
              <Typography key={`${index}-${sellerOrder.sellerName}`} variant="body2" color="text.secondary">
                {sellerOrder.sellerName}: 상품 {formatWon(sellerOrder.itemAmount)} + {formatShippingFee(sellerOrder.shippingFee)}
              </Typography>
            ))}
          </Stack>
        </DialogContent>
      )}
      <DialogActions>
        <Button onClick={onCancel}>취소</Button>
        <Button variant="contained" onClick={onAccept}>
          {order ? `${formatWon(order.totalAmount)} 결제하기` : '결제하기'}
        </Button>
      </DialogActions>
    </Dialog>
  )
}