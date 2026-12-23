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

    // 배차 후보 (# 37), 거점 복귀 중인 로봇 (#128)
    List<RobotEntity> findByStatus(RobotStatus status);

    // ── 충전 시뮬레이션 (#126, #128) ──
    // 로봇 수만큼 SELECT·UPDATE를 하지 않으려고 UPDATE 한 번씩
    // version을 같이 올림: 같은 순간 배차가 이 로봇을 잡으면 배차 쪽이 낙관적 락으로 실패 → 다음 주기에 최신 상태로 다시

    // 거점 충전: 충전 중인 로봇 배터리를 percent만큼 올림, 100에서 멈춤
    @Modifying(clearAutomatically = true)
    @Query("update RobotEntity r set r.battery = case when r.battery + :percent > 100 then 100 else r.battery + :percent end, "
            + "r.version = r.version + 1 "
            + "where r.status = :charging and r.battery < 100")
    int chargeAtHub(@Param("charging") RobotStatus charging, @Param("percent") int percent);

    // 제자리 충전: 소속 거점이 없는 대기 로봇만 (거점이 있으면 거점에서만 충전)
    @Modifying(clearAutomatically = true)
    @Query("update RobotEntity r set r.battery = case when r.battery + :percent > 100 then 100 else r.battery + :percent end, "
            + "r.version = r.version + 1 "
            + "where r.status = :idle and r.homeHubId is null and r.battery < 100")
    int chargeInPlace(@Param("idle") RobotStatus idle, @Param("percent") int percent);

    // 다 찬 로봇: 충전 중 → 대기 (배차 후보로 돌아옴)
    @Modifying(clearAutomatically = true)
    @Query("update RobotEntity r set r.status = :idle, r.version = r.version + 1 "
            + "where r.status = :charging and r.battery >= 100")
    int finishCharging(@Param("charging") RobotStatus charging, @Param("idle") RobotStatus idle);

    // 대기 중인데 배터리가 기준 밑인 로봇 → 거점 복귀 시작 (배달 완료 때 못 걸러진 로봇, 날씨로 기준이 바뀐 경우 등)
    @Modifying(clearAutomatically = true)
    @Query("update RobotEntity r set r.status = :returning, r.version = r.version + 1 "
            + "where r.status = :idle and r.homeHubId is not null and r.battery < :threshold")
    int sendLowBatteryToHub(@Param("idle") RobotStatus idle, @Param("returning") RobotStatus returning,
            @Param("threshold") int threshold);
}
