package com.main2.delivery.store.service.tenant;

import java.util.Map;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.TenantRepository;
import com.main2.delivery.store.repository.TenantRow;
import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Component 
@RequiredArgsConstructor 
public class TenantInterceptor implements HandlerInterceptor{
    
    private final TenantRepository tenantRepository;

    // [목적] 컨트롤러 실행 전 false 대신 예외를 던져서 공통 오류 응답(ApiResponse)로 나가게 함
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler){
        Long storeId = storeIdFromPath(request);
        LoginUser user = currentUser();

        // 공통 스키마 ddip_saas.tenant 에서 이 가게의 가입 정보를 찾음. 미가입 비활성은 404
        TenantRow tenant = tenantRepository.findByStoreId(storeId)
                            .filter(TenantRow::isActive)
                            .orElseThrow(() -> new BusinessException(StoreErrorCode.TENANT_NOT_FOUND));

        // 가입 때 확인해서 저장해둔 주인(tenant.ownerId)과 쿠키의 업주 ID 비교
        if (!tenant.ownerId().equals(user.id())){
            throw new BusinessException(StoreErrorCode.STORE_NOT_OWNER);
        }

        // 통과 -> 이 스레드의 CURRENT 칸에 "이번 요청은 이 매장" 메모
        TenantContext.set(new CurrentTenant(tenant.storeId(), tenant.schemaName()));
        return true;
    }

    // [목적] 요청 끝(정상 예외 모두). 스레드가 모두 다음 요청에 재사용되기 전에 메모를 지움
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex){
        TenantContext.clear();
    }


    // [목적] 주소의 {storeId} 꺼내기. 스프링이 주소 변수를 request 속성에 넣어 둔 것을 읽음
    @SuppressWarnings("unchecked")
    private Long storeIdFromPath(HttpServletRequest request){
        Map<String, String> vars =
            (Map<String, String>)
        request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        String raw = (vars == null) ? null : vars.get("storeId");

        try{
            return Long.valueOf(raw);
        } catch(NumberFormatException e){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT);
        }
    }

    // [목적] JWT 쿠키 필터가 넣어 둔 로그인 업주 꺼내기 (@AuthenticationPrincipal과 같은 값)
    private LoginUser currentUser(){
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof LoginUser user)){
            throw new BusinessException(CommonErrorCode.COMMON_UNAUTHORIZED);
        }
        return user;
    }
}
