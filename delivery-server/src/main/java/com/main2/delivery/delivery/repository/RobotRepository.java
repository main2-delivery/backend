package com.main2.delivery.delivery.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.core.entity.RobotStatus;

public interface RobotRepository  extends JpaRepository<RobotEntity, Long> {

    List<RobotEntity> findAllByOrderByIdAsc();

    // 배차 후보 (# 37)
    List<RobotEntity> findByStatus(RobotStatus status);

    // 충전: 이 상태(대기)인 로봇 배터리를 한꺼번에 percent만큼 올림, 100에서 멈춤
    // 로봇 수만큼 SELECT·UPDATE를 하지 않으려고 UPDATE 한 번으로 처리
    @Modifying(clearAutomatically = true)
    @Query("update RobotEntity r set r.battery = case when r.battery + :percent > 100 then 100 else r.battery + :percent end "
            + "where r.status = :status and r.battery < 100")
    int charge(@Param("status") RobotStatus status, @Param("percent") int percent);

}
