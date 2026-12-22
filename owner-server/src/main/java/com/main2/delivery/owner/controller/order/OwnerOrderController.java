package com.main2.delivery.owner.controller.order;

import com.main2.delivery.common.log.AuditLog;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.owner.dto.order.OrderAcceptRequestDto;
import com.main2.delivery.owner.dto.order.OrderRejectRequestDto;
import com.main2.delivery.owner.dto.order.OrderStatusResponseDto;
import com.main2.delivery.owner.dto.order.OwnerOrderHistoryResponseDto;
import com.main2.delivery.owner.dto.order.OwnerOrderResponseDto;
import com.main2.delivery.owner.dto.order.OwnerOrderTodaySummaryDto;
import com.main2.delivery.owner.service.order.OwnerOrderHistoryService;
import com.main2.delivery.owner.service.order.OwnerOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDate;
import java.util.List;

// 점주 주문 API: 실시간 구독, 진행 중 주문, 접수·거절·조리 완료, 주문 내역·상세·오늘 요약
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner")
public class OwnerOrderController {

    private final OwnerOrderService ownerOrderService;
    private final OwnerOrderHistoryService ownerOrderHistoryService;

    // 1. 실시간 구독 (SSE). ApiResponse 로 감싸지 않고 이벤트 스트림 그대로
    @GetMapping(value = "/stores/{storeId}/orders/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribe(@AuthenticationPrincipal LoginUser user, @PathVariable Long storeId) {
        return ownerOrderService.subscribe(user.id(), storeId);
    }

    // 2. 진행 중 주문 (PENDING·ACCEPTED·COOKING·COOKED, 먼저 들어온 순)
    @GetMapping("/stores/{storeId}/orders/active")
    public ApiResponse<List<OwnerOrderResponseDto>> getActiveOrders(@AuthenticationPrincipal LoginUser user,
                                                                    @PathVariable Long storeId) {
        return ApiResponse.ok(ownerOrderService.getActiveOrders(user.id(), storeId));
    }

    // 3. 접수
    @AuditLog(action = "ORDER_ACCEPT", targetType = "ORDER", targetId = "#orderId", detail = "#request")
    @PostMapping("/orders/{orderId}/accept")
    public ApiResponse<OrderStatusResponseDto> accept(@AuthenticationPrincipal LoginUser user,
                                                      @PathVariable Long orderId,
                                                      @RequestBody OrderAcceptRequestDto request) {
        return ApiResponse.ok(ownerOrderService.accept(user.id(), orderId, request));
    }

    // 4. 거절
    @AuditLog(action = "ORDER_REJECT", targetType = "ORDER", targetId = "#orderId", detail = "#request")
    @PostMapping("/orders/{orderId}/reject")
    public ApiResponse<OrderStatusResponseDto> reject(@AuthenticationPrincipal LoginUser user,
                                                      @PathVariable Long orderId,
                                                      @RequestBody OrderRejectRequestDto request) {
        return ApiResponse.ok(ownerOrderService.reject(user.id(), orderId, request));
    }

    // 4-1. 자동 접수·거절 멈춤 (DUDU-119): 팝업에서 거절을 누르거나 시간을 바꾸면 화면이 부름 → 점주가 직접 처리
    @PostMapping("/orders/{orderId}/auto-hold")
    public ApiResponse<Void> holdAuto(@AuthenticationPrincipal LoginUser user, @PathVariable Long orderId) {
        ownerOrderService.holdAuto(user.id(), orderId);
        return ApiResponse.ok(null);
    }

    // 5. 조리 완료
    @AuditLog(action = "ORDER_COOKED", targetType = "ORDER", targetId = "#orderId")
    @PostMapping("/orders/{orderId}/cooked")
    public ApiResponse<OrderStatusResponseDto> cooked(@AuthenticationPrincipal LoginUser user,
                                                      @PathVariable Long orderId) {
        return ApiResponse.ok(ownerOrderService.cooked(user.id(), orderId));
    }

    // 6. 주문 내역 (예: ?from=2026-11-25&to=2026-11-30&status=ACCEPTED&page=0&size=20)
    @GetMapping("/stores/{storeId}/orders")
    public ApiResponse<OwnerOrderHistoryResponseDto> getHistory(@AuthenticationPrincipal LoginUser user,
                                                                @PathVariable Long storeId,
                                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                                @RequestParam(required = false) String status,
                                                                @RequestParam(defaultValue = "0") int page,
                                                                @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(ownerOrderHistoryService.getHistory(user.id(), storeId, from, to, status, page, size));
    }

    // 7. 오늘 요약 (주문 수, 배달 완료 기준 매출·예상 입금액, 진행 중, 취소·거절 수)
    @GetMapping("/stores/{storeId}/orders/summary/today")
    public ApiResponse<OwnerOrderTodaySummaryDto> getTodaySummary(@AuthenticationPrincipal LoginUser user,
                                                                  @PathVariable Long storeId) {
        return ApiResponse.ok(ownerOrderHistoryService.getTodaySummary(user.id(), storeId));
    }

    // 8. 주문 상세
    @GetMapping("/orders/{orderId}")
    public ApiResponse<OwnerOrderResponseDto> getDetail(@AuthenticationPrincipal LoginUser user,
                                                        @PathVariable Long orderId) {
        return ApiResponse.ok(ownerOrderHistoryService.getDetail(user.id(), orderId));
    }
}
