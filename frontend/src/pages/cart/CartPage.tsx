import DeleteOutlineIcon from '@mui/icons-material/DeleteOutlined'
import {
  Alert,
  Box,
  Button,
  Chip,
  Divider,
  IconButton,
  LinearProgress,
  Link,
  Paper,
  Snackbar,
  Stack,
  Typography,
} from '@mui/material'
import { useState } from 'react'
import { Link as RouterLink } from 'react-router'
import { cartApi, type CartLine, type CartSellerGroup } from '../../api/cart'
import { ApiError, errorMessage } from '../../api/envelope'
import ProductImage from '../../components/ProductImage'
import QuantityStepper from '../../components/QuantityStepper'
import QueryError from '../../components/QueryError'
import { useApiQuery } from '../../hooks/useApiQuery'
import { formatShippingFee, formatWon } from '../../utils/format'
import { QUANTITY_MAX, QUANTITY_MIN } from './cartQuantity'

/**
 * 장바구니 (UI-B-04, FR-ORD-01, api.md 4.6-3). 로그인한 회원만 (router.tsx의 RequireMember).
 *  - 판매자별로 묶어 보여준다. 순서는 서버가 준 대로 (최근에 담은 것부터)
 *  - **금액은 모두 서버 값**이다. 수량을 바꾸거나 빼면 서버에 보낸 뒤 장바구니를 다시 받아 금액을 바꾼다
 *    (화면에서 금액을 계산하지 않는다, conventions.md 14장)
 *  - 구매 불가(orderable=false) 상품은 흐리게 보이고, 합계에서 빠진다 (서버가 이미 빼고 계산)
 *  - 주문은 "주문 가능한 상품 전체"로 한다 (F-1-3 결정). 안 살 상품은 빼기로 지운다. 주문하기 → /order (F-1-4)
 */
export default function CartPage() {
  const cart = useApiQuery('cart', (signal) => cartApi.get(signal))
  // 지금 서버에 보내는 중인 줄. 보내는 동안과 다시 받는 동안에는 모든 수량 칸을 막는다
  // (막지 않으면 옛 수량을 보고 +를 눌러 같은 값을 두 번 보내게 된다)
  const [busyItemId, setBusyItemId] = useState<number | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const locked = busyItemId !== null || cart.loading

  async function mutate(cartItemId: number, action: () => Promise<unknown>) {
    if (locked) {
      return
    }
    setBusyItemId(cartItemId)
    try {
      await action()
    } catch (e) {
      setNotice(
        e instanceof ApiError && e.code === 'CART_ITEM_NOT_FOUND'
          ? '이미 장바구니에서 빠진 상품입니다. 목록을 새로 불러옵니다.'
          : errorMessage(e),
      )
    } finally {
      setBusyItemId(null)
      cart.reload() // 성공·실패 모두 서버의 지금 상태로 다시 그린다
    }
  }

  const data = cart.data

  return (
    <Stack spacing={3}>
      <Typography variant="h5" component="h1">
        장바구니
      </Typography>

      {cart.error && <QueryError error={cart.error} onRetry={cart.reload} />}
      <Box sx={{ height: 4 }}>{cart.loading && <LinearProgress aria-label="장바구니를 불러오는 중" />}</Box>

      {data && data.sellerGroups.length === 0 && (
        <Paper variant="outlined" sx={{ p: 6, textAlign: 'center' }}>
          <Typography color="text.secondary" gutterBottom>
            장바구니가 비었습니다.
          </Typography>
          <Button component={RouterLink} to="/">
            상품 보러 가기
          </Button>
        </Paper>
      )}

      {data && data.sellerGroups.length > 0 && (
        <>
          {data.sellerGroups.map((group) => (
            <SellerGroup
              key={group.sellerId}
              group={group}
              locked={locked}
              busyItemId={busyItemId}
              onChangeQuantity={(line, quantity) =>
                void mutate(line.cartItemId, () => cartApi.changeQuantity(line.cartItemId, quantity))
              }
              onRemove={(line) => void mutate(line.cartItemId, () => cartApi.remove(line.cartItemId))}
            />
          ))}

          <Paper sx={{ p: 3 }}>
            <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'baseline' }}>
              <Typography>결제 예정 금액</Typography>
              <Typography variant="h5" component="p">
                {formatWon(data.totalAmount)}
              </Typography>
            </Stack>
            <Typography variant="caption" color="text.secondary">
              상품 금액과 판매자별 배송비를 더한 금액입니다. 구매 불가 상품은 빠집니다. 실제 결제 금액은 주문할 때 다시 계산됩니다.
            </Typography>
                        <Button
              component={RouterLink}
              to="/order"
              variant="contained"
              size="large"
              fullWidth
              sx={{ mt: 2 }}
              // 주문 가능한 상품이 없으면(합계 0) 주문서로 가지 않는다. 바꾸는 중에도 막는다
              disabled={data.totalAmount === 0 || locked}
            >
              주문하기
            </Button>
          </Paper>
        </>
      )}

      <Snackbar
        open={notice !== null}
        autoHideDuration={6000}
        onClose={() => setNotice(null)}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'center' }}
      >
        {notice ? (
          <Alert severity="error" variant="filled" onClose={() => setNotice(null)}>
            {notice}
          </Alert>
        ) : undefined}
      </Snackbar>
    </Stack>
  )
}

