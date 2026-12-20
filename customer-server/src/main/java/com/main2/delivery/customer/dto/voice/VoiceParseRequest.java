package com.main2.delivery.customer.dto.voice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 앱이 보내는 음성 주문 문장 (STT 결과). 가게 화면에서 말했으면 storeId 도
public record VoiceParseRequest(
        @NotBlank @Size(max = 200) String text,
        Long storeId) {
}