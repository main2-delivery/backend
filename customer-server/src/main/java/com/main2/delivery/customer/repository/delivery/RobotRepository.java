package com.main2.delivery.customer.repository.delivery;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.core.entity.RobotStatus;

import org.springframework.data.repository.query.Param;

// 동적 배달팁용 로봇 조회(로봇 테이블은 배달 서버가 쓰고, 고객 서버는 읽기만)
public interface RobotRepository extends JpaRepository<RobotEntity, Long> {
    // 사각형 안의 특정 상태 로봇 위치 (정확한 거리 필터는 서비스에서)
    @Query("""
            select r.lat as lat, r.lng as lng
            from RobotEntity r
            where r.status = :status
              and r.lat between :minLat and :maxLat
              and r.lng between :minLng and :maxLng
            """)
    List<GeoPoint> findPointsInBox(@Param ("status") RobotStatus status,
                                   @Param("minLat") BigDecimal minLat, @Param("maxLat") BigDecimal maxLat,
                                   @Param("minLng") BigDecimal minLng, @Param("maxLng") BigDecimal maxLng);
}