/** 판매자 한 묶음: 판매자 이름, 상품 줄들, 묶음 합계(상품 금액 + 배송비) */
function SellerGroup({
  group,
  locked,
  busyItemId,
  onChangeQuantity,
  onRemove,
}: {
  group: CartSellerGroup
  locked: boolean
  busyItemId: number | null
  onChangeQuantity: (line: CartLine, quantity: number) => void
  onRemove: (line: CartLine) => void
}) {
  const hasOrderable = group.items.some((line) => line.orderable)

  return (
    <Paper variant="outlined" component="section" aria-label={`${group.sellerName} 상품`}>
      <Typography sx={{ px: 2, py: 1.5, fontWeight: 600 }}>{group.sellerName}</Typography>
      <Divider />
      <Stack divider={<Divider />}>
        {group.items.map((line) => (
          <CartRow
            key={line.cartItemId}
            line={line}
            locked={locked}
            busy={busyItemId === line.cartItemId}
            onChangeQuantity={(quantity) => onChangeQuantity(line, quantity)}
            onRemove={() => onRemove(line)}
          />
        ))}
      </Stack>
      <Divider />
      <Box sx={{ px: 2, py: 1.5, textAlign: 'right' }}>
        {hasOrderable ? (
          <Typography variant="body2">
            상품 {formatWon(group.itemAmount)} + {formatShippingFee(group.shippingFee)}
          </Typography>
        ) : (
          <Typography variant="body2" color="text.secondary">
            이 판매자의 상품은 지금 주문할 수 없습니다.
          </Typography>
        )}
      </Box>
    </Paper>
  )
}

function CartRow({
  line,
  locked,
  busy,
  onChangeQuantity,
  onRemove,
}: {
  line: CartLine
  locked: boolean
  busy: boolean
  onChangeQuantity: (quantity: number) => void
  onRemove: () => void
}) {
  return (
    <Box
      sx={{
        display: 'grid',
        // 좁은 화면: 그림 · 이름 · 수량 · 빼기 (줄 금액은 숨김. 숨긴 칸은 자리를 차지하지 않음)
        gridTemplateColumns: { xs: '64px 1fr auto auto', sm: '80px 1fr auto auto auto' },
        gap: 2,
        alignItems: 'center',
        px: 2,
        py: 1.5,
        opacity: line.orderable ? 1 : 0.6,
        bgcolor: busy ? 'action.hover' : undefined,
      }}
    >
      <ProductImage url={line.mainImageUrl} alt={line.name} />

      <Box sx={{ minWidth: 0 }}>
        <Link component={RouterLink} to={`/products/${line.productId}`} color="inherit" underline="hover">
          {line.name}
        </Link>
        <Typography variant="body2" color="text.secondary">
          {formatWon(line.price)}
        </Typography>
        {!line.orderable && <Chip label="구매 불가" size="small" color="warning" sx={{ mt: 0.5 }} />}
      </Box>

      <QuantityStepper
        value={line.quantity}
        min={QUANTITY_MIN}
        max={QUANTITY_MAX}
        onChange={onChangeQuantity}
        // 구매 불가 상품은 수량을 바꿔도 주문할 수 없으니 빼기만 할 수 있다
        disabled={locked || !line.orderable}
        label={`${line.name} 수량`}
      />

      <Typography sx={{ minWidth: 90, textAlign: 'right', display: { xs: 'none', sm: 'block' } }}>
        {line.orderable ? formatWon(line.amount) : '-'}
      </Typography>

      <IconButton aria-label={`${line.name} 빼기`} onClick={onRemove} disabled={locked}>
        <DeleteOutlineIcon />
      </IconButton>
    </Box>
  )
}