package com.main2.delivery.delivery.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.HubEntity;

// 로봇 거점 (#128). 거점 복귀 경로를 만들 때 좌표를 읽음
public interface HubRepository extends JpaRepository<HubEntity, Long> {
}
