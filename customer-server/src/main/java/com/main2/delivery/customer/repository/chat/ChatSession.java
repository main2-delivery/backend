package com.main2.delivery.customer.repository.chat;

import java.util.ArrayList;
import java.util.List;

import com.main2.delivery.customer.dto.chat.ChatMessageDto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// 한 사람의 상담 한 건 (Redis 에 JSON 으로 저장)
@Getter
@Setter
@NoArgsConstructor
public class ChatSession {
    private List<ChatMessageDto> messages = new ArrayList<>();
    private boolean started;      // 버튼·질문을 한 번이라도 했는지
    private boolean ended;        // 끝났는지
    private boolean warned;       // 종료 예고를 이미 했는지
    private long lastActivity;    // 마지막으로 대화가 오간 시각 (밀리초)
    private long endedAt;         // 끝난 시각 (밀리초, 안 끝났으면 0)

    public void add(ChatMessageDto message) {
        messages.add(message);
    }
}
