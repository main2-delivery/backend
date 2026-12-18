package com.main2.delivery.customer.service.coupon;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.customer.dto.coupon.CouponEventResponse;
import com.main2.delivery.customer.dto.coupon.MyCouponResponse;
import com.main2.delivery.customer.repository.coupon.CouponEventRepository;
import com.main2.delivery.customer.repository.coupon.CouponNotifyRedisRepository;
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
    private final CouponNotifyRedisRepository notifyRepository;

    // 내 쿠폰함: 쓸 수 있는 것 먼저, 그 안에서는 만료 임박 순
    public List<MyCouponResponse> myCoupons(Long userId){
        LocalDateTime now = LocalDateTime.now();
        return userCouponRepository.findAllMine(userId).stream()
                .map(c -> new MyCouponResponse(c, now))
                .sorted(Comparator.comparing(MyCouponResponse::isUsable).reversed())
                .toList();
    }

    // 진행 중 + 24시간 안에 시작하는 이벤트 + 내가 받았는지/알림 신청했는지
    public List<CouponEventResponse> openEvents(Long userId){
        LocalDateTime now = LocalDateTime.now();
        return couponEventRepository.findOpenOrUpcoming(now, now.plusHours(24)).stream()
                .map(e -> {
                    Integer remaining = stockRepository.remaining(e.getId());
                    int left = remaining != null ? remaining : Math.max(0, e.getTotalQuantity() - e.getIssuedCount());
                    boolean open = e.isOpen(now);
                    boolean notify = !open && notifyRepository.isSubscribed(e.getId(), userId);
                    return new CouponEventResponse(e, left, stockRepository.hasIssued(e.getId(), userId), open, notify);
                })
                .toList();
    }
}
