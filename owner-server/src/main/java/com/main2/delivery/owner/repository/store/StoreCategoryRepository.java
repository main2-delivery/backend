package com.main2.delivery.owner.repository.store;

import com.main2.delivery.core.entity.StoreCategoryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StoreCategoryRepository extends JpaRepository<StoreCategoryEntity, Long> {

    // 화면 순서대로 (고객 서버와 같은 정렬)
    List<StoreCategoryEntity> findAllByOrderBySortOrderAscIdAsc();
}
