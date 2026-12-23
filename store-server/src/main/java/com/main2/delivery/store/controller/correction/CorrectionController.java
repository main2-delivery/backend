package com.main2.delivery.store.controller.correction;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.store.dto.correction.CorrectionResponse;
import com.main2.delivery.store.service.correction.StockCorrectionService;

import lombok.RequiredArgsConstructor;

// [목적] 실사 보정 제안 (DUDU-65). 매장·주인 확인은 TenantInterceptor 가 먼저 함
//  제안은 실사를 저장하면 잠시 뒤(비동기) 생김. 반영하면 레시피 숫자가 바뀌고, 나중에면 그대로
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/saas/stores/{storeId}/corrections")
public class CorrectionController {
    private final StockCorrectionService correctionService;

    // 답 안 한 제안 목록
    @GetMapping
    public ApiResponse<List<CorrectionResponse>> pending(){
        return ApiResponse.ok(correctionService.getPending());
    }

    // 레시피에 반영
    @PostMapping("/{suggestionId}/apply")
    public ApiResponse<CorrectionResponse> apply(@PathVariable Long suggestionId){
        return ApiResponse.ok(correctionService.apply(suggestionId));
    }

    // 나중에 (이번 제안 넘기기)
    @PostMapping("/{suggestionId}/dismiss")
    public ApiResponse<CorrectionResponse> dismiss(@PathVariable Long suggestionId){
        return ApiResponse.ok(correctionService.dismiss(suggestionId));
    }
}
