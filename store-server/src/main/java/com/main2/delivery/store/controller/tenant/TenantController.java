package com.main2.delivery.store.controller.tenant;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.store.dto.tenant.TenantResponse;
import com.main2.delivery.store.dto.tenant.TenantSubscribeRequest;
import com.main2.delivery.store.service.tenant.TenantService;

import lombok.RequiredArgsConstructor;

@RestController 
@RequiredArgsConstructor 
@RequestMapping("/api/owner/saas/tenants")
public class TenantController {
    
    private final TenantService tenantService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TenantResponse> subscribe(@AuthenticationPrincipal LoginUser user,
                                                @RequestBody TenantSubscribeRequest request
    ){
        if (request.storeId() == null || request.storeId() < 1){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT);
        }
        return ApiResponse.ok(tenantService.subscribe(user.id(), request.storeId()));
    }
    
}
