package com.main2.delivery.owner.controller.sales;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.owner.dto.sales.SalesHourDto;
import com.main2.delivery.owner.dto.sales.SalesMenuDto;
import com.main2.delivery.owner.dto.sales.SalesReportDto;
import com.main2.delivery.owner.service.sales.OwnerSalesReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

// 매출 리포트 (DUDU-94). 기간을 안 주면 오늘 포함 최근 30일
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/stores/{storeId}/sales")
public class OwnerSalesController {

    private final OwnerSalesReportService ownerSalesReportService;

    // 1. 기간별 매출 (일·주·월 단위 매출·주문 수·객단가)
    @GetMapping
    public ApiResponse<SalesReportDto> getReport(@AuthenticationPrincipal LoginUser user,
                                                 @PathVariable Long storeId,
                                                 @RequestParam(defaultValue = "day") String unit,
                                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(ownerSalesReportService.getReport(user.id(), storeId, unit, from, to));
    }

    // 2. 메뉴별 판매량 (많이 팔린 순 상위 limit 개)
    @GetMapping("/menus")
    public ApiResponse<List<SalesMenuDto>> getMenus(@AuthenticationPrincipal LoginUser user,
                                                    @PathVariable Long storeId,
                                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                    @RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.ok(ownerSalesReportService.getMenus(user.id(), storeId, from, to, limit));
    }

    // 3. 시간대별 (0~23시 주문 수·매출)
    @GetMapping("/hours")
    public ApiResponse<List<SalesHourDto>> getHours(@AuthenticationPrincipal LoginUser user,
                                                    @PathVariable Long storeId,
                                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(ownerSalesReportService.getHours(user.id(), storeId, from, to));
    }
}
