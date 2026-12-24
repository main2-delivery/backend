package com.main2.delivery.owner.admin;

import java.util.Arrays;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.log.AuditLog;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.core.entity.CookingDataSource;
import com.main2.delivery.core.entity.CookingModelEntity;
import com.main2.delivery.owner.dto.kitchen.CookingDemoRetrainRequestDto;
import com.main2.delivery.owner.dto.kitchen.CookingModelDto;
import com.main2.delivery.owner.dto.kitchen.CookingModelStatusResponseDto;
import com.main2.delivery.owner.dto.kitchen.CookingRetrainRequestDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.service.kitchen.CookingDemoRetrainService;
import com.main2.delivery.owner.service.kitchen.CookingRetrainService;

import lombok.RequiredArgsConstructor;

// 관리자 조리 시간 모델 (DUDU-116 노트북 07, V30). /api/owner/admin/** 라 관리자만 (AdminAccessInterceptor)
// 자동 재학습은 CookingRetrainScheduler 가 하고, 여기서는 상태 보기 + [지금 재학습] + [시연 데이터로 재학습]
@RestController
@RequestMapping("/api/owner/admin/cooking-models")
@RequiredArgsConstructor
public class AdminCookingModelController {

    private static final int RECENT = 10;

    private final CookingRetrainService cookingRetrainService;
    private final CookingDemoRetrainService cookingDemoRetrainService;

    @GetMapping
    public ApiResponse<CookingModelStatusResponseDto> status() {
        List<CookingModelStatusResponseDto.SourceStatus> sources = Arrays.stream(CookingDataSource.values())
                .map(s -> new CookingModelStatusResponseDto.SourceStatus(s.name(),
                        cookingRetrainService.active(s).map(CookingModelEntity::getVersion).orElse("original"),
                        cookingRetrainService.pendingCount(s)))
                .toList();
        List<CookingModelDto> recent = cookingRetrainService.recent(RECENT).stream().map(CookingModelDto::from).toList();
        return ApiResponse.ok(new CookingModelStatusResponseDto(cookingRetrainService.autoMinimum(),
                CookingRetrainService.MANUAL_MINIMUM, sources, recent));
    }

    // 마지막 재학습 이후 완료 15건 이상이면 바로 재학습. 교체 여부는 응답 status (ACTIVE / REJECTED)
    @PostMapping("/retrain")
    @AuditLog(action = "COOKING_MODEL_RETRAIN", targetType = "COOKING_MODEL", detail = "#request")
    public ApiResponse<CookingModelDto> retrain(@RequestBody CookingRetrainRequestDto request) {
        return ApiResponse.ok(CookingModelDto.from(cookingRetrainService.retrainNow(parse(request.source()))));
    }

    // 시연 모델만: 가짜 완료 주문 30건(AI 예측 + 가게 차이 + 잡음)으로 실제 재학습. 교체 여부는 응답 status
    @PostMapping("/retrain-demo")
    @AuditLog(action = "COOKING_MODEL_DEMO_RETRAIN", targetType = "COOKING_MODEL", detail = "#request")
    public ApiResponse<CookingModelDto> retrainDemo(@RequestBody CookingDemoRetrainRequestDto request) {
        if (request.shift() == null) {
            throw new BusinessException(OwnerErrorCode.COOKING_DEMO_INVALID_SHIFT);
        }
        return ApiResponse.ok(CookingModelDto.from(cookingDemoRetrainService.retrain(request.shift())));
    }

    static CookingDataSource parse(String source) {
        if (source == null) {
            throw new BusinessException(OwnerErrorCode.COOKING_INVALID_SOURCE);
        }
        try {
            return CookingDataSource.valueOf(source.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(OwnerErrorCode.COOKING_INVALID_SOURCE);
        }
    }
}
