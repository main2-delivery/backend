package com.main2.delivery.owner.controller.kitchen;

import java.time.LocalDateTime;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.core.entity.CookingDataSource;
import com.main2.delivery.owner.service.kitchen.StoreCookingLearningService;
import com.main2.delivery.owner.service.store.StoreOwnershipChecker;

import lombok.RequiredArgsConstructor;

// 우리 가게 조리 시간 학습 상태 (DUDU-116 매장별 학습). 점주 웹이 15초마다 확인 → 처음 적용되면 안내 팝업 1번
// source 는 지금 배속으로 정함 (배속 1 = REAL, 배속 > 1 = DEMO) → 시연 학습과 실제 학습의 안내를 따로 띄움
@RestController
@RequiredArgsConstructor
public class StoreCookingLearningController {

    private final StoreOwnershipChecker storeOwnershipChecker;
    private final SimulationSpeed simulationSpeed;
    private final StoreCookingLearningService storeLearningService;

    @GetMapping("/api/owner/stores/{storeId}/kitchen/learning")
    public ApiResponse<Response> learning(@AuthenticationPrincipal LoginUser user, @PathVariable Long storeId) {
        storeOwnershipChecker.checkMyStore(user.id(), storeId);
        CookingDataSource source = simulationSpeed.speed() > 1 ? CookingDataSource.DEMO : CookingDataSource.REAL;
        StoreCookingLearningService.State s = storeLearningService.state(storeId, source);
        return ApiResponse.ok(new Response(storeId, source.name(), s.learned(),
                s.learned() ? s.active().getVersion() : null, s.learned() ? s.active().getActivatedAt() : null,
                s.pending(), s.required()));
    }

    // learned: 매장 모델 적용 중, pending: 마지막 학습 이후 직접 접수·완료 건수, required: 30
    public record Response(Long storeId, String source, boolean learned, String version, LocalDateTime activatedAt,
            int pending, int required) {
    }
}
