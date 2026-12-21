package com.main2.delivery.customer.controller.payment;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.log.ActivityType;
import com.main2.delivery.common.log.UserActivity;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.payment.PaymentConfirmRequest;
import com.main2.delivery.customer.dto.payment.PaymentConfirmResponse;
import com.main2.delivery.customer.service.payment.PaymentService;

import lombok.RequiredArgsConstructor;

@RestController 
@RequestMapping ("/api/customer/payments")
@RequiredArgsConstructor 
public class PaymentController {
    private final PaymentService paymenyService;

    // [1] 결제 승인 (토스 결제창 successUrl에서 받은 paymentKey-orderId-amount)
    @UserActivity(type = ActivityType.NONE, failType = ActivityType.PAYMENT_FAIL)
    @PostMapping ("/confirm")
    public ApiResponse<PaymentConfirmResponse> confirm(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody PaymentConfirmRequest req){
        return ApiResponse.ok(paymenyService.confirm(loginUser.id(), req));
    }
}
