import { createBrowserRouter } from 'react-router'
import AdminLayout from '../layouts/AdminLayout'
import MainLayout from '../layouts/MainLayout'
import AdminHomePage from '../pages/admin/AdminHomePage'
import AdminLoginPage from '../pages/admin/AdminLoginPage'
import CartPage from '../pages/cart/CartPage'
import LoginPage from '../pages/LoginPage'
import NotFoundPage from '../pages/NotFoundPage'
import ProductDetailPage from '../pages/products/ProductDetailPage'
import ProductListPage from '../pages/products/ProductListPage'
import SellerHomePage from '../pages/SellerHomePage'
import SignupPage from '../pages/signup/SignupPage'
import { RequireAdmin, RequireMember, RequireSeller } from './guards'

/**
 * 화면 주소 (requirements.md 화면 목록 UI-B, UI-S, UI-A).
 *  - /           구매자. 상품 목록(/)·상세(/products/:id)·로그인·회원가입은 로그인 없이 본다 (api.md 1.1 공개 API)
 *  - /cart       장바구니: 로그인한 회원
 *  - /seller/*   판매자 센터: 회원 + 승인된 판매자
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
        path: 'seller',
        element: (
          <RequireMember>
            <RequireSeller>
              <SellerHomePage />
            </RequireSeller>
          </RequireMember>
        ),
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