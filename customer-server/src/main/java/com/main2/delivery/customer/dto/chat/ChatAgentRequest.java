package com.main2.delivery.customer.dto.chat;

import java.time.LocalDateTime;
import java.util.List;

// 고객 서버 → ml-python 으로 보내는 상담 요청
// 진행 중인 내 주문을 같이 보냄 (주소·전화번호·결제 정보는 안 보냄)
public record ChatAgentRequest(
        Long userId,
        String message,
        List<Order> orders) {

    public record Order(
            Long orderId,
            String storeName,
            String status,                    // PENDING / ACCEPTED / COOKING / COOKED / DELIVERING
            LocalDateTime orderedAt,          // 주문 시각
            LocalDateTime estimatedReadyAt,   // 조리 완료 예정 시각 (접수 전이면 null)
            Integer remainingMinutes) {       // 배달 중일 때 도착까지 남은 분 (로봇 위치가 없으면 null)
    }
}
