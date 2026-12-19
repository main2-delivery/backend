package com.main2.delivery.customer.service.coupon;

import org.springframework.stereotype.Service;
import java.time.LocalDateTime; 

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.CouponEventEntity;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.exception.CouponErrorCode;
import com.main2.delivery.customer.exception.MyPageErrorCode;
import com.main2.delivery.customer.repository.coupon.CouponEventRepository;
import com.main2.delivery.customer.repository.coupon.CouponNotifyRedisRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

import lombok.RequiredArgsConstructor;

// 선착순 쿠폰 오픈 알림 신청·취소 (시작 전 이벤트만, 혜택 알림 동의한 사람만)
@Service
@RequiredArgsConstructor
public class CouponNotifyService {
    private final CouponEventRepository couponEventRepository;
    private final CouponNotifyRedisRepository notifyRepository;
    private final UserRepository userRepository;

    public void subscribe(Long userId, Long eventId){
        CouponEventEntity event = couponEventRepository.findById(eventId).orElseThrow(()-> new BusinessException(CouponErrorCode.COUPON_EVENT_NOT_FOUND));
        if(!LocalDateTime.now().isBefore(event.getStartsAt())){
            throw new BusinessException(CouponErrorCode.COUPON_NOTIFY_NOT_AVAILABLE);
        }
        // 광고성 알림이라 혜택 수신 동의한 사람만 (앱은 이 코드를 받으면 동의 팝업 -> 다시 신청)
        UserEntity user = userRepository.findById(userId).orElseThrow(()-> new BusinessException(MyPageErrorCode.USER_NOT_FOUND));
        if(!user.isMarketingPush()){
            throw new BusinessException(CouponErrorCode.COUPON_NOTIFY_CONSENT_REQUIRED);
        }
        notifyRepository.subscribe(eventId, userId);
    }
    public void unsubscribe(Long userId, Long eventId){
        notifyRepository.unsubscribe(eventId, userId);  // 없으면 그냥 지나감
    }
}
