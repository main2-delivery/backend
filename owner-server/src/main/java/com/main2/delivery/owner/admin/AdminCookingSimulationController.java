package com.main2.delivery.owner.admin;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.log.AuditLog;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.core.entity.CookingDataSource;
import com.main2.delivery.core.entity.KitchenMode;
import com.main2.delivery.owner.dto.kitchen.CookingSimulationResponseDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.service.kitchen.CookingSimulationService;
import com.main2.delivery.owner.service.kitchen.StoreCookingLearningService;

import lombok.RequiredArgsConstructor;

// 관리자 조리 시간 시뮬레이터 (DUDU-116). /api/owner/admin/** 라 관리자만 (AdminAccessInterceptor)
// 주문을 만들지 않고 "조리 중 주문이 0~20건이면 이 가게 예측·판정이 어떻게 되나"를 계산만 함
@RestController
@RequestMapping("/api/owner/admin/cooking-simulation")
@RequiredArgsConstructor
public class AdminCookingSimulationController {

    private final CookingSimulationService cookingSimulationService;
    private final StoreCookingLearningService storeLearningService;

    @GetMapping("/stores")
    public ApiResponse<List<CookingSimulationResponseDto.StoreOption>> stores() {
        return ApiResponse.ok(cookingSimulationService.stores());
    }

    // mode: MANUAL / AUTO / BUSY, menuCount: 1~5 (범위 밖은 가까운 값으로)
    @GetMapping
    public ApiResponse<CookingSimulationResponseDto> simulate(@RequestParam Long storeId, @RequestParam String mode,
            @RequestParam(defaultValue = "2") int menuCount, @RequestParam(required = false) String source) {
        int menus = Math.max(1, Math.min(5, menuCount));
        // source: real(실제 모델) / demo(시연 모델). 없으면 지금 배속 기준 (기존 화면 그대로)
        if (source == null) {
            return ApiResponse.ok(cookingSimulationService.simulate(storeId, parse(mode), menus));
        }
        return ApiResponse.ok(cookingSimulationService.simulate(storeId, parse(mode), menus, source(source)));
    }

    @GetMapping("/stores/{storeId}/learning")
    public ApiResponse<CookingSimulationResponseDto.StoreLearning> learning(@PathVariable Long storeId,
            @RequestParam String source) {
        CookingDataSource from = "demo".equals(source(source)) ? CookingDataSource.DEMO : CookingDataSource.REAL;
        return ApiResponse.ok(CookingSimulationResponseDto.StoreLearning.of(storeLearningService.state(storeId, from)));
    }

    // 매장 학습 지금 실행 (DUDU-116 매장별 학습). 기준은 자동과 같음: 마지막 학습 이후 직접 접수·완료 30건
    // 통과하면 이 매장만 교체(ACTIVE), 탈락하면 기존 유지(REJECTED). 공통 모델은 바뀌지 않음
    @PostMapping("/stores/{storeId}/learning")
    @AuditLog(action = "COOKING_STORE_MODEL_RETRAIN", targetType = "STORE", targetId = "#storeId", detail = "#source")
    public ApiResponse<CookingSimulationResponseDto.StoreLearning> learn(@PathVariable Long storeId,
            @RequestParam String source) {
        CookingDataSource from = "demo".equals(source(source)) ? CookingDataSource.DEMO : CookingDataSource.REAL;
        storeLearningService.retrainNow(storeId, from);
        return ApiResponse.ok(CookingSimulationResponseDto.StoreLearning.of(storeLearningService.state(storeId, from)));
    }

    static String source(String source) {
        String s = source.trim().toLowerCase();
        if (!s.equals("real") && !s.equals("demo")) {
            throw new BusinessException(OwnerErrorCode.COOKING_INVALID_SOURCE);
        }
        return s;
    }

    static KitchenMode parse(String mode) {
        if (mode != null) {
            for (KitchenMode m : KitchenMode.values()) {
                if (m.name().equalsIgnoreCase(mode.trim())) {
                    return m;
                }
            }
        }
        throw new BusinessException(OwnerErrorCode.KITCHEN_INVALID_MODE);
    }
}
