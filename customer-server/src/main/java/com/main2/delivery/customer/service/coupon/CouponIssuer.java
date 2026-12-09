package com.main2.delivery.customer.service.coupon;

import java.time.LocalDateTime;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.CouponEventEntity;
import com.main2.delivery.core.entity.UserCouponEntity;
import com.main2.delivery.customer.exception.CouponErrorCode;
import com.main2.delivery.customer.repository.coupon.CouponEventRepository;
import com.main2.delivery.customer.repository.coupon.UserCouponRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

import lombok.RequiredArgsConstructor;

// 쿠폰 발급 DB 저장(트랜젝션 단위) 실패하면 롤백, 바깥(CouponIssueService)이 Redis 되돌림
@Component 
@RequiredArgsConstructor 
public class CouponIssuer {
    private final CouponEventRepository couponEventRepository;
    private final UserCouponRepository userCouponRepository;
    private final UserRepository userRepository;

    @Transactional 
    public UserCouponEntity save(CouponEventEntity event, Long userId, LocalDateTime now){
        // DB 발급 수 +1 (한도 초과면 0건 -> 롤백)
        if(couponEventRepository.increaseIssued(event.getId()) == 0){
            throw new BusinessException(CouponErrorCode.COUPON_SOLD_OUT);
        }
        // UNIQUE(event_id, user_id) 위반이면 DataIntegrityViolationExceptioo -> 롤백
        return userCouponRepository.saveAndFlush(UserCouponEntity.issue(event, userRepository.getReferenceById(userId), now));
    }
}
