package com.main2.delivery.customer.controller.internal;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.customer.dto.timedeal.TimeDealCreateRequest;
import com.main2.delivery.customer.service.timedeal.TimeDealService;

import lombok.RequiredArgsConstructor;

// 타임딜 등록 (관리자용, X-Internal-Api-Key로 보호)
@RestController
@RequestMapping("/internal/timedeals")
@RequiredArgsConstructor
public class InternalTimeDealController {

    private final TimeDealService timeDealService;

    @PostMapping
    public ApiResponse<Long> create(@RequestBody TimeDealCreateRequest req) {
        return ApiResponse.ok(timeDealService.create(req));
    }
}