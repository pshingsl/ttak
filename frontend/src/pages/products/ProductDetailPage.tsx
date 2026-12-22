import ArrowBackIcon from '@mui/icons-material/ArrowBack'
import { Box, Button, Chip, Divider, LinearProgress, Paper, Stack, Typography } from '@mui/material'
import { z } from 'zod'
import { Link as RouterLink, useLocation, useNavigate, useParams } from 'react-router'
import { productApi, type Product } from '../../api/products'
import ProductImage from '../../components/ProductImage'
import QueryError from '../../components/QueryError'
import { useApiQuery } from '../../hooks/useApiQuery'
import { formatShippingFee, formatWon } from '../../utils/format'
import AddToCart from './AddToCart'

/**
 * 상품 상세 (UI-B-03, FR-PRD-03). 로그인 없이 볼 수 있다.
 * 장바구니 담기는 AddToCart.tsx (F-1-3).
 *
 * 없거나 판매 중이 아닌 상품은 서버가 404 PRODUCT_NOT_FOUND를 준다 (api.md 4.6-1).
 * 판매자 본인이 중지한 상품도 여기서는 안 보인다 (판매자는 판매자 센터의 내 상품 목록으로 봄)
 */

const productIdSchema = z.coerce.number().int().positive()

export default function ProductDetailPage() {
  const params = useParams()
  // 주소의 상품 번호는 사용자가 고칠 수 있으므로 확인한다. 숫자가 아니면 서버에 묻지 않고 "없는 상품"
  const parsed = productIdSchema.safeParse(params.productId)
  const productId = parsed.success ? parsed.data : null

  if (productId === null) {
    return <ProductNotFound />
  }
  // key: 상품 번호가 바뀌면(다른 상품 링크) 이전 상품 내용을 남기지 않고 새로 그린다
  return <ProductDetail key={productId} productId={productId} />
}

function ProductDetail({ productId }: { productId: number }) {
  const { data: product, error, loading, reload } = useApiQuery(`product-${productId}`, (signal) =>
    productApi.detail(productId, signal),
  )

  if (error?.code === 'PRODUCT_NOT_FOUND') {
    return <ProductNotFound />
  }

  return (
    <Stack spacing={2}>
      <BackToList />
      {loading && <LinearProgress aria-label="상품을 불러오는 중" />}
      {error && <QueryError error={error} onRetry={reload} />}
      {product && <ProductInfo product={product} />}
    </Stack>
  )
}

function ProductInfo({ product }: { product: Product }) {
  return (
    <Paper sx={{ p: { xs: 2, md: 4 } }}>
      <Box
        sx={{
          display: 'grid',
          gap: { xs: 2, md: 4 },
          gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' },
        }}
      >
        <ProductImage url={product.mainImageUrl} alt={product.name} />

        <Stack spacing={2}>
          <Box>
            <Chip label={product.categoryName} size="small" variant="outlined" sx={{ mb: 1 }} />
            <Typography variant="body2" color="text.secondary">
              {product.sellerName}
            </Typography>
            <Typography variant="h5" component="h1">
              {product.name}
            </Typography>
          </Box>

          <Typography variant="h4" component="p">
            {formatWon(product.price)}
          </Typography>

          <Divider />

          <Box>
            <Typography variant="body2">{formatShippingFee(product.shippingFee)}</Typography>
            {/* POL-07: 같은 판매자 상품을 함께 사면 배송비는 그중 가장 큰 것 하나만 낸다 */}
            <Typography variant="caption" color="text.secondary">
              같은 판매자의 상품을 함께 주문하면 배송비는 그중 가장 큰 금액 한 번만 냅니다.
            </Typography>
          </Box>
          
          <Divider />

          <AddToCart productId={product.productId} />
        </Stack>
      </Box>
    </Paper>
  )
}

/**
 * 목록으로 돌아가기. 목록에서 들어왔으면 뒤로 가기(보던 검색 조건·페이지 그대로),
 * 주소를 직접 열었으면(앱 안 기록이 없음) 첫 화면으로
 */
function BackToList() {
  const location = useLocation()
  const navigate = useNavigate()
  const cameFromApp = location.key !== 'default'

  return (
    <Box>
      <Button
        startIcon={<ArrowBackIcon />}
        onClick={() => void (cameFromApp ? navigate(-1) : navigate('/'))}
      >
        목록으로
      </Button>
    </Box>
  )
}

function ProductNotFound() {
  return (
    <Paper sx={{ p: 4 }}>
      <Stack spacing={2} sx={{ alignItems: 'flex-start' }}>
        <Typography variant="h6">상품을 찾을 수 없습니다</Typography>
        <Typography color="text.secondary">판매가 끝났거나 없는 상품입니다.</Typography>
        <Button component={RouterLink} to="/">
          상품 목록으로
        </Button>
      </Stack>
    </Paper>
  )
}