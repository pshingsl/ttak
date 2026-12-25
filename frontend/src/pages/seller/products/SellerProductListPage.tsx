import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  LinearProgress,
  Pagination,
  Paper,
  Snackbar,
  Stack,
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from '@mui/material'
import { useEffect, useRef, useState } from 'react'
import { Link as RouterLink, useLocation, useNavigate, useSearchParams } from 'react-router'
import { z } from 'zod'
import { ApiError, errorMessage } from '../../../api/envelope'
import { productApi } from '../../../api/products'
import { sellerProductApi, sellerProductStatusSchema, type SellerProduct } from '../../../api/sellerProducts.ts'
import ProductImage from '../../../components/ProductImage'
import QueryError from '../../../components/QueryError'
import { useApiQuery } from '../../../hooks/useApiQuery'
import { formatShippingFee, formatWon } from '../../../utils/format'
import ProductEditDialog from './ProductEditDialog'

/**
 * 내 상품 관리 (UI-S-02, FR-PRD-02·05, api.md 4.5-2). 승인된 판매자 (router.tsx).
 *  - 거르기(전체·판매 중·판매 중지)와 페이지 번호는 주소창에 둔다 (?status=STOPPED&page=2, 상품 목록과 같은 방식)
 *  - 수정은 목록에서 창으로 (F-2-2 결정). 판매 중지·재개는 바로 처리하고 알림만, 삭제는 확인 창 뒤에 (F-2-2 결정)
 *  - 데모 판매자의 기본 상품은 중지·삭제할 수 없다 (409 DEMO_PRODUCT_PROTECTED). 서버가 막고 화면은 안내한다
 *  - 버튼 처리 중에는 그 상품의 버튼을 모두 막고, useRef로 두 번 누름을 막는다
 */

const PRODUCT_PAGE_SIZE = 20
const pageParamSchema = z.coerce.number().int().positive()
/** 등록 화면이 돌아올 때 넘기는 알림 (navigate state). 모양이 다르면 무시한다 */
const noticeStateSchema = z.object({ notice: z.string() })

type Notice = { kind: 'success' | 'error'; message: string }

