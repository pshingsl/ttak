import { createBrowserRouter, Navigate } from 'react-router'
import AdminLayout from '../layouts/AdminLayout'
import MainLayout from '../layouts/MainLayout'
import AdminHomePage from '../pages/admin/AdminHomePage'
import AdminLoginPage from '../pages/admin/AdminLoginPage'
import CartPage from '../pages/cart/CartPage'
import LoginPage from '../pages/LoginPage'
import NotFoundPage from '../pages/NotFoundPage'
import OrderPage from '../pages/order/OrderPage'
import OrderDetailPage from '../pages/orders/OrderDetailPage'
import OrderListPage from '../pages/orders/OrderListPage'
import PaymentFailPage from '../pages/payment/PaymentFailPage'
import PaymentSuccessPage from '../pages/payment/PaymentSuccessPage'
import ProductDetailPage from '../pages/products/ProductDetailPage'
import ProductListPage from '../pages/products/ProductListPage'
import SellerApplyPage from '../pages/seller/apply/SellerApplyPage'
import SellerOrderListPage from '../pages/seller/orders/SellerOrderListPage'
import ProductCreatePage from '../pages/seller/products/ProductCreatePage'
import SellerProductListPage from '../pages/seller/products/SellerProductListPage'
import SellerSettlementPage from '../pages/seller/settlements/SellerSettlementPage'
import SettlementDetailPage from '../pages/seller/settlements/SettlementDetailPage'
import SellerLayout from '../pages/seller/SellerLayout'
import SignupPage from '../pages/signup/SignupPage'
import { RequireAdmin, RequireMember, RequireSeller } from './guards'

/**
 * 화면 주소 (requirements.md 화면 목록 UI-B, UI-S, UI-A).
 *  - /           구매자. 상품 목록(/)·상세(/products/:id)·로그인·회원가입은 로그인 없이 본다 (api.md 1.1 공개 API)
 *  - /cart, /order          장바구니·주문서: 로그인한 회원
 *  - /orders, /orders/:id   주문 내역·상세(구매 확정): 로그인한 회원
 *  - /payment/success|fail  Toss 결제창이 돌아오는 주소. 성공은 승인 요청을 보내므로 로그인한 회원, 실패는 안내만
 *  - /seller/apply  판매자 신청·신청 상태: 로그인한 회원 (아직 판매자가 아니어도 됨)
 *  - /seller/*   판매자 센터: 회원 + 승인된 판매자. 위쪽 탭(SellerLayout) 안에 상품(/seller/products, 등록 /seller/products/new)·주문(/seller/orders)·정산(/seller/settlements, 상세 /seller/settlements/:id)
 *  - /admin/*    관리자: 관리자 토큰
 * 각 화면은 F-1(구매자), F-2(판매자), F-3(관리자)에서 이 표에 추가한다
 */
export const router = createBrowserRouter([
  {
    path: '/',
    element: <MainLayout />,
    children: [
      { index: true, element: <ProductListPage /> },
      { path: 'products/:productId', element: <ProductDetailPage /> },
      { path: 'login', element: <LoginPage /> },
      { path: 'signup', element: <SignupPage /> },
      {
        path: 'cart',
        element: (
          <RequireMember>
            <CartPage />
          </RequireMember>
        ),
      },
      {
        path: 'order',
        element: (
          <RequireMember>
            <OrderPage />
          </RequireMember>
        ),
      },
      {
        path: 'orders',
        element: (
          <RequireMember>
            <OrderListPage />
          </RequireMember>
        ),
      },
      {
        path: 'orders/:paymentId',
        element: (
          <RequireMember>
            <OrderDetailPage />
          </RequireMember>
        ),
      },
      {
        // 로그인이 풀려 있으면 로그인 화면으로 갔다가(returnTo에 paymentKey 등 그대로) 돌아와 승인한다
        path: 'payment/success',
        element: (
          <RequireMember>
            <PaymentSuccessPage />
          </RequireMember>
        ),
      },
      { path: 'payment/fail', element: <PaymentFailPage /> },
      {
        path: 'seller/apply',
        element: (
          <RequireMember>
            <SellerApplyPage />
          </RequireMember>
        ),
      },
      {
        path: 'seller',
        element: (
          <RequireMember>
            <RequireSeller>
              <SellerLayout />
            </RequireSeller>
          </RequireMember>
        ),
        // 판매자 센터 안의 탭 (F-2). /seller는 첫 탭(상품)으로 보낸다
        children: [
          { index: true, element: <Navigate to="products" replace /> },
          { path: 'products', element: <SellerProductListPage /> },
          { path: 'products/new', element: <ProductCreatePage /> },
          { path: 'orders', element: <SellerOrderListPage /> },
          { path: 'settlements', element: <SellerSettlementPage /> },
          { path: 'settlements/:settlementId', element: <SettlementDetailPage /> },
        ],
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
  { path: '/admin/login', element: <AdminLoginPage /> },
  {
    path: '/admin',
    element: (
      <RequireAdmin>
        <AdminLayout />
      </RequireAdmin>
    ),
    children: [{ index: true, element: <AdminHomePage /> }],
  },
])