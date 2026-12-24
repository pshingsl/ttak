import type { Courier, OrderItem, OrderProgress, PaymentStatus, SellerOrder, SellerOrderStatus } from '../../api/myOrders'

/**
 * 주문 상태의 화면 이름과 "구매 확정 버튼을 보여줄지" 규칙 (FR-ORD-08, FR-CNF-01).
 * 서버는 코드(PREPARING 등)만 주고 이름은 화면이 정한다 (백엔드 OrderProgress·Courier 주석).
 */

type ChipColor = 'default' | 'primary' | 'success' | 'warning' | 'error' | 'info'

export const PROGRESS_LABEL: Record<OrderProgress, { label: string; color: ChipColor }> = {
  PAYMENT_CHECKING: { label: '결제 확인 중', color: 'warning' },
  PREPARING: { label: '상품 준비 중', color: 'default' },
  SHIPPING: { label: '배송 중', color: 'info' },
  DELIVERED: { label: '배송 완료', color: 'primary' },
  CONFIRMED: { label: '구매 확정', color: 'success' },
  CANCELED: { label: '취소', color: 'error' },
}

export const SELLER_ORDER_LABEL: Record<SellerOrderStatus, string> = {
  PAYMENT_PENDING: '결제 확인 중', // 내 주문에는 결과 모름 결제에서만 보인다 (2026-12-25 결정)
  PAID: '상품 준비 중',
  SHIPPED: '배송 중',
  DELIVERED: '배송 완료',
  CANCELED: '취소',
}

export const PAYMENT_LABEL: Record<PaymentStatus, string> = {
  READY: '결제 확인 중', // 결과 모름 (결제창을 닫은 READY는 오지 않음)
  APPROVED: '결제 완료',
  PARTIAL_CANCELED: '부분 취소',
  CANCELED: '결제 취소',
}

/** 택배사 이름 (백엔드 Courier 주석의 이름과 같게) */
export const COURIER_LABEL: Record<Courier, string> = {
  CJ: 'CJ대한통운',
  HANJIN: '한진택배',
  LOTTE: '롯데택배',
  EPOST: '우체국택배',
  LOGEN: '로젠택배',
}

/**
 * 구매 확정 버튼을 보여줄 상품: 판매자별 주문이 배송 완료이고 상품이 아직 ORDERED.
 * 서버도 같은 조건으로 막는다 (배송 완료 전이면 409 ORDER_ITEM_NOT_DELIVERED). 화면은 버튼을 숨겨서 헛걸음을 막을 뿐이다
 */
export function canConfirm(sellerOrder: SellerOrder, item: OrderItem): boolean {
  return sellerOrder.status === 'DELIVERED' && item.status === 'ORDERED'
}