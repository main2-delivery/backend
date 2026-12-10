package com.main2.delivery.customer.service.coupon;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.CouponStatus;
import com.main2.delivery.customer.repository.coupon.UserCouponRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 주문이 끝나면(취소·거절·결제만료) 그 주문에 쓴 쿠폰을 되돌림 (DUDU-41)
// 호출한 쪽에 트랜잭션이 있으면 거기에 합류 → 주문 상태 변경과 같이 커밋/롤백
@Slf4j 
@Component 
@RequiredArgsConstructor 
public class CouponRestorer {
    private final UserCouponRepository userCouponRepository;

    @Transactional 
    public void restore(Long orderId){
        int restored = userCouponRepository.restoreByOrder(orderId, CouponStatus.ISSUED, CouponStatus.USED);
        if (restored > 0) {
            log.info("쿠폰 복구 orderId={}", orderId);
        }
    }
}
