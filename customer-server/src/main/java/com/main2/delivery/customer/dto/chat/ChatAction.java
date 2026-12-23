package com.main2.delivery.customer.dto.chat;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// 상담 말풍선에 붙는 확인 버튼 하나 (에이전트가 "제안"만 하고, 고객이 눌러야 서버가 실행)
// CANCEL_ORDER        : orderId 주문 취소
// UPDATE_NOTIFICATION : setting(orderPush / reviewPush / marketingPush / nightPush) 을 enabled 로
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChatAction(
        String type,
        String label,       // 버튼 글자 (서버가 다시 만듦, LLM 이 쓴 글자는 안 씀)
        Long orderId,
        String setting,
        Boolean enabled,
        Boolean done) {     // 이미 눌러서 처리했는지 (두 번 실행 방지, 앱은 버튼을 흐리게)
                            // Boolean 인 이유: ml-python 은 done 을 안 보냄 → Jackson 3 은 빠진 값을 boolean 에 못 넣어서 응답 전체가 실패함

    public static final String CANCEL_ORDER = "CANCEL_ORDER";
    public static final String UPDATE_NOTIFICATION = "UPDATE_NOTIFICATION";

    public boolean alreadyDone() {
        return Boolean.TRUE.equals(done);
    }

    public ChatAction markDone() {
        return new ChatAction(type, label, orderId, setting, enabled, Boolean.TRUE);
    }
}