export default function SellerProductListPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const location = useLocation()
  const navigate = useNavigate()

  const parsedStatus = sellerProductStatusSchema.safeParse(searchParams.get('status'))
  const status = parsedStatus.success ? parsedStatus.data : null
  const parsedPage = pageParamSchema.safeParse(searchParams.get('page') ?? undefined)
  const page = parsedPage.success ? parsedPage.data : 1

  const products = useApiQuery(`seller-products-${status ?? 'ALL'}-${page}`, (signal) =>
    sellerProductApi.list(status, page - 1, PRODUCT_PAGE_SIZE, signal),
  )
  const categories = useApiQuery('categories', (signal) => productApi.categories(signal))

  // 등록 화면에서 넘어온 알림은 처음 한 번만 보여 준다 (새로고침하면 다시 뜨지 않게 state를 비운다)
  const [notice, setNotice] = useState<Notice | null>(() => {
    const parsed = noticeStateSchema.safeParse(location.state)
    return parsed.success ? { kind: 'success', message: parsed.data.notice } : null
  })
  useEffect(() => {
    if (location.state !== null) {
      // 알림은 위 useState가 이미 받았다. 주소창 기록의 state만 비운다 (바꾼 뒤에는 state가 null이라 다시 돌지 않음)
      void navigate(`${location.pathname}${location.search}`, { replace: true, state: null })
    }
  }, [location.state, location.pathname, location.search, navigate])

  const [editing, setEditing] = useState<SellerProduct | null>(null)
  const [deleting, setDeleting] = useState<SellerProduct | null>(null)
  const [workingId, setWorkingId] = useState<number | null>(null)
  const busy = useRef(false)

  function setQuery(next: { status?: string | null; page?: number }) {
    const params = new URLSearchParams()
    const nextStatus = next.status === undefined ? status : next.status
    const nextPage = next.page ?? 1
    if (nextStatus) params.set('status', nextStatus)
    if (nextPage > 1) params.set('page', String(nextPage))
    setSearchParams(params)
  }

  /** 상품 하나에 대한 요청을 한 번에 하나만 보낸다. 끝나면 목록을 다시 부른다 */
  async function run(product: SellerProduct, action: () => Promise<unknown>, success: string) {
    if (busy.current) {
      return
    }
    busy.current = true
    setWorkingId(product.productId)
    try {
      await action()
      setNotice({ kind: 'success', message: success })
    } catch (e) {
      setNotice({ kind: 'error', message: actionErrorMessage(e) })
    } finally {
      busy.current = false
      setWorkingId(null)
      products.reload()
    }
  }

  const data = products.data

  return (
    <Stack spacing={2}>
      <Stack direction="row" sx={{ alignItems: 'center', justifyContent: 'space-between', gap: 1, flexWrap: 'wrap' }}>
        <ToggleButtonGroup
          size="small"
          exclusive
          value={status ?? 'ALL'}
          onChange={(_event, value: unknown) => {
            if (typeof value === 'string') {
              setQuery({ status: value === 'ALL' ? null : value })
            }
          }}
          aria-label="상품 상태 거르기"
        >
          <ToggleButton value="ALL">전체</ToggleButton>
          <ToggleButton value="ON_SALE">판매 중</ToggleButton>
          <ToggleButton value="STOPPED">판매 중지</ToggleButton>
        </ToggleButtonGroup>
        <Button variant="contained" component={RouterLink} to="/seller/products/new">
          상품 등록
        </Button>
      </Stack>

      {products.error && <QueryError error={products.error} onRetry={products.reload} />}
      <Box sx={{ height: 4 }}>{products.loading && <LinearProgress aria-label="상품을 불러오는 중" />}</Box>

      {data && data.content.length === 0 && (
        <Paper variant="outlined" sx={{ p: 6, textAlign: 'center' }}>
          <Typography color="text.secondary" gutterBottom>
            {status === null && page === 1 ? '아직 등록한 상품이 없습니다.' : '이 조건에 맞는 상품이 없습니다.'}
          </Typography>
          {status === null && page === 1 ? (
            <Button component={RouterLink} to="/seller/products/new">
              첫 상품 등록하기
            </Button>
          ) : (
            <Button onClick={() => setQuery({ status: null })}>전체 보기</Button>
          )}
        </Paper>
      )}

      {data && data.content.length > 0 && (
        <Stack spacing={1.5} component="ul" sx={{ listStyle: 'none', p: 0, m: 0 }}>
          {data.content.map((product) => (
            <li key={product.productId}>
              <ProductRow
                product={product}
                disabled={workingId !== null}
                onEdit={() => setEditing(product)}
                onToggle={() =>
                  void run(
                    product,
                    () => sellerProductApi.changeStatus(product.productId, product.status === 'ON_SALE' ? 'STOPPED' : 'ON_SALE'),
                    product.status === 'ON_SALE' ? `${product.name} 판매를 중지했습니다.` : `${product.name} 판매를 다시 시작했습니다.`,
                  )
                }
                onDelete={() => setDeleting(product)}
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

      {editing && (
        <ProductEditDialog
          key={editing.productId}
          product={editing}
          categories={categories.data ?? []}
          onClose={() => setEditing(null)}
          onSaved={(name) => {
            setEditing(null)
            setNotice({ kind: 'success', message: `${name} 상품을 수정했습니다.` })
            products.reload()
          }}
          onGone={() => {
            setEditing(null)
            setNotice({ kind: 'error', message: '이미 삭제된 상품입니다.' })
            products.reload()
          }}
        />
      )}

      <Dialog
        open={deleting !== null}
        onClose={() => {
          if (workingId === null) {
            setDeleting(null)
          }
        }}
        aria-labelledby="product-delete-title"
      >
        <DialogTitle id="product-delete-title">상품을 삭제할까요?</DialogTitle>
        <DialogContent>
          <DialogContentText>
            <strong>{deleting?.name}</strong>
            <br />
            삭제하면 되돌릴 수 없고 구매자에게 더 이상 보이지 않습니다. 이미 들어온 주문과 정산은 그대로 남습니다.
            잠시 판매를 멈추려면 "판매 중지"를 쓰세요.
          </DialogContentText>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDeleting(null)} disabled={workingId !== null}>
            취소
          </Button>
          <Button
            color="error"
            variant="contained"
            disabled={workingId !== null}
            onClick={() => {
              const target = deleting
              if (target) {
                void run(target, () => sellerProductApi.remove(target.productId), `${target.name} 상품을 삭제했습니다.`).then(() =>
                  setDeleting(null),
                )
              }
            }}
          >
            {workingId !== null ? '삭제하는 중…' : '삭제'}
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

/** 판매 중지·재개·삭제 실패 문장 (api.md 4.5-2) */
function actionErrorMessage(e: unknown): string {
  if (e instanceof ApiError) {
    if (e.code === 'DEMO_PRODUCT_PROTECTED') {
      return '데모 판매자의 기본 상품은 판매 중지하거나 삭제할 수 없습니다.'
    }
    if (e.code === 'PRODUCT_NOT_FOUND') {
      return '이미 삭제된 상품입니다. 목록을 새로 불러옵니다.'
    }
  }
  return errorMessage(e)
}

function ProductRow({
  product,
  disabled,
  onEdit,
  onToggle,
  onDelete,
}: {
  product: SellerProduct
  disabled: boolean
  onEdit: () => void
  onToggle: () => void
  onDelete: () => void
}) {
  const onSale = product.status === 'ON_SALE'
  return (
    <Card variant="outlined">
      <CardContent sx={{ display: 'flex', gap: 2, alignItems: 'center', flexWrap: 'wrap' }}>
        <Box sx={{ width: 72, flexShrink: 0, opacity: onSale ? 1 : 0.5 }}>
          <ProductImage url={product.mainImageUrl} alt={product.name} />
        </Box>
        <Box sx={{ flexGrow: 1, minWidth: 160 }}>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
            <Chip size="small" label={onSale ? '판매 중' : '판매 중지'} color={onSale ? 'success' : 'default'} />
            <Typography variant="caption" color="text.secondary">
              {product.categoryName}
            </Typography>
          </Stack>
          <Typography sx={{ fontWeight: 600, mt: 0.5 }}>{product.name}</Typography>
          <Typography variant="body2">
            {formatWon(product.price)} · {formatShippingFee(product.shippingFee)}
          </Typography>
        </Box>
        <Stack direction="row" spacing={0.5} sx={{ flexShrink: 0 }}>
          <Button size="small" onClick={onEdit} disabled={disabled}>
            수정
          </Button>
          <Button size="small" onClick={onToggle} disabled={disabled}>
            {onSale ? '판매 중지' : '판매 재개'}
          </Button>
          <Button size="small" color="error" onClick={onDelete} disabled={disabled}>
            삭제
          </Button>
        </Stack>
      </CardContent>
    </Card>
  )
}