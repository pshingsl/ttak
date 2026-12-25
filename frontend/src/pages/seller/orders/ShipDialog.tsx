import { Alert, Button, Dialog, DialogActions, DialogContent, DialogTitle, MenuItem, Stack, TextField, Typography } from '@mui/material'
import { type FormEvent, useRef, useState } from 'react'
import { ApiError, errorMessage } from '../../../api/envelope'
import { courierSchema, type Courier } from '../../../api/myOrders'
import { sellerOrderApi, type SellerOrder } from '../../../api/sellerOrders'
import { COURIER_LABEL } from '../../orders/orderStatus'
import { checkTrackingNo, formatTrackingNo, TRACKING_NO_MAX } from './sellerOrderRules'

/**
 * 발송 처리 창 (UI-S-03, FR-DLV-01, api.md 4.9). 택배사를 고르고 송장번호를 넣는다 (F-2 결정: 확인 창에서 입력).
 *  - 택배사 이름은 구매자 주문 상세와 같은 COURIER_LABEL (화면마다 이름이 다르지 않게)
 *  - 송장번호는 숫자만 10~14자리. 칠 때 하이픈·공백은 버린다
 *  - 발송한 뒤 송장은 고칠 수 없다 (P1, 10-2 결정). 창에서 그 사실을 알린다
 *  - 보내는 중에는 창을 닫지 않고, 두 번 누름은 useRef로 막는다
 */
interface Props {
  order: SellerOrder
  onClose: () => void
  onShipped: () => void
  /** 이미 상태가 바뀐 주문 (다른 탭에서 발송, 취소 등). 부모가 안내하고 목록을 다시 부른다 */
  onStale: (message: string) => void
}

export default function ShipDialog({ order, onClose, onShipped, onStale }: Props) {
  const [courier, setCourier] = useState<Courier | ''>('')
  const [trackingNo, setTrackingNo] = useState('')
  const [touched, setTouched] = useState(false)
  const [serverErrors, setServerErrors] = useState<{ courier?: string; trackingNo?: string }>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [sending, setSending] = useState(false)
  const busy = useRef(false)

  const courierError = serverErrors.courier ?? (touched && courier === '' ? '택배사를 골라 주세요' : undefined)
  const trackingError = serverErrors.trackingNo ?? (touched ? (checkTrackingNo(trackingNo) ?? undefined) : undefined)

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (busy.current) {
      return
    }
    setTouched(true)
    if (courier === '' || checkTrackingNo(trackingNo) !== null) {
      return
    }
    busy.current = true
    setSending(true)
    setFormError(null)
    try {
      await sellerOrderApi.ship(order.sellerOrderId, { courier, trackingNo })
      onShipped()
    } catch (e) {
      if (e instanceof ApiError && (e.code === 'SELLER_ORDER_NOT_PAID' || e.code === 'SELLER_ORDER_NOT_FOUND')) {
        onStale(
          e.code === 'SELLER_ORDER_NOT_PAID'
            ? '이미 발송했거나 발송할 수 없는 주문입니다. 목록을 새로 불러옵니다.'
            : '주문을 찾을 수 없습니다. 목록을 새로 불러옵니다.',
        )
        return
      }
      if (e instanceof ApiError && e.code === 'INVALID_INPUT' && e.fields.length > 0) {
        const next: { courier?: string; trackingNo?: string } = {}
        for (const { field, reason } of e.fields) {
          if (field === 'courier' || field === 'trackingNo') {
            next[field] = reason
          }
        }
        setServerErrors(next)
        return
      }
      setFormError(errorMessage(e))
    } finally {
      busy.current = false
      setSending(false)
    }
  }

  return (
    <Dialog
      open
      onClose={() => {
        if (!sending) {
          onClose()
        }
      }}
      fullWidth
      maxWidth="xs"
      aria-labelledby="ship-title"
    >
      <form noValidate onSubmit={(event) => void submit(event)}>
        <DialogTitle id="ship-title">발송 처리</DialogTitle>
        <DialogContent>
          <Stack spacing={1}>
            <Typography variant="body2" color="text.secondary">
              주문번호 {order.orderNo}
            </Typography>
            <Alert severity="info">발송한 뒤에는 택배사와 송장번호를 고칠 수 없습니다. 한 번 더 확인해 주세요.</Alert>
            <TextField
              select
              name="courier"
              label="택배사"
              value={courier}
              onChange={(event) => {
                const parsed = courierSchema.safeParse(event.target.value)
                setCourier(parsed.success ? parsed.data : '')
                setServerErrors((previous) => ({ ...previous, courier: undefined }))
              }}
              error={courierError !== undefined}
              helperText={courierError ?? ' '}
              disabled={sending}
              required
              fullWidth
            >
              {courierSchema.options.map((code) => (
                <MenuItem key={code} value={code}>
                  {COURIER_LABEL[code]}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              name="trackingNo"
              label="송장번호"
              placeholder="숫자만 입력"
              value={trackingNo}
              onChange={(event) => {
                setTrackingNo(formatTrackingNo(event.target.value))
                setServerErrors((previous) => ({ ...previous, trackingNo: undefined }))
              }}
              onBlur={() => setTouched(true)}
              error={trackingError !== undefined}
              helperText={trackingError ?? ' '}
              slotProps={{ htmlInput: { maxLength: TRACKING_NO_MAX, inputMode: 'numeric' } }}
              disabled={sending}
              required
              fullWidth
            />
            {formError && <Alert severity="error">{formError}</Alert>}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose} disabled={sending}>
            취소
          </Button>
          <Button type="submit" variant="contained" disabled={sending}>
            {sending ? '보내는 중…' : '발송 처리'}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  )
}