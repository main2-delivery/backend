package com.main2.delivery.customer.controller.chat;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.chat.ChatRequest;
import com.main2.delivery.customer.dto.chat.ChatSessionResponse;
import com.main2.delivery.customer.dto.chat.FaqItem;
import com.main2.delivery.customer.service.chat.ChatService;
import com.main2.delivery.customer.service.chat.ChatSessionService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// 채팅 상담 (고객센터). 앱은 여기만 부르고 ml-python 은 직접 못 부름
// 모든 응답은 상담 화면 전체(말풍선 목록 + 상태) → 앱은 받은 그대로 그림
@RestController
@RequestMapping("/api/customer/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;
    private final ChatSessionService chatSessionService;

    // 지금 상담 (없거나 끝난 지 30분 지났으면 새 상담)
    @GetMapping("/session")
    public ApiResponse<ChatSessionResponse> session(@AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(chatSessionService.get(loginUser.id()));
    }

    // 질문 보내기
    @PostMapping
    public ApiResponse<ChatSessionResponse> ask(
            @AuthenticationPrincipal LoginUser loginUser,
            @Valid @RequestBody ChatRequest req) {
        return ApiResponse.ok(chatSessionService.ask(loginUser.id(), req));
    }

    // 확인 버튼 누르기 (주문 취소·알림 설정). index = 상담 화면 말풍선 번호
    @PostMapping("/actions/{index}")
    public ApiResponse<ChatSessionResponse> act(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable int index) {
        return ApiResponse.ok(chatSessionService.act(loginUser.id(), index));
    }

    // [일반 문의] 버튼
    @PostMapping("/general")
    public ApiResponse<ChatSessionResponse> general(@AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(chatSessionService.general(loginUser.id()));
    }

    // [상담종료] 버튼
    @PostMapping("/end")
    public ApiResponse<ChatSessionResponse> end(@AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(chatSessionService.end(loginUser.id()));
    }

    // [새 상담 시작] 버튼
    @PostMapping("/new")
    public ApiResponse<ChatSessionResponse> restart(@AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(chatSessionService.restart(loginUser.id()));
    }

    // 자주 묻는 질문 (고객센터 화면)
    @GetMapping("/faq")
    public ApiResponse<List<FaqItem>> faq() {
        return ApiResponse.ok(chatService.faq());
    }
}
