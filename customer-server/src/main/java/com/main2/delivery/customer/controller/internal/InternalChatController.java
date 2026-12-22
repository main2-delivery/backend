package com.main2.delivery.customer.controller.internal;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.customer.dto.chat.AgentOrder;
import com.main2.delivery.customer.dto.coupon.MyCouponResponse;
import com.main2.delivery.customer.dto.me.NotificationSettingResponse;
import com.main2.delivery.customer.dto.payment.PaymentDetailResponse;
import com.main2.delivery.customer.service.chat.ChatToolService;

import lombok.RequiredArgsConstructor;

// ml-python 상담 에이전트 → 고객 서버 (X-Internal-Api-Key, common InternalApiKeyFilter 가 검사 → 앱은 못 부름)
// 전부 "읽기"만. 취소·설정 변경은 여기 없음 (사용자가 확인 카드를 눌러야 앱이 기존 API 로 실행)
@RestController
@RequestMapping("/internal/chat/users/{userId}")
@RequiredArgsConstructor
public class InternalChatController {

    private final ChatToolService chatToolService;

    @GetMapping("/orders")
    public ApiResponse<List<AgentOrder>> orders(@PathVariable Long userId) {
        return ApiResponse.ok(chatToolService.recentOrders(userId));
    }

    @GetMapping("/orders/{orderId}/payment")
    public ApiResponse<PaymentDetailResponse> payment(@PathVariable Long userId, @PathVariable Long orderId) {
        return ApiResponse.ok(chatToolService.payment(userId, orderId));
    }

    @GetMapping("/coupons")
    public ApiResponse<List<MyCouponResponse>> coupons(@PathVariable Long userId) {
        return ApiResponse.ok(chatToolService.coupons(userId));
    }

    @GetMapping("/notification-settings")
    public ApiResponse<NotificationSettingResponse> notificationSettings(@PathVariable Long userId) {
        return ApiResponse.ok(chatToolService.notificationSettings(userId));
    }
}
