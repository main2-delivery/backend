package com.main2.delivery.customer.dto.chat;

import java.util.List;

// 상담 말풍선 하나 (Redis 저장 + 앱 응답에 같이 씀)
// time 은 1970년부터 지난 밀리초 → 서버 시간대(EC2 UTC)와 상관없이 앱이 자기 시간대로 보여 줌
public record ChatMessageDto(
        String text,
        boolean mine,           // true = 고객이 보낸 말, false = 상담센터
        List<String> sources,   // 상담센터 답의 관련 안내
        long time,
        ChatAction action) {    // 확인 버튼 (없으면 null). 예전에 저장된 말풍선은 이 값이 없어서 null

    public static ChatMessageDto mine(String text, long time) {
        return new ChatMessageDto(text, true, List.of(), time, null);
    }

    public static ChatMessageDto center(String text, long time) {
        return new ChatMessageDto(text, false, List.of(), time, null);
    }

    // 버튼을 눌러 처리했으면 같은 말풍선을 "처리됨" 버튼으로 바꿔 끼움
    public ChatMessageDto withAction(ChatAction newAction) {
        return new ChatMessageDto(text, mine, sources, time, newAction);
    }
}
