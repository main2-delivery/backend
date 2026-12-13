package com.main2.delivery.customer.repository.tracking;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

import com.main2.delivery.core.event.RobotLocation;

// 주문별 마지막 로봇 위치 (서버 메모리, #37)
// 로봇 위치는 1초마다 바뀌어서 DB에 안 쓰고 Redis Pub/Sub로만 옴 → GET /tracking이 여기서 꺼내 씀
// 고객 서버가 여러 대여도 각자 같은 채널을 구독하니 다 같이 채워짐
@Repository
public class RobotLocationCache {
    private final Map<Long, RobotLocation> latest = new ConcurrentHashMap<>();

    public void save(RobotLocation location){
        latest.put(location.orderId(), location);
    }

    // 아직 한 번도 안 왔으면 null
    public RobotLocation find(Long orderId){
        return latest.get(orderId);
    }

    // 배달 끝나면 정리
    public void remove(Long orderId){
        latest.remove(orderId);
    }
}
