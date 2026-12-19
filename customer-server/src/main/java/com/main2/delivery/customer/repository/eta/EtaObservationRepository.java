package com.main2.delivery.customer.repository.eta;

import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.EtaObservationEntity;

public interface EtaObservationRepository extends JpaRepository<EtaObservationEntity, Long> {
}