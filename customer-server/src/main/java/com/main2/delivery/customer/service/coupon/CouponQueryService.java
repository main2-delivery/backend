package com.main2.delivery.customer.service.coupon;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.customer.dto.coupon.CouponEventResponse;
import com.main2.delivery.customer.dto.coupon.MyCouponResponse;
import com.main2.delivery.customer.repository.coupon.CouponEventRepository;
import com.main2.delivery.customer.repository.coupon.CouponStockRedisRepository;
import com.main2.delivery.customer.repository.coupon.UserCouponRepository;

import lombok.RequiredArgsConstructor;

// 쿠폰함-진행 중 이벤트 조회
@Service 
@RequiredArgsConstructor 
@Transactional (readOnly = true)
public class CouponQueryService {
    private final UserCouponRepository userCouponRepository;
    private final CouponEventRepository couponEventRepository;
    private final CouponStockRedisRepository stockRepository;

    // 내 쿠폰함: 쓸 수 있는 것 먼저, 그 안에서는 만료 임박 순
    public List<MyCouponResponse> myCoupons(Long userId){
        LocalDateTime now = LocalDateTime.now();
        return userCouponRepository.findAllMine(userId).stream()
                .map(c -> new MyCouponResponse(c, now))
                .sorted(Comparator.comparing(MyCouponResponse::isUsable).reversed())
                .toList();
    }

    // 진행 중 이벤트 + 내가 받았는지 (Redis 키가 없으면 DB 카운터로)
    public List<CouponEventResponse> openEvents(Long userId){
        return couponEventRepository.findOpen(LocalDateTime.now()).stream()
                .map(e -> {
                    Integer remaining = stockRepository.remaining(e.getId());
                    int left = remaining != null ? remaining : Math.max(0, e.getTotalQuantity() - e.getIssuedCount());
                    return new CouponEventResponse(e, left, stockRepository.hasIssued(e.getId(), userId));
                })
                .toList();
    }
}
