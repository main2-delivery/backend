package com.main2.delivery.customer.controller.timedeal;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.store.StoreListResponse;
import com.main2.delivery.customer.dto.timedeal.TimeDealResponse;
import com.main2.delivery.customer.service.timedeal.TimeDealService;

import lombok.RequiredArgsConstructor;

// 타임딜 (DUDU-113)
@RestController
@RequestMapping("/api/customer/timedeals")
@RequiredArgsConstructor
public class TimeDealController {

    private final TimeDealService timeDealService;

    // 지금 타임딜 (없으면 data = null)
    @GetMapping("/current")
    public ApiResponse<TimeDealResponse> current() {
        return ApiResponse.ok(timeDealService.findCurrent());
    }

    // 시연 버튼: 지금부터 30분짜리 타임딜 만들기 (이미 있으면 그걸 그대로)
    @PostMapping("/demo")
    public ApiResponse<TimeDealResponse> startDemo() {
        return ApiResponse.ok(timeDealService.startDemo());
    }

    // 타임딜 브랜드 가게 중 내 주소로 배달 가능한 곳
    @GetMapping("/{dealId}/stores")
    public ApiResponse<List<StoreListResponse>> stores(@AuthenticationPrincipal LoginUser loginUser,
                                                       @PathVariable Long dealId) {
        return ApiResponse.ok(timeDealService.findStores(loginUser.id(), dealId));
    }
}