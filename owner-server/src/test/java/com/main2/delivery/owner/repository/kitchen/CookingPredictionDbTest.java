package com.main2.delivery.owner.repository.kitchen;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.CookingAcceptKind;
import com.main2.delivery.core.entity.CookingDecision;
import com.main2.delivery.core.entity.CookingPredictionEntity;
import com.main2.delivery.core.entity.CookingPredictionSource;
import com.main2.delivery.core.entity.CookingRequestMode;
import com.main2.delivery.core.entity.KitchenMode;
import com.main2.delivery.core.entity.StoreKitchenEntity;

import jakarta.persistence.EntityManager;

// V29 표가 진짜 MySQL 에서 엔티티와 맞는지 (DUDU-117): Flyway 적용 + Hibernate validate + JSON 칸 저장·읽기
// 진짜 DB(도커 MySQL·Redis) 필요. @Transactional 이라 끝나면 되돌림. CI 에서는 건너뜀
@SpringBootTest
@Transactional
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
class CookingPredictionDbTest {

    @Autowired CookingPredictionRepository predictions;
    @Autowired StoreKitchenRepository kitchens;
    @Autowired EntityManager em;

    @Test
    @DisplayName("예측(입력 13개 JSON 포함) 저장 → 접수 기록 → 다시 읽으면 같은 값")
    void saveAndRead() {
        Map<String, Object> features = new LinkedHashMap<>();
        features.put("category_id", 6);
        features.put("menu_count", 2);
        features.put("store_median_30", 17.85);
        LocalDateTime t = LocalDateTime.of(2026, 12, 23, 12, 0, 0, 123_000_000);

        CookingPredictionEntity p = CookingPredictionEntity.predicted(-1L, -10L, CookingRequestMode.BUSY,
                CookingPredictionSource.MODEL, "original", 15.4, 18.3, 20, CookingDecision.AUTO_ELIGIBLE, features, t);
        p = predictions.save(p);   // order_id 를 직접 넣는 엔티티 → save 는 merge, 돌려받은 객체를 써야 변경이 반영됨
        em.flush();
        p.accept(CookingAcceptKind.AUTO, 20, 20.0, t.plusSeconds(1));
        em.flush();
        em.clear();

        CookingPredictionEntity found = predictions.findById(-1L).orElseThrow();
        assertThat(found.getFeatures()).containsEntry("category_id", 6).containsEntry("store_median_30", 17.85);
        assertThat(found.getAcceptedKind()).isEqualTo(CookingAcceptKind.AUTO);
        assertThat(found.getSimSpeed()).isEqualTo(20.0);
        assertThat(found.getPredictedAt()).isEqualTo(t);   // 밀리초까지 남는지
        assertThat(found.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("바쁨 모드 저장·읽기")
    void kitchen() {
        StoreKitchenEntity k = StoreKitchenEntity.of(-10L);
        k.changeMode(KitchenMode.BUSY, LocalDateTime.of(2026, 12, 23, 12, 0));
        kitchens.save(k);
        em.flush();
        em.clear();

        assertThat(kitchens.findById(-10L).orElseThrow().getKitchenMode()).isEqualTo(KitchenMode.BUSY);
    }
}
