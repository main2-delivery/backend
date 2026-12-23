package com.main2.delivery.customer.dto.chat;

import java.util.List;

// 앱에 돌려주는 상담 화면 전체 (앱은 받은 그대로 그림)
public record ChatSessionResponse(
        List<ChatMessageDto> messages,
        boolean started,   // 버튼을 누르거나 질문을 보냈는지 (처음 버튼 두 개 숨김)
        boolean ended) {   // 상담이 끝났는지 (입력 막고 [새 상담 시작])
}
