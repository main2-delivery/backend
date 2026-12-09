package com.main2.delivery.customer.service.coupon;

import java.time.LocalDateTime;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.CouponEventEntity;
import com.main2.delivery.core.entity.UserCouponEntity;
import com.main2.delivery.customer.dto.coupon.CouponIssueResponse;
import com.main2.delivery.customer.exception.CouponErrorCode;
import com.main2.delivery.customer.repository.coupon.CouponStockRedisRepository;

import lombok.RequiredArgsConstructor;

// 선착순 쿠폰 발급. 트랜젝션 없음: Redis Lua로 먼저 거르고 -> 통과한 요청만 DB에 저장
@Service 
@RequiredArgsConstructor 
public class CouponIssueService {
    private final CouponEventCache couponEventCache;
    private final CouponStockRedisRepository stockRepository;
    private final CouponIssuer couponIssuer;

    public CouponIssueResponse issue(Long userId, Long eventId){
        LocalDateTime now = LocalDateTime.now();

        // 1) 이벤트·기간 확인 (10초 캐시)
        CouponEventEntity event = couponEventCache.get(eventId);
        if (!event.isOpen(now)) {
            throw new BusinessException(CouponErrorCode.COUPON_EVENT_CLOSED);
        }

        // 2) Redis Lua: 중복-소진은 여기서 끝 (DB까지 안 감)
        long result = stockRepository.tryIssue(eventId, userId);
        if(result == CouponStockRedisRepository.ALREADY_ISSUED){
            throw new BusinessException(CouponErrorCode.COUPON_ALREADY_ISSUED);
        }
        if(result == CouponStockRedisRepository.SOLD_OUT){
            throw new BusinessException(CouponErrorCode.COUPON_SOLD_OUT);
        }
        if(result == CouponStockRedisRepository.NOT_READY){
            throw new BusinessException(CouponErrorCode.COUPON_EVENT_NOT_FOUND);
        }

        // 3) DB 저장. 실패하면 Redis를 되돌려 수량이 새지 않게 함 (보상)
        try{
            UserCouponEntity coupon = couponIssuer.save(event, userId, now);
            return new CouponIssueResponse(coupon);
        }catch(DataIntegrityViolationException e){
            stockRepository.rollback(eventId, userId);
            throw new BusinessException(CouponErrorCode.COUPON_ALREADY_ISSUED);
        }catch(RuntimeException e){
            stockRepository.rollback(eventId, userId);
            throw e;
        }
    }
}
