package com.main2.delivery.owner.admin;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.log.AuditLog;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.admin.dto.ChurnOverviewResponse;

import lombok.RequiredArgsConstructor;

// 관리자 이탈 위험 (DUDU-130). /api/owner/admin/** 라 관리자만 (AdminAccessInterceptor)
@RestController
@RequestMapping("/api/owner/admin/churn")
@RequiredArgsConstructor
public class AdminChurnController {

    private final ChurnService churnService;

    // 마지막 실행 결과 (성능 + 위험 높은 순 고객). 아직 없으면 run 이 null
    @GetMapping
    public ApiResponse<ChurnOverviewResponse> overview(@RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(churnService.overview(limit));
    }

    // 지금 다시 예측 (학습·평가·예측, 수 초). 이미 돌고 있으면 409
    @PostMapping("/run")
    @AuditLog(action = "CHURN_RUN", targetType = "CHURN_MODEL")
    public ApiResponse<ChurnOverviewResponse> run() {
        return ApiResponse.ok(churnService.run("MANUAL"));
    }
}
