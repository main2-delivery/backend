package com.main2.delivery.owner.controller.store;

import com.main2.delivery.common.log.AuditLog;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.owner.dto.store.StoreBasicInfoRequestDto;
import com.main2.delivery.owner.dto.store.StoreCreateRequestDto;
import com.main2.delivery.owner.dto.store.StoreCreateResponseDto;
import com.main2.delivery.owner.dto.store.StoreDetailResponseDto;
import com.main2.delivery.owner.dto.store.StoreNoticeRequestDto;
import com.main2.delivery.owner.dto.store.StoreStatusRequestDto;
import com.main2.delivery.owner.dto.store.StoreStatusResponseDto;
import com.main2.delivery.owner.dto.store.StoreSummaryResponseDto;
import com.main2.delivery.owner.dto.store.StoreUpdateRequestDto;
import com.main2.delivery.owner.service.store.StoreService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 업주 가게 API: 입점 신청, 내 가게 목록, 가게 정보 조회·수정, 기본 정보(이름·카테고리·주소) 수정, 소개·알림 저장, 영업 상태 변경
// 임시 휴무는 StoreClosureController
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/stores")
public class StoreController {

    private final StoreService storeService;

    // 1. 입점 신청
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<StoreCreateResponseDto> apply(@AuthenticationPrincipal LoginUser user,
                                                  @RequestBody StoreCreateRequestDto request) {
        return ApiResponse.ok(storeService.apply(user.id(), request));
    }

    // 2. 내 가게 목록
    @GetMapping
    public ApiResponse<List<StoreSummaryResponseDto>> getMyStores(@AuthenticationPrincipal LoginUser user) {
        return ApiResponse.ok(storeService.getMyStores(user.id()));
    }

    // 3. 가게 정보 조회
    @GetMapping("/{storeId}")
    public ApiResponse<StoreDetailResponseDto> getMyStore(@AuthenticationPrincipal LoginUser user,
                                                  @PathVariable Long storeId) {
        return ApiResponse.ok(storeService.getMyStore(user.id(), storeId));
    }

    // 4. 가게 정보 수정
    @AuditLog(action = "STORE_UPDATE", targetType = "STORE", targetId = "#storeId", storeId = "#storeId", detail = "#request")
    @PutMapping("/{storeId}")
    public ApiResponse<StoreDetailResponseDto> updateMyStore(@AuthenticationPrincipal LoginUser user,
                                                  @PathVariable Long storeId,
                                                          @RequestBody StoreUpdateRequestDto request) {
        return ApiResponse.ok(storeService.updateMyStore(user.id(), storeId, request));
    }

    // 4-1. 가게 기본 정보 수정 (이름·카테고리·주소. 주소가 바뀌면 좌표도 다시)
    @PatchMapping("/{storeId}/basic-info")
    public ApiResponse<StoreDetailResponseDto> updateBasicInfo(@AuthenticationPrincipal LoginUser user,
                                                               @PathVariable Long storeId,
                                                               @RequestBody StoreBasicInfoRequestDto request) {
        return ApiResponse.ok(storeService.updateBasicInfo(user.id(), storeId, request));
    }

    // 4-2. 가게 소개·가게 알림 저장 (DUDU-98)
    @PutMapping("/{storeId}/notice")
    public ApiResponse<StoreDetailResponseDto> updateNotice(@AuthenticationPrincipal LoginUser user,
                                                            @PathVariable Long storeId,
                                                            @RequestBody StoreNoticeRequestDto request) {
        return ApiResponse.ok(storeService.updateNotice(user.id(), storeId, request));
    }

    // 5. 영업 상태 변경 (OPEN / PREPARING / PAUSED / CLOSED)
    @AuditLog(action = "STORE_STATUS_CHANGE", targetType = "STORE", targetId = "#storeId", storeId = "#storeId", detail = "#request")
    @PatchMapping("/{storeId}/status")
    public ApiResponse<StoreStatusResponseDto> changeStatus(@AuthenticationPrincipal LoginUser user,
                                                         @PathVariable Long storeId,
                                                         @RequestBody StoreStatusRequestDto request) {
        return ApiResponse.ok(storeService.changeStatus(user.id(), storeId, request));
    }
}
