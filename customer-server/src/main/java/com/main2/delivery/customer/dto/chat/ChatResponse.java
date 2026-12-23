package com.main2.delivery.customer.dto.chat;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// ml-python 응답이자 앱에 돌려주는 응답 (topScore 같은 측정용 값은 무시)
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChatResponse(
        String answer,          // 챗봇 답
        List<String> sources,   // 근거 (정책 이름, "내 주문 정보")
        boolean outOfScope,     // 범위 밖이라 거절했는지
        ChatAction action) {    // 에이전트가 제안한 확인 버튼 (없으면 null). 그대로 믿지 않고 ChatActionService 가 다시 검사

    // ml-python 이 꺼져 있을 때 앱에 보여 줄 답 (앱이 에러 화면으로 가지 않게)
    public static ChatResponse unavailable() {
        return new ChatResponse("지금은 상담을 이용할 수 없어요. 잠시 후 다시 시도해 주세요.", List.of(), false, null);
    }
}
