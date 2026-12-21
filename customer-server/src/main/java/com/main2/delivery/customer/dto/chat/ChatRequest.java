package com.main2.delivery.customer.dto.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 앱이 보내는 상담 질문 {"message": "내 주문 언제 와?"}
public record ChatRequest(
        @NotBlank @Size(max = 300) String message) {
}
