package com.main2.delivery.customer.dto.chat;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// 자주 묻는 질문 하나 (ml-python 정책 문서 조각 하나 = FAQ 하나, 챗봇과 같은 문서)
@JsonIgnoreProperties(ignoreUnknown = true)
public record FaqItem(
        String id,          // 정책 조각 번호 (예: 02_coupon#2)
        String category,    // 분류 (예: 쿠폰)
        String question,    // 질문
        String answer) {    // 답
}
