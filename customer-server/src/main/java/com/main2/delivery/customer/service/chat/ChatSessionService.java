package com.main2.delivery.customer.service.chat;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.main2.delivery.core.entity.NotificationType;
import com.main2.delivery.customer.dto.chat.ChatAction;
import com.main2.delivery.customer.dto.chat.ChatMessageDto;
import com.main2.delivery.customer.dto.chat.ChatRequest;
import com.main2.delivery.customer.dto.chat.ChatResponse;
import com.main2.delivery.customer.dto.chat.ChatSessionResponse;
import com.main2.delivery.customer.repository.chat.ChatSession;
import com.main2.delivery.customer.repository.chat.ChatSessionRedisRepository;
import com.main2.delivery.customer.service.notification.PushService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 채팅 상담 한 건을 서버(Redis)에 보관 → 앱을 껐다 켜도, 푸시를 눌러 들어와도 이어짐
// 시간 규칙
//   마지막 대화 후 8분 무응답 → 종료 예고 말풍선 + 푸시 (CHAT)
//   10분 무응답 → 상담 종료 말풍선
//   종료 후 30분 안에 들어오면 → 종료된 대화 그대로 + [새 상담 시작]
//   종료 후 30분이 지나면 → 대화를 버리고 처음 인사부터 새로
// 스케줄러(ChatIdleScheduler)가 10초마다 확인하고, 앱이 들어올 때도 한 번 더 확인 (스케줄러를 놓쳐도 맞게)
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatSessionService {
    private static final String GREETING = "안녕하세요, 띱 상담센터입니다. 무엇을 도와드릴까요?";
    private static final String AI_NOTICE = "더 빠르고 편리한 상담을 위해 일부 문의는 AI가 안내해 드려요. 주문 취소 같은 처리는 확인 버튼을 누르셔야 진행돼요.";
    private static final String GENERAL_BUTTON = "일반 문의";
    private static final String GENERAL_REPLY = "어떤 문의가 있으신가요?";
    private static final String IDLE_END = "문의가 없어 상담을 종료했어요. 더 궁금한 점이 있으면 새 상담을 시작해 주세요.";
    private static final String USER_END = "상담이 종료되었어요. 이용해 주셔서 감사합니다.";
    private static final String PUSH_TITLE = "띱 상담센터";

    private final ChatSessionRedisRepository repository;
    private final ChatService chatService;
    private final ChatActionService chatActionService;
    private final PushService pushService;

    // 시간 기준 (초). 테스트할 때 application.yml 로 짧게 바꿀 수 있게
    @Value("${ddip.chat.warn-seconds:480}")
    private long warnSeconds;          // 8분
    @Value("${ddip.chat.end-seconds:600}")
    private long endSeconds;           // 10분
    @Value("${ddip.chat.keep-ended-seconds:1800}")
    private long keepEndedSeconds;     // 30분

    // [1] 화면에 들어올 때 / 앱이 30초마다 새로고침할 때
    public ChatSessionResponse get(Long userId) {
        return toResponse(load(userId, now()));
    }

    // [2] 질문 보내기 → 챗봇 답까지 붙여서 돌려줌
    public ChatSessionResponse ask(Long userId, ChatRequest req) {
        long now = now();
        ChatSession session = load(userId, now);
        if (session.isEnded()) {
            return toResponse(session);   // 끝난 상담에는 못 보냄 (앱은 [새 상담 시작])
        }
        session.setStarted(true);
        session.add(ChatMessageDto.mine(req.message(), now));
        touch(userId, session, now);   // 챗봇이 답하는 2~3초 사이에 스케줄러가 끝내 버리지 않게 먼저 저장

        ChatResponse reply = chatService.askAgent(userId, req.questionOrMessage());

        // 기다리는 사이 바뀌었을 수 있으니 다시 읽어서 답만 붙임
        long answeredAt = now();
        ChatSession latest = repository.find(userId);
        if (latest == null) {
            latest = session;
        }
        List<String> sources = reply.sources() == null ? List.of() : reply.sources();
        ChatAction action = chatActionService.validate(userId, reply.action());   // 에이전트 버튼을 그대로 믿지 않고 다시 검사
        latest.add(new ChatMessageDto(reply.answer(), false, sources, answeredAt, action));
        if (!latest.isEnded()) {
            touch(userId, latest, answeredAt);
        } else {
            repository.save(userId, latest);
        }
        return toResponse(latest);
    }

    // [2-1] 확인 버튼 누르기 (index = 말풍선 번호). 한 번 더 검사하고 기존 서비스로 실행 → 결과 말풍선
    public ChatSessionResponse act(Long userId, int index) {
        long now = now();
        ChatSession session = load(userId, now);
        List<ChatMessageDto> messages = session.getMessages();
        if (session.isEnded() || index < 0 || index >= messages.size()) {
            return toResponse(session);
        }
        ChatMessageDto message = messages.get(index);
        ChatAction action = message.action();
        if (action == null || action.alreadyDone()) {
            return toResponse(session);   // 버튼이 없거나 이미 누름 → 두 번 실행 안 함
        }
        messages.set(index, message.withAction(action.markDone()));   // 먼저 "처리됨"으로 저장 (연타 방지)
        session.add(ChatMessageDto.mine(action.label(), now));
        touch(userId, session, now);

        String result = chatActionService.execute(userId, action);
        session.add(ChatMessageDto.center(result, now()));
        touch(userId, session, now());
        return toResponse(session);
    }

    // [3] [일반 문의] 버튼: 챗봇을 부르지 않고 바로 되물음
    public ChatSessionResponse general(Long userId) {
        long now = now();
        ChatSession session = load(userId, now);
        if (!session.isEnded()) {
            session.setStarted(true);
            session.add(ChatMessageDto.mine(GENERAL_BUTTON, now));
            session.add(ChatMessageDto.center(GENERAL_REPLY, now));
            touch(userId, session, now);
        }
        return toResponse(session);
    }

    // [4] [상담종료] 버튼
    public ChatSessionResponse end(Long userId) {
        long now = now();
        ChatSession session = load(userId, now);
        if (!session.isEnded()) {
            close(session, now, USER_END);
            repository.save(userId, session);
            repository.removeActive(userId);
        }
        return toResponse(session);
    }

    // [5] [새 상담 시작]
    public ChatSessionResponse restart(Long userId) {
        repository.removeActive(userId);
        return toResponse(fresh(userId, now()));
    }

    // [6] 스케줄러: 한동안 말이 없는 상담만 골라서 예고·종료
    public void checkIdleSessions() {
        long now = now();
        for (Long userId : repository.findIdleUserIds(now - warnSeconds * 1000)) {
            try {
                ChatSession session = repository.find(userId);
                if (session == null || !session.isStarted() || session.isEnded()) {
                    repository.removeActive(userId);   // 이미 끝났거나 사라진 상담은 목록에서 뺌
                    continue;
                }
                if (applyIdle(userId, session, now, true)) {
                    repository.save(userId, session);
                }
            } catch (RuntimeException e) {
                log.warn("채팅 무응답 확인 실패 userId={} : {}", userId, e.getMessage());
            }
        }
    }

    // 불러오기 + 시간 규칙 적용
    private ChatSession load(Long userId, long now) {
        ChatSession session = repository.find(userId);
        if (session == null) {
            return fresh(userId, now);
        }
        // 아무것도 안 하고 나갔다가 한참 뒤에 왔으면 인사부터 새로
        if (!session.isStarted() && now - session.getLastActivity() >= endSeconds * 1000) {
            return fresh(userId, now);
        }
        if (applyIdle(userId, session, now, false)) {
            repository.save(userId, session);
        }
        // 끝난 지 30분이 지났으면 깔끔하게 새로
        if (session.isEnded() && now - session.getEndedAt() >= keepEndedSeconds * 1000) {
            return fresh(userId, now);
        }
        return session;
    }

    // 무응답 시간에 맞춰 예고·종료 말풍선을 붙임 (그 시각으로). 바뀌었으면 true
    // push = true 는 스케줄러에서만 (들어와서 보고 있는 사람에게는 푸시를 안 보냄)
    private boolean applyIdle(Long userId, ChatSession session, long now, boolean push) {
        if (!session.isStarted() || session.isEnded()) {
            return false;
        }
        long idle = now - session.getLastActivity();
        boolean changed = false;
        if (idle >= warnSeconds * 1000 && !session.isWarned()) {
            session.setWarned(true);
            session.add(ChatMessageDto.center(warnText(), session.getLastActivity() + warnSeconds * 1000));
            changed = true;
            if (push && idle < endSeconds * 1000) {
                pushService.send(NotificationType.CHAT, 0L, List.of(userId), PUSH_TITLE, warnText());
            }
        }
        if (idle >= endSeconds * 1000) {
            close(session, session.getLastActivity() + endSeconds * 1000, IDLE_END);
            repository.removeActive(userId);
            changed = true;
        }
        return changed;
    }

    // "2분 동안 문의가 없으면 …" (테스트로 초 단위면 "20초")
    private String warnText() {
        long left = endSeconds - warnSeconds;
        String time = left >= 60 ? (left / 60) + "분" : left + "초";
        return time + " 동안 문의가 없으면 상담이 자동으로 종료돼요.";
    }

    private void close(ChatSession session, long at, String text) {
        session.add(ChatMessageDto.center(text, at));
        session.setEnded(true);
        session.setEndedAt(at);
    }

    // 대화가 오갔음 → 마지막 시각 갱신 + 예고 초기화 + 저장 + 진행 중 목록 갱신
    private void touch(Long userId, ChatSession session, long now) {
        session.setLastActivity(now);
        session.setWarned(false);
        repository.save(userId, session);
        repository.markActive(userId, now);
    }

    // 새 상담 (인사 두 줄)
    private ChatSession fresh(Long userId, long now) {
        ChatSession session = new ChatSession();
        session.add(ChatMessageDto.center(GREETING, now));
        session.add(ChatMessageDto.center(AI_NOTICE, now));
        session.setLastActivity(now);
        repository.save(userId, session);
        return session;
    }

    private ChatSessionResponse toResponse(ChatSession session) {
        return new ChatSessionResponse(List.copyOf(session.getMessages()), session.isStarted(), session.isEnded());
    }

    private long now() {
        return System.currentTimeMillis();
    }
}
