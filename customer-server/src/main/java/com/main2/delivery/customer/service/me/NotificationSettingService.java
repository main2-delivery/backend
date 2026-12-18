package com.main2.delivery.customer.service.me;

import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.dto.me.NotificationSettingRequest;
import com.main2.delivery.customer.dto.me.NotificationSettingResponse;
import com.main2.delivery.customer.exception.MyPageErrorCode;
import com.main2.delivery.customer.repository.user.UserRepository;

import lombok.RequiredArgsConstructor;

// 알림 수신 설정 조회/변경 (발송 규칙은 지환 쪽)
@Service
@RequiredArgsConstructor
public class NotificationSettingService {
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");    // 동의 시각은 한국 시간으로 기록

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public NotificationSettingResponse get(Long userId){
        return new NotificationSettingResponse(find(userId));
    }

    @Transactional
    public NotificationSettingResponse update(Long userId, NotificationSettingRequest req){
        UserEntity user = find(userId);
        LocalDateTime now = LocalDateTime.now(SEOUL).withNano(0);   // DB(DATETIME)가 초 단위라 맞춰 둠

        user.changeServicePush(req.getOrderPush(), req.getReviewPush());

        // 혜택 먼저 처리 (같이 보내면 "혜택 동의 + 야간 동의"가 한 번에 되게)
        if(req.getMarketingPush() != null){
            user.changeMarketingPush(req.getMarketingPush(), now);
        }
        if(req.getNightPush() != null){
            if(req.getNightPush() && !user.isMarketingPush()){
                throw new BusinessException(MyPageErrorCode.NIGHT_PUSH_REQUIRES_MARKETING);
            }
            user.changeNightPush(req.getNightPush(), now);
        }
        return new NotificationSettingResponse(user);   // 변경 감지로 커밋 때 update
    }

    private UserEntity find(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(MyPageErrorCode.USER_NOT_FOUND));
    }
}
