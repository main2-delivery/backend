package com.main2.delivery.owner.admin;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.common.log.CurrentUser;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.owner.repository.owner.OwnerRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

// 관리자 화면 접근 제한 (#53): /api/owner/admin/** 는 관리자 업주만
// 로그인 자체는 시큐리티가 먼저 막음(업주 토큰 없으면 401). 여기서는 "업주인데 관리자인가"만 → 아니면 403
// 토큰에 ADMIN 역할을 넣지 않고 DB로 확인하는 이유
//   - JWT 발급기·쿠키 필터는 서버마다 역할 하나로 고정 → 바꾸면 공통 코드·재발급까지 손대야 함
//   - 관리자 권한을 빼면 토큰 만료를 기다리지 않고 바로 적용
//   - 관리자 요청은 적어서 매번 조회해도 부담 없음
// 리포지토리를 ObjectProvider로 받는 이유: @WebMvcTest(컨트롤러만 띄우는 테스트)도 인터셉터는 같이 띄우는데
//   거기엔 리포지토리 빈이 없음 → 생성자로 받으면 업주 서버 컨트롤러 테스트 전체가 시작부터 실패
//   → 요청이 들어왔을 때만 꺼내서, 관리자 주소를 안 부르는 테스트에는 영향 없게
@Component
@RequiredArgsConstructor
public class AdminAccessInterceptor implements HandlerInterceptor {

    private final ObjectProvider<OwnerRepository> ownerRepository;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equals(request.getMethod())) {
            return true;   // CORS 사전 요청
        }
        LoginUser user = CurrentUser.get();
        if (user == null || !user.isOwner()
                || !ownerRepository.getObject().existsByIdAndAdminTrue(user.id())) {
            throw new BusinessException(CommonErrorCode.COMMON_FORBIDDEN);
        }
        return true;
    }
}
