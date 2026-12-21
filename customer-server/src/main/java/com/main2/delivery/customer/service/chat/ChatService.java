package com.main2.delivery.customer.service.chat;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.event.RobotLocation;
import com.main2.delivery.customer.client.chat.ChatAgentClient;
import com.main2.delivery.customer.dto.chat.ChatAgentRequest;
import com.main2.delivery.customer.dto.chat.ChatResponse;
import com.main2.delivery.customer.dto.chat.FaqItem;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.tracking.RobotLocationCache;
import com.main2.delivery.customer.repository.tracking.TrackingRedisRepository;

import lombok.RequiredArgsConstructor;

// AI 상담 챗봇: 로그인한 사람의 진행 중 주문을 모아서 질문과 같이 ml-python 에 넘김
// @Transactional 을 안 건 이유: ml-python 응답을 최대 20초 기다리는 동안 DB 연결을 잡고 있지 않으려고
// (가게는 @EntityGraph 로 같이 가져와서 트랜잭션 밖에서도 가게 이름을 읽을 수 있음)
@Service
@RequiredArgsConstructor
public class ChatService {

    // 아직 끝나지 않은 주문 상태 (결제 대기·만료, 배달 완료, 거절, 취소는 제외)
    private static final Set<OrderStatus> ACTIVE = EnumSet.of(
            OrderStatus.PENDING, OrderStatus.ACCEPTED, OrderStatus.COOKING,
            OrderStatus.COOKED, OrderStatus.DELIVERING);

    private final OrderRepository orderRepository;
    private final TrackingRedisRepository trackingRedisRepository;
    private final RobotLocationCache robotLocationCache;
    private final ChatAgentClient chatAgentClient;

    // 질문 하나 → ml-python 답 (진행 중인 내 주문을 같이 보냄). 대화 보관은 ChatSessionService 가 함
    public ChatResponse askAgent(Long userId, String question) {
        List<ChatAgentRequest.Order> orders = orderRepository
                .findTop5ByUserIdAndStatusInOrderByIdDesc(userId, ACTIVE)
                .stream()
                .map(this::toChatOrder)
                .toList();
        return chatAgentClient.ask(new ChatAgentRequest(userId, question, orders));
    }

    // 자주 묻는 질문 목록 (챗봇과 같은 정책 문서)
    public List<FaqItem> faq() {
        return chatAgentClient.faq();
    }

    // 주문 하나 → 챗봇에 넘길 요약 (추적 화면과 같은 값: 조리 완료 예정 시각, 로봇 기준 남은 시간)
    private ChatAgentRequest.Order toChatOrder(OrderEntity order) {
        RobotLocation robot = robotLocationCache.find(order.getId());
        Integer remainingMinutes = robot == null ? null
                : (int) Math.ceil(robot.remainingSeconds() / 60.0);   // 초 → 분 (올림: 30초 남아도 1분)
        return new ChatAgentRequest.Order(
                order.getId(),
                order.getStore().getStoreName(),
                order.getStatus().name(),
                order.getCreatedAt(),
                trackingRedisRepository.findEstimatedReadyAt(order.getId()),
                remainingMinutes);
    }
}
