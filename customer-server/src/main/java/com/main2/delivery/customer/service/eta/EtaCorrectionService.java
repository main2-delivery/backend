package com.main2.delivery.customer.service.eta;

import com.main2.delivery.customer.repository.tracking.RobotLocationCache;
import com.main2.delivery.customer.service.deliveryfee.DeliveryDemandReader;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.checkerframework.checker.units.qual.t;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.event.RobotLocation;
import com.main2.delivery.customer.repository.delivery.DeliveryRepository;
import com.main2.delivery.customer.repository.eta.EtaRedisRepository;
import com.main2.delivery.customer.repository.order.OrderRepository;

import lombok.extern.slf4j.Slf4j;

// 도착 예측 보정 (DUDU-41). 배달 서버는 직선거리 ÷ 속도로 예측 → 가게마다 실제와의 비율을 EWMA로 학습해 곱함
// 배달 서버 코드는 그대로, 고객 서버가 받은 위치의 남은 시간만 고쳐서 앱으로 보냄
@Slf4j 
@Service 
public class EtaCorrectionService {
    private final DeliveryDemandReader deliveryDemandReader;
    private final RobotLocationCache robotLocationCache;
    private final EtaRedisRepository etaRedisRepository;
    private final OrderRepository orderRepository;
    private final DeliveryRepository deliveryRepository;
    private final double alpha;

    // 주문 -> 가게 (1초마다 DB를 보지 않게). 배달 완료 때 지움
    private final Map<Long, Long> storeByOrder = new ConcurrentHashMap<>();

    public EtaCorrectionService(EtaRedisRepository etaRedisRepository, OrderRepository orderRepository, DeliveryRepository deliveryRepository, @Value("${ddip.eta.alpha:0.3}") double alpha, RobotLocationCache robotLocationCache, DeliveryDemandReader deliveryDemandReader){
        this.etaRedisRepository = etaRedisRepository;
        this.orderRepository = orderRepository;
        this.deliveryRepository = deliveryRepository;
        this.alpha = alpha;
        this.robotLocationCache = robotLocationCache;
        this.deliveryDemandReader = deliveryDemandReader;
    }

    // [1] 위치가 올 때마다: 고객에게 출발한 첫 위치면 기준 예측 기록 -> 남은 시간 x 가게 보정값
    public RobotLocation apply(RobotLocation location){
        // 보정값은 가게→고객 구간으로만 학습하니, 그 구간에만 곱함 (가게로 가는 중이면 그대로)
        if(!RobotLocation.TO_CUSTOMER.equals(location.phase())){
            return location;
        }
        Long storeId = storeIdOf(location.orderId());
        if(storeId == null){
            return location;
        }
        etaRedisRepository.saveBaseIfAbsent(location.orderId(), location.remainingSeconds());
        double factor = etaRedisRepository.factor(storeId);
        return new RobotLocation(
                location.orderId(),
                location.robotId(),
                location.robotName(),
                location.lat(),
                location.lng(),
                location.phase(),
                Math.round(location.remainingSeconds() * factor),
                location.measuredAt());
    }

    // [2] 배달 완료: 실제 걸린 시간 / 기준 예측 -> EWMA로 가게 보정값 갱신
    public void onDelivered(Long orderId){
        Long storeId = storeIdOf(orderId);
        storeByOrder.remove(orderId);
        Long predicted = etaRedisRepository.takeBase(orderId);
        if(storeId == null || predicted == null || predicted <= 0){
            return; // 위치를 한 번도 못 받은 배달 (서버 재시작 등) -> 학습 안 함
        }
        DeliveryEntity delivery = deliveryRepository.findByOrderId(orderId).orElse(null);
        if(delivery == null || delivery.getStartedAt() == null || delivery.getCompletedAt() == null){
            return;
        }
        long actual = Duration.between(delivery.getStartedAt(), delivery.getCompletedAt()).getSeconds();
        if(actual <= 0){
            return;
        }
        double observed = (double) actual / predicted;
        double previous = etaRedisRepository.factor(storeId);
        double next = EtaEwma.next(previous, observed, alpha);
        long count = etaRedisRepository.saveFactor(storeId, next);
        log.info("도착 예측 보정 storeId={} 예측 {}초 실제 {}초 관측 {} -> 보정값 {} -> {} ({}건째)", 
            storeId,predicted,actual,String.format("%.2f", observed),String.format("%.3f", previous), String.format("%.3f", next), count);
    }

    // 끝난 주문(완료·취소·거절)은 가게 캐시에서 지움
    public void forget(Long orderId){
        storeByOrder.remove(orderId);
    }

    private Long storeIdOf(Long orderId){
        return storeByOrder.computeIfAbsent(orderId, id -> orderRepository.findStoreIdById(id).orElse(null));
    }
}
