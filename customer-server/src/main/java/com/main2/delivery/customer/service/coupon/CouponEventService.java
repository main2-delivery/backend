package com.main2.delivery.customer.service.coupon;

import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.entity.CouponEventEntity;
import com.main2.delivery.customer.dto.coupon.CouponEventCreateRequest;
import com.main2.delivery.customer.exception.CouponErrorCode;
import com.main2.delivery.customer.repository.coupon.CouponEventRepository;
import com.main2.delivery.customer.repository.coupon.CouponStockRedisRepository;
import com.main2.delivery.customer.repository.coupon.UserCouponRepository;

import lombok.RequiredArgsConstructor;

// 쿠폰 이벤트 등록-Redis 동기화. Redis와 DB가 어긋나면 DB 기준으로 다시 맞춤
@Service 
@RequiredArgsConstructor 
public class CouponEventService {
    private final CouponEventRepository couponEventRepository;
    private final UserCouponRepository userCouponRepository;
    private final CouponStockRedisRepository stockRepository;

    public Long create(CouponEventCreateRequest req){
        if(req.getName() == null || req.getName().isBlank() || req.getDiscountAmount() <= 0
                || req.getTotalQuantity() <= 0 || req.getValidDays() <= 0
                || req.getStartsAt() == null || req.getEndsAt() == null
                || !req.getStartsAt().isBefore(req.getEndsAt())){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT,"이름, 할인액-수량-사용일수(1 이상), 시작 < 끝 시각은 필수");            
        }
        CouponEventEntity event = couponEventRepository.save(CouponEventEntity.builder()
                    .name(req.getName().trim())
                    .discountAmount(req.getDiscountAmount())
                    .minOrderAmount(Math.max(0, req.getMinOrderAmount()))
                    .totalQuantity(req.getTotalQuantity())
                    .validDays(req.getValidDays())
                    .startsAt(req.getStartsAt())
                    .endsAt(req.getEndsAt())
                    .build());
        stockRepository.reset(event.getId(), event.getTotalQuantity(), java.util.List.of());
        return event.getId();
    }

    // DB 기준으로 Redis 재고-받은 사람을 다시 세팅 (재고 = 총 수량 - DB 발급 수)
    public int sync(Long eventId){
        CouponEventEntity event = couponEventRepository.findById(eventId).orElseThrow(()-> new BusinessException(CouponErrorCode.COUPON_EVENT_NOT_FOUND));
        int issued = (int) userCouponRepository.countByEventId(eventId);
        int remaining = Math.max(0, event.getTotalQuantity() - issued);
        stockRepository.reset(eventId, remaining, userCouponRepository.findUserIdsByEventId(eventId));
        return remaining;
    }
}
