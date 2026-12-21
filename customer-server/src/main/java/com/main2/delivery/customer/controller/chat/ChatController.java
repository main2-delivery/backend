package com.main2.delivery.customer.controller.chat;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.chat.ChatRequest;
import com.main2.delivery.customer.dto.chat.ChatResponse;
import com.main2.delivery.customer.service.chat.ChatService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// AI 상담 챗봇. 앱은 여기만 부르고 ml-python 은 직접 못 부름
@RestController
@RequestMapping("/api/customer/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @PostMapping
    public ApiResponse<ChatResponse> ask(
            @AuthenticationPrincipal LoginUser loginUser,
            @Valid @RequestBody ChatRequest req) {
        return ApiResponse.ok(chatService.ask(loginUser.id(), req));
    }
}
