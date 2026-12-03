package com.main2.delivery.delivery.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.core.entity.RobotStatus;

public interface RobotRepository  extends JpaRepository<RobotEntity, Long> {

    List<RobotEntity> findAllByOrderByIdAsc();

    // 배차 후보 (# 37)
    List<RobotEntity> findByStatus(RobotStatus status);

}
