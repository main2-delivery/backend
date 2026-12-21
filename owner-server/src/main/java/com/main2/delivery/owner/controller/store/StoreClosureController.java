package com.main2.delivery.owner.controller.store;

import com.main2.delivery.common.log.AuditLog;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.owner.dto.store.StoreClosureRequestDto;
import com.main2.delivery.owner.dto.store.StoreClosureResponseDto;
import com.main2.delivery.owner.service.store.StoreClosureService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 가게 임시 휴무 API (DUDU-98): 목록·등록·해제
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/stores/{storeId}/closures")
public class StoreClosureController {

    private final StoreClosureService storeClosureService;

    // 1. 지금·앞으로 휴무 목록 (시작 순)
    @GetMapping
    public ApiResponse<List<StoreClosureResponseDto>> getClosures(@AuthenticationPrincipal LoginUser user,
                                                                  @PathVariable Long storeId) {
        return ApiResponse.ok(storeClosureService.getClosures(user.id(), storeId));
    }

    // 2. 휴무 등록
    @AuditLog(action = "STORE_CLOSURE_START", targetType = "STORE", targetId = "#storeId", storeId = "#storeId", detail = "#request")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<StoreClosureResponseDto> create(@AuthenticationPrincipal LoginUser user,
                                                       @PathVariable Long storeId,
                                                       @RequestBody StoreClosureRequestDto request) {
        return ApiResponse.ok(storeClosureService.create(user.id(), storeId, request));
    }

    // 3. 휴무 해제(진행 중 → 지금 끝냄)·취소(시작 전 → 삭제)
    @AuditLog(action = "STORE_CLOSURE_END", targetType = "STORE", targetId = "#closureId", storeId = "#storeId")
    @DeleteMapping("/{closureId}")
    public ApiResponse<Void> end(@AuthenticationPrincipal LoginUser user,
                                 @PathVariable Long storeId,
                                 @PathVariable Long closureId) {
        storeClosureService.end(user.id(), storeId, closureId);
        return ApiResponse.ok();
    }
}
