package com.main2.delivery.customer.dto.chat;

import java.time.LocalDateTime;
import java.util.List;

// 상담 에이전트 도구 "내 주문 목록" 한 건 (ml-python 이 /internal/chat 으로 받아 감)
// 주소·전화번호·결제 수단은 안 보냄
public record AgentOrder(
        Long orderId,
        String storeName,
        String menuSummary,               // "아메리카노 외 2개" (주문 내역 화면과 같은 표시)
        List<String> menus,               // 주문한 메뉴 이름 전부 ("라떼 주문 취소해줘"를 알아듣게)
        String status,                    // PENDING ~ DELIVERED, REJECTED, CANCELED
        LocalDateTime orderedAt,          // 주문 시각
        LocalDateTime estimatedReadyAt,   // 조리 완료 예정 시각 (접수 전이면 null)
        Integer remainingMinutes,         // 배달 중일 때 도착까지 남은 분 (로봇 위치가 없으면 null)
        int totalPrice,                   // 결제 금액
        boolean cancelable) {             // 지금 취소할 수 있는지 (접수 대기 PENDING 만)
}
