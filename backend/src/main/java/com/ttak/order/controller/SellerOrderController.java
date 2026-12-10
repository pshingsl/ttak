package com.ttak.order.controller;

import com.ttak.common.exception.InvalidInputException;
import com.ttak.common.response.ApiResponse;
import com.ttak.common.response.PageResponse;
import com.ttak.order.domain.SellerOrderStatus;
import com.ttak.order.dto.SellerOrderDeliverResponse;
import com.ttak.order.dto.SellerOrderShipRequest;
import com.ttak.order.dto.SellerOrderShipResponse;
import com.ttak.order.dto.SellerOrderSummaryResponse;
import com.ttak.order.service.SellerOrderQueryService;
import com.ttak.order.service.SellerOrderService;
import com.ttak.seller.controller.CurrentSeller;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 판매자 주문 관리 API (api.md 3.5). /api/seller/** 라서 승인된 판매자만 (SellerAccessInterceptor).
 * 발송(10-2)·배송 완료(10-3)도 이 컨트롤러에 추가한다.
 */
@RestController
@RequestMapping("/api/seller/orders")
@RequiredArgsConstructor
public class SellerOrderController {

    private final SellerOrderQueryService sellerOrderQueryService;
    private final SellerOrderService sellerOrderService;

    /**
     * 내 판매자별 주문 목록 (FR-DLV-03, api.md 4.9-1). status 없으면 모든 상태.
     * status=PAYMENT_PENDING은 400: 결제 전 주문은 판매자에게 보이지 않는다 (10-1).
     * 없는 상태 이름(status=abc)은 enum 변환 실패라 GlobalExceptionHandler가 400으로 바꾼다.
     */
    @GetMapping
    public ApiResponse<PageResponse<SellerOrderSummaryResponse>> myOrders(
            @CurrentSeller long sellerId,
            @RequestParam(required = false) SellerOrderStatus status,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "0 이상이어야 합니다") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "1 이상이어야 합니다")
            @Max(value = 100, message = "100 이하여야 합니다") int size) {
        if (status != null && !status.isListableBySeller()) {
            throw new InvalidInputException("status", "결제 전 주문은 조회할 수 없습니다");
        }
        return ApiResponse.ok(sellerOrderQueryService.getMyOrders(sellerId, status, page, size));
    }

    /**
     * 발송 처리 (FR-DLV-01, api.md 4.9). 200 OK.
     * 같은 택배사·송장번호로 다시 보내면 200(멱등), 다른 값이면 409 (10-2 결정)
     */
    @PostMapping("/{sellerOrderId}/ship")
    public ApiResponse<SellerOrderShipResponse> ship(@CurrentSeller long sellerId, @PathVariable long sellerOrderId,
                                                     @Valid @RequestBody SellerOrderShipRequest request) {
        return ApiResponse.ok(sellerOrderService.ship(sellerId, sellerOrderId,
                request.courierCode(), request.trackingNo()));
    }


    /**
     * 배송 완료 처리 (FR-DLV-02, api.md 4.10). 요청 본문 없음. 200 OK.
     * 발송 후 24시간이 지나야 한다 (POL-09, 10-3 결정). 이미 배송 완료면 200, 처음 값 그대로
     */
    @PostMapping("/{sellerOrderId}/deliver")
    public ApiResponse<SellerOrderDeliverResponse> deliver(@CurrentSeller long sellerId,
                                                           @PathVariable long sellerOrderId) {
        return ApiResponse.ok(sellerOrderService.deliverBySeller(sellerId, sellerOrderId));
    }
}