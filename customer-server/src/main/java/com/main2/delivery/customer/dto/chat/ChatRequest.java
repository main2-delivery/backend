package com.main2.delivery.customer.dto.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 앱이 보내는 상담 질문
// message = 말풍선에 보일 말, question = 챗봇에 보낼 질문 (없으면 message 그대로)
// 예) [주문 건에 대한 문의] 버튼: message "주문 건에 대한 문의", question "진행 중인 내 주문 상태 알려줘"
public record ChatRequest(
        @NotBlank @Size(max = 300) String message,
        @Size(max = 300) String question) {

    public String questionOrMessage() {
        return question == null || question.isBlank() ? message : question;
    }
}
