package com.main2.delivery.customer.repository.store;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.main2.delivery.core.entity.MenuEntity;
import org.springframework.data.repository.query.Param;

public interface MenuRepository extends JpaRepository<MenuEntity , Long> {

    // 메뉴판: 숨김·삭제 메뉴 제외 , 대표 메뉴가 위
    @Query(value = "select * from menu "
        + "where store_id = :storeId and is_hidden = false and is_deleted = false "
        + "order by is_representative desc, menu_id", nativeQuery = true)
    List<MenuEntity> findMenuBoard(@Param("storeId") Long storeId);

    // 검색: 배달 가능 가게들의 메뉴 이름 (숨김·삭제 제외, 품절은 메뉴판처럼 포함) (DUDU-40)
    @Query(value = "select store_id as storeId, menu_name as menuName from menu "
        + "where store_id in (:storeIds) and is_hidden = false and is_deleted = false", nativeQuery = true)
    List<MenuNameRow> findSearchMenus(@Param("storeIds") List<Long> storeIds);

    // 자동완성 사전: 메뉴 이름별 개수 (많이 쓰이는 이름을 먼저 추천) (DUDU-40)
    @Query(value = "select menu_name as name, count(*) as cnt from menu "
        + "where is_hidden = false and is_deleted = false group by menu_name", nativeQuery = true)
    List<NameCountRow> findMenuNameCounts();
}