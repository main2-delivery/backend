package com.main2.delivery.customer.service.eta;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.EtaObservationEntity;
import com.main2.delivery.core.event.RobotLocation;
import com.main2.delivery.customer.repository.delivery.DeliveryRepository;
import com.main2.delivery.customer.repository.eta.EtaObservationRepository;
import com.main2.delivery.customer.repository.eta.EtaRedisRepository;
import com.main2.delivery.customer.repository.order.OrderRepository;

import lombok.extern.slf4j.Slf4j;

// 도착 예측 보정 (DUDU-41)
// 같은 배달에 예측 3가지(P1 직선·P2 경로·P3 경로+신호)를 동시에 계산하고, 방식마다 가게 보정값을 EWMA 로 따로 학습
// 앱에는 설정한 방식(ddip.eta.variant) 하나만 보냄. 나머지 둘은 뒤에서 비교용으로만 학습 (섀도 모드)
// 배달 서버 코드는 그대로 두고, 고객 서버가 받은 위치의 남은 시간만 고쳐서 앱으로 보냄
@Slf4j
@Service
public class EtaCorrectionService {

    private final EtaRedisRepository etaRedisRepository;
    private final EtaObservationRepository etaObservationRepository;
    private final OrderRepository orderRepository;
    private final DeliveryRepository deliveryRepository;
    private final double alpha;
    private final EtaVariant displayVariant;   // 앱에 보여 줄 방식
    private final double waitSeconds;          // 횡단보도 하나 평균 대기 (시연 배속 기준)
    private final int timeScale;

    // 주문 -> 가게 (1초마다 DB를 보지 않게). 배달 완료 때 지움
    private final Map<Long, Long> storeByOrder = new ConcurrentHashMap<>();

    public EtaCorrectionService(EtaRedisRepository etaRedisRepository,
            EtaObservationRepository etaObservationRepository,
            OrderRepository orderRepository,
            DeliveryRepository deliveryRepository,
            @Value("${ddip.eta.alpha:0.3}") double alpha,
            @Value("${ddip.eta.variant:P3_CROSSWALK}") EtaVariant displayVariant,
            @Value("${ddip.eta.crosswalk-wait-seconds:45}") double crosswalkWaitSeconds,
            @Value("${ddip.eta.time-scale:20}") int timeScale) {
        this.etaRedisRepository = etaRedisRepository;
        this.etaObservationRepository = etaObservationRepository;
        this.orderRepository = orderRepository;
        this.deliveryRepository = deliveryRepository;
        this.alpha = alpha;
        this.displayVariant = displayVariant;
        this.timeScale = timeScale;
        this.waitSeconds = crosswalkWaitSeconds / timeScale;   // 실제 45초 → 배속 20이면 2.25초
    }

    // [1] 위치가 올 때마다: 예측 3개 계산 → 출발 첫 위치면 기준으로 기록 → 앱에는 고른 방식 x 그 방식 보정값
    public RobotLocation apply(RobotLocation location) {
        // 보정값은 가게→고객 구간으로만 학습하니, 그 구간에만 적용 (가게로 가는 중이면 그대로)
        if (!RobotLocation.TO_CUSTOMER.equals(location.phase())) {
            return location;
        }
        Long storeId = storeIdOf(location.orderId());
        if (storeId == null) {
            return location;
        }

        Map<EtaVariant, Double> predictions = new EnumMap<>(EtaVariant.class);
        for (EtaVariant variant : EtaVariant.values()) {
            predictions.put(variant, EtaPredictor.predict(variant, location, waitSeconds));
        }
        etaRedisRepository.saveBaseIfAbsent(location.orderId(), predictions, location.remainingCrosswalks(), location.measuredAt());

        double predicted = predictions.get(displayVariant);
        if (predicted <= 0) {
            predicted = location.remainingSeconds();   // 거리 정보가 없는 위치(예전 배달 서버)면 배달 서버 값 그대로
        }
        double factor = etaRedisRepository.factor(displayVariant, storeId);
        return new RobotLocation(
                location.orderId(),
                location.robotId(),
                location.robotName(),
                location.lat(),
                location.lng(),
                location.phase(),
                Math.round(predicted * factor),
                location.routeRemainingMeters(),
                location.straightRemainingMeters(),
                location.remainingCrosswalks(),
                location.measuredAt());
    }

    // [2] 배달 완료: 방식마다 실제 ÷ 기준 예측 → EWMA 로 보정값 갱신 + 비교 기록 한 줄
    public void onDelivered(Long orderId, Instant completedAt) {
        Long storeId = storeIdOf(orderId);
        storeByOrder.remove(orderId);
        EtaRedisRepository.Base base = etaRedisRepository.takeBase(orderId);
        if (storeId == null || base == null) {
            return;
        }
        // 실제 시간 = 기준 예측을 찍은 순간 ~ 완료 이벤트 (둘 다 배달 서버 시각, ms)
        Instant start = base.startedAt();
        Instant end = completedAt;
        if (start == null || end == null) {   // 예전 기록이면 DB 시각으로 (초 단위)
            DeliveryEntity delivery = deliveryRepository.findByOrderId(orderId).orElse(null);
            if (delivery == null || delivery.getStartedAt() == null || delivery.getCompletedAt() == null) {
                return;
            }
            start = delivery.getStartedAt().atZone(ZoneId.systemDefault()).toInstant();
            end = delivery.getCompletedAt().atZone(ZoneId.systemDefault()).toInstant();
        }
        long actualMs = Duration.between(start, end).toMillis();
        if (actualMs <= 0) {
            return;
        }
        double actual = actualMs / 1000.0;

        Map<EtaVariant, Double> factorsBefore = new EnumMap<>(EtaVariant.class);
        for (EtaVariant variant : EtaVariant.values()) {
            double previous = etaRedisRepository.factor(variant, storeId);
            factorsBefore.put(variant, previous);
            Double predicted = base.predictions().get(variant);
            if (predicted == null || predicted <= 0) {
                continue;   // 이 방식은 기준 예측이 없음 (거리 정보 없던 배달)
            }
            double observed = actual / predicted;
            double next = EtaEwma.next(previous, observed, alpha);
            long count = etaRedisRepository.saveFactor(variant, storeId, next);
            log.info("도착 예측 보정 [{}] storeId={} 예측 {}초 실제 {}초 관측 {} -> 보정값 {} -> {} ({}건째)",
                    variant, storeId, Math.round(predicted), actual,
                    String.format("%.2f", observed), String.format("%.3f", previous), String.format("%.3f", next), count);
        }

        try {
            etaObservationRepository.save(EtaObservationEntity.of(orderId, storeId, actualMs, base.crosswalks(),
                    base.predictions().get(EtaVariant.P1_STRAIGHT),
                    base.predictions().get(EtaVariant.P2_ROUTE),
                    base.predictions().get(EtaVariant.P3_CROSSWALK),
                    factorsBefore.get(EtaVariant.P1_STRAIGHT),
                    factorsBefore.get(EtaVariant.P2_ROUTE),
                    factorsBefore.get(EtaVariant.P3_CROSSWALK),
                    timeScale));
        } catch (DataIntegrityViolationException e) {
            log.info("도착 예측 기록 이미 있음 orderId={}", orderId);   // 같은 주문 두 번 (UNIQUE)
        }
    }

    // 끝난 주문(완료·취소·거절)은 가게 캐시에서 지움
    public void forget(Long orderId) {
        storeByOrder.remove(orderId);
    }

    private Long storeIdOf(Long orderId) {
        return storeByOrder.computeIfAbsent(orderId, id -> orderRepository.findStoreIdById(id).orElse(null));
    }
}