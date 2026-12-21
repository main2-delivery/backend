package com.main2.delivery.customer.controller.internal;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.customer.dto.voice.VoiceAgentRequest;
import com.main2.delivery.customer.dto.voice.VoiceNearbyStore;
import com.main2.delivery.customer.service.voice.VoiceOrderService;

import lombok.RequiredArgsConstructor;

// ml-python → 고객 서버 (X-Internal-Api-Key). 에이전트가 고른 가게의 메뉴판
@RestController
@RequestMapping("/internal/voice")
@RequiredArgsConstructor
public class InternalVoiceController {

    private final VoiceOrderService voiceOrderService;

    @GetMapping("/stores/{storeId}/menus")
    public ApiResponse<List<VoiceAgentRequest.Menu>> menus(@PathVariable Long storeId) {
        return ApiResponse.ok(voiceOrderService.menusForAgent(storeId));
    }

    // 에이전트 도구 search_nearby: 이 고객 주소로 배달 가능한 가게 전체에서 가게·메뉴 이름으로 찾기
    @GetMapping("/search")
    public ApiResponse<List<VoiceNearbyStore>> search(@RequestParam Long userId, @RequestParam String q) {
        return ApiResponse.ok(voiceOrderService.searchForAgent(userId, q));
    }
}