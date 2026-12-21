package com.main2.delivery.owner.admin;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;

// 관리자 화면 API (#53). 접근 제한은 AdminAccessInterceptor (관리자 업주만)
@RestController
@RequestMapping("/api/owner/admin")
public class AdminController {

    // 관리자 확인용: 관리자면 200, 업주지만 관리자가 아니면 403, 로그인 안 했으면 401
    @GetMapping("/check")
    public ApiResponse<Boolean> check() {
        return ApiResponse.ok(true);
    }
}
