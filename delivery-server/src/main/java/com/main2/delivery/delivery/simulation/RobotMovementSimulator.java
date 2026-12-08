package com.main2.delivery.delivery.simulation;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.util.GeoMath;
import com.main2.delivery.common.util.GeoMath.LatLng;
import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.DeliveryStatus;
import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.delivery.location.RobotLocationService;
import com.main2.delivery.delivery.repository.DeliveryRepository;

// 로봇 직선 이동 시뮬레이션: 주기마다 목적지 쪽으로 한 걸음씩 움직여 위치를 RobotLocationService에 넘김
// 할 일은 "다음 위치 계산"뿐. 저장·전송·도착 판정은 RobotLocationService
// 실제 로봇(GPS)이 붙으면 simulation-enabled=false 로 끄고 GPS 수신 API가 같은 update()를 부름
@Component
@ConditionalOnProperty(name = "ddip.delivery.simulation-enabled", havingValue = "true", matchIfMissing = true)
public class RobotMovementSimulator {

    private static final List<DeliveryStatus> MOVING = List.of(DeliveryStatus.ASSIGNED, DeliveryStatus.DELIVERING);

    private final DeliveryRepository deliveryRepository;
    private final RobotLocationService robotLocationService;
    private final double stepMeters; // 한 주기에 움직이는 자리

    public RobotMovementSimulator(DeliveryRepository deliveryRepository,
            RobotLocationService robotLocationService,
            @Value("${ddip.delivery.robot-speed-mps}") double speendMps,
            @Value("${ddip.delivery.time-scale}") double timeScale,
            @Value("${ddip.delivery.move-interval-ms}") long moveIntervalMs ){
        this.deliveryRepository = deliveryRepository;
        this.robotLocationService = robotLocationService;
        // 예: 4m/s x 배속 10 x 1초 = 40m
        this.stepMeters = speendMps * timeScale * moveIntervalMs / 1000.0;            
    }

    @Scheduled(fixedDelayString = "${ddip.delivery.move-interval-ms}")
    public void move() {
        List<DeliveryEntity> moving = deliveryRepository.findByStatusIn(MOVING);
        for (DeliveryEntity delivery : moving){
            RobotEntity robot = delivery.getRobot();
            if(robot == null) {
                continue;
            }
            LatLng from = robotLocationService.current(robot);
            LatLng to = robotLocationService.targetOf(delivery);
            LatLng next = GeoMath.moveToward(from.lat(), from.lng(), to.lat(), to.lng(), stepMeters);
            robotLocationService.update(delivery, next);
        }
    }

}
