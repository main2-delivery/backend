package com.main2.delivery.customer.controller.order;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.log.ActivityType;
import com.main2.delivery.common.log.UserActivity;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.order.OrderCancelRequest;
import com.main2.delivery.customer.dto.order.OrderCancelResponse;
import com.main2.delivery.customer.dto.order.OrderCreateRequest;
import com.main2.delivery.customer.dto.order.OrderCreateResponse;
import com.main2.delivery.customer.dto.order.OrderDetailResponse;
import com.main2.delivery.customer.dto.order.OrderListResponse;
import com.main2.delivery.customer.dto.payment.PaymentDetailResponse;
import com.main2.delivery.customer.service.order.OrderService;
import com.main2.delivery.customer.service.payment.PaymentQueryService;

import lombok.RequiredArgsConstructor;

@RestController 
@RequestMapping("/api/customer/orders")
@RequiredArgsConstructor 
public class OrderController {
    private final OrderService orderService;
    private final PaymentQueryService paymentQueryService;

    // [1] 주문 생성
    @UserActivity(type = ActivityType.ORDER_CREATE, targetId = "#result.data().orderId")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<OrderCreateResponse> createOrder(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody OrderCreateRequest req) {
        return ApiResponse.ok(orderService.createOrder(loginUser.id(), req));
    }

    // [2] 내 주문 목록
    @GetMapping
    public ApiResponse<OrderListResponse> getOrders(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(orderService.getOrders(loginUser.id(), page, size));
    }

    // [3] 주문 상세
    @GetMapping("/{orderId}")
    public ApiResponse<OrderDetailResponse> getOrder(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable Long orderId) {
        return ApiResponse.ok(orderService.getOrder(loginUser.id(), orderId));
    }

    // [4] 접수 전 주문 취소 (사유는 선택)
    @UserActivity(type = ActivityType.ORDER_CANCEL, targetId = "#orderId")
    @PostMapping("/{orderId}/cancel")
    public ApiResponse<OrderCancelResponse> cancelOrder(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable Long orderId,
            @RequestBody(required = false) OrderCancelRequest req) {
        return ApiResponse.ok(orderService.cancelOrder(loginUser.id(), orderId, req));
    }

    // [5] 주문의 결제·환불 내역
    @GetMapping("/{orderId}/payment")
    public ApiResponse<PaymentDetailResponse> getPayment(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable Long orderId) {
        return ApiResponse.ok(paymentQueryService.getPayment(loginUser.id(), orderId));
    }
}