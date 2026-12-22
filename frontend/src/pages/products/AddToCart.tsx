import AddShoppingCartIcon from '@mui/icons-material/AddShoppingCart'
import { Alert, Button, Snackbar, Stack, Typography } from '@mui/material'
import { useEffect, useEffectEvent, useState } from 'react'
import { Link as RouterLink, useLocation, useNavigate, useSearchParams } from 'react-router'
import { cartApi } from '../../api/cart'
import { ApiError, errorMessage } from '../../api/envelope'
import QuantityStepper from '../../components/QuantityStepper'
import { useAuthStore } from '../../stores/authStore'
import { ADD_TO_CART_PARAM, loginUrlForAddToCart, parseAddToCart, QUANTITY_MAX, QUANTITY_MIN } from '../cart/cartQuantity'

/**
 * 상품 상세의 "장바구니 담기" (UI-B-03, FR-ORD-01, api.md 4.6-3).
 *  - 담은 뒤에는 상품 화면에 머물고 아래에 알림을 띄운다 (F-1-3 결정)
 *  - 로그인하지 않았으면 로그인 화면으로 보내고, 로그인 뒤 돌아오면 **자동으로 담는다** (F-1-3 결정, cartQuantity.ts)
 *  - 자기 상품은 서버가 409 SELF_PURCHASE_NOT_ALLOWED로 막는다 (POL-38). 화면은 판매자 ID를 모르므로 미리 막지 않는다
 */

/**
 * 이미 처리한 "자동 담기"(주소의 기록 칸 key). 같은 기록 칸에서 두 번 담지 않게 한다.
 * 주소에서 addToCart를 지우는 것이 첫 번째 방어, 이 기억이 두 번째 방어다
 * (conventions.md 14장: 한 번만 보내야 하는 요청은 프론트에서도 막는다. Ticksy StrictMode 중복 결제 경험)
 */
const handledAutoAdds = new Set<string>()

type Notice = { kind: 'success'; message: string } | { kind: 'error'; message: string }

export default function AddToCart({ productId }: { productId: number }) {
  const navigate = useNavigate()
  const location = useLocation()
  const [searchParams, setSearchParams] = useSearchParams()
  const ready = useAuthStore((state) => state.ready)
  const isMember = useAuthStore((state) => state.session?.kind === 'MEMBER')

  const [quantity, setQuantity] = useState(QUANTITY_MIN)
  const [adding, setAdding] = useState(false)
  const [notice, setNotice] = useState<Notice | null>(null)

  async function add(count: number) {
    setAdding(true)
    try {
      const result = await cartApi.add(productId, count)
      setNotice({
        kind: 'success',
        // 같은 상품이 이미 있으면 서버가 수량을 더한다 (응답 quantity는 더한 뒤 수량)
        message:
          result.quantity === count
            ? '장바구니에 담았습니다.'
            : `이미 담긴 상품이라 수량을 더했습니다. (지금 ${result.quantity}개)`,
      })
    } catch (e) {
      setNotice({ kind: 'error', message: addErrorMessage(e) })
    } finally {
      setAdding(false)
    }
  }

  // [로그인 뒤 자동 담기] 주소에 addToCart가 있고 로그인 복원이 끝났으면 한 번 담는다.
  // useEffectEvent(React 19.2+): 효과에서 부르지만 효과를 다시 돌릴 이유는 아닌 함수. 늘 최신 값(수량, 로그인 상태)을 본다
  const autoAdd = useEffectEvent((historyKey: string) => {
    if (handledAutoAdds.has(historyKey)) {
      return
    }
    handledAutoAdds.add(historyKey)
    // 1) 주소에서 먼저 지운다 (replace: 기록을 새로 만들지 않음) → 새로고침·뒤로 가기로 다시 담기지 않는다
    const next = new URLSearchParams(searchParams)
    next.delete(ADD_TO_CART_PARAM)
    setSearchParams(next, { replace: true })
    // 2) 로그인했고 수량이 올바를 때만 담는다. 로그인 화면에서 그냥 돌아왔으면(로그인 안 함) 아무것도 안 한다
    const count = parseAddToCart(searchParams)
    if (isMember && count !== null) {
      void add(count)
    }
  })

  const hasAutoAddParam = searchParams.has(ADD_TO_CART_PARAM)
  useEffect(() => {
    if (!hasAutoAddParam || !ready) {
      return
    }
    // 바로 부르지 않고 다음 차례로 예약하고, 정리될 때 취소한다.
    //  - 효과 안에서 곧바로 화면 상태를 바꾸지 않는다 (oxlint react/set-state-in-effect)
    //  - 개발 모드 StrictMode가 효과를 두 번 돌리면 첫 예약은 취소돼서 한 번만 실행된다 (handledAutoAdds는 한 겹 더)
    const timer = setTimeout(() => autoAdd(location.key), 0)
    return () => clearTimeout(timer)
  }, [hasAutoAddParam, ready, location.key])

  function handleClick() {
    if (!isMember) {
      // 로그인 화면으로. 돌아오면 위 효과가 이 수량을 담는다
      void navigate(loginUrlForAddToCart(productId, quantity))
      return
    }
    if (!adding) {
      void add(quantity) // 두 번 눌러도 한 번만 (버튼도 막지만 한 번 더 확인)
    }
  }

  return (
    <>
      <Stack direction="row" spacing={2} sx={{ alignItems: 'center' }}>
        <Typography variant="body2" color="text.secondary">
          수량
        </Typography>
        <QuantityStepper
          value={quantity}
          min={QUANTITY_MIN}
          max={QUANTITY_MAX}
          onChange={setQuantity}
          disabled={adding}
        />
      </Stack>
      <Button
        variant="contained"
        size="large"
        startIcon={<AddShoppingCartIcon />}
        onClick={handleClick}
        // 로그인 복원 중에는 회원인지 아직 몰라서 잠깐 막는다 (로그인했는데 로그인 화면으로 보내지 않게)
        disabled={!ready || adding}
      >
        {adding ? '담는 중…' : '장바구니 담기'}
      </Button>

      <Snackbar
        open={notice !== null}
        autoHideDuration={notice?.kind === 'success' ? 4000 : 6000}
        onClose={(_event, reason) => {
          if (reason !== 'clickaway') {
            setNotice(null)
          }
        }}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'center' }}
      >
        {/* Snackbar는 자식이 하나여야 해서, 닫혀 있을 때도 빈 Alert 대신 notice가 있을 때만 그린다 */}
        {notice ? (
          <Alert
            severity={notice.kind}
            variant="filled"
            onClose={() => setNotice(null)}
            action={
              notice.kind === 'success' ? (
                <Button color="inherit" size="small" component={RouterLink} to="/cart">
                  장바구니 보기
                </Button>
              ) : undefined
            }
          >
            {notice.message}
          </Alert>
        ) : undefined}
      </Snackbar>
    </>
  )
}

/** 담기 실패 문장. 수량·종류 상한(400)은 서버가 칸별 이유를 주므로 그것을 쓴다 */
function addErrorMessage(e: unknown): string {
  if (e instanceof ApiError) {
    if (e.code === 'PRODUCT_NOT_FOUND') {
      return '판매가 끝난 상품이라 담을 수 없습니다.'
    }
    if (e.code === 'INVALID_INPUT' && e.fields.length > 0) {
      const field = e.fields[0]
      if (field?.field === 'quantity') {
        return `장바구니에 담을 수 있는 수량은 ${QUANTITY_MAX}개까지입니다.`
      }
      if (field?.field === 'productId') {
        return '장바구니에 담을 수 있는 상품 종류가 가득 찼습니다. 다른 상품을 빼고 다시 시도해 주세요.'
      }
    }
  }
  return errorMessage(e)
}