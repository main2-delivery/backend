package com.main2.delivery.customer.controller.voice;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.voice.VoiceParseRequest;
import com.main2.delivery.customer.dto.voice.VoiceParseResponse;
import com.main2.delivery.customer.service.voice.VoiceOrderService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/customer/voice-orders")
@RequiredArgsConstructor
public class VoiceOrderController {

    private final VoiceOrderService voiceOrderService;

    // 말한 문장 → 장바구니 초안 (담기·결제는 앱이 사용자 확인 후 기존 API 로)
    @PostMapping("/parse")
    public ApiResponse<VoiceParseResponse> parse(
            @AuthenticationPrincipal LoginUser loginUser,
            @Valid @RequestBody VoiceParseRequest req) {
        return ApiResponse.ok(voiceOrderService.parse(loginUser.id(), req));
    }
}