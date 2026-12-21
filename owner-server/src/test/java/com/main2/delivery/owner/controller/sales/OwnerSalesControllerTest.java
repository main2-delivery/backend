package com.main2.delivery.owner.controller.sales;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.security.SecurityConfig;
import com.main2.delivery.owner.dto.sales.SalesHourDto;
import com.main2.delivery.owner.dto.sales.SalesMenuDto;
import com.main2.delivery.owner.dto.sales.SalesPeriodRowDto;
import com.main2.delivery.owner.dto.sales.SalesReportDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.service.sales.OwnerSalesReportService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 매출 리포트 HTTP 단계 (DUDU-94): 주소·파라미터 전달, 응답 형식, 403·400 전달
@WebMvcTest(controllers = OwnerSalesController.class, properties = "ddip.auth.dev-header.enabled=true")
@Import(SecurityConfig.class)
class OwnerSalesControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean OwnerSalesReportService ownerSalesReportService;

    private MockHttpServletRequestBuilder asOwner(MockHttpServletRequestBuilder builder) {
        return builder.header("X-Test-User-Id", "1").header("X-Test-Role", "OWNER")
                .contentType(MediaType.APPLICATION_JSON);
    }

    @Test
    @DisplayName("기간별 매출: unit·from·to 를 서비스로 넘기고 합계와 칸 목록을 돌려준다")
    void report() throws Exception {
        LocalDate from = LocalDate.of(2026, 10, 1);
        LocalDate to = LocalDate.of(2026, 12, 13);
        given(ownerSalesReportService.getReport(1L, 20L, "month", from, to)).willReturn(SalesReportDto.builder()
                .unit("month").from(from).to(to).totalOrderCount(300).totalSalesAmount(6000000).averageOrderAmount(20000)
                .rows(List.of(SalesPeriodRowDto.builder().periodStart(from).periodEnd(LocalDate.of(2026, 10, 31))
                        .orderCount(100).salesAmount(2000000).averageOrderAmount(20000).build()))
                .build());

        mockMvc.perform(asOwner(get("/api/owner/stores/20/sales?unit=month&from=2026-10-01&to=2026-12-13")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unit").value("month"))
                .andExpect(jsonPath("$.data.totalSalesAmount").value(6000000))
                .andExpect(jsonPath("$.data.rows[0].periodStart").value("2026-10-01"))
                .andExpect(jsonPath("$.data.rows[0].averageOrderAmount").value(20000));
    }

    @Test
    @DisplayName("기간별 매출: unit 을 안 주면 day, 기간을 안 주면 null 로 넘긴다 (기본 기간은 서비스가 정함)")
    void reportDefaults() throws Exception {
        given(ownerSalesReportService.getReport(1L, 20L, "day", null, null))
                .willReturn(SalesReportDto.builder().unit("day").rows(List.of()).build());

        mockMvc.perform(asOwner(get("/api/owner/stores/20/sales")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unit").value("day"));
    }

    @Test
    @DisplayName("남의 가게 storeId 로 부르면 403 STORE_NOT_OWNER")
    void reportOtherStore() throws Exception {
        given(ownerSalesReportService.getReport(1L, 99L, "day", null, null))
                .willThrow(new BusinessException(OwnerErrorCode.STORE_NOT_OWNER));

        mockMvc.perform(asOwner(get("/api/owner/stores/99/sales")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("STORE_NOT_OWNER"));
    }

    @Test
    @DisplayName("기간이 틀리면 400 SALES_INVALID_PERIOD")
    void reportInvalidPeriod() throws Exception {
        given(ownerSalesReportService.getReport(1L, 20L, "day", LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1)))
                .willThrow(new BusinessException(OwnerErrorCode.SALES_INVALID_PERIOD));

        mockMvc.perform(asOwner(get("/api/owner/stores/20/sales?from=2026-12-02&to=2026-12-01")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("SALES_INVALID_PERIOD"));
    }

    @Test
    @DisplayName("메뉴별 판매량: limit 기본값은 10, 순위·이름·수량·금액을 돌려준다")
    void menus() throws Exception {
        given(ownerSalesReportService.getMenus(1L, 20L, null, null, 10)).willReturn(List.of(
                SalesMenuDto.builder().rank(1).name("후라이드").quantity(9).salesAmount(162000).build()));

        mockMvc.perform(asOwner(get("/api/owner/stores/20/sales/menus")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].rank").value(1))
                .andExpect(jsonPath("$.data[0].name").value("후라이드"))
                .andExpect(jsonPath("$.data[0].quantity").value(9));
    }

    @Test
    @DisplayName("시간대별: 시·주문 수·매출을 돌려준다")
    void hours() throws Exception {
        given(ownerSalesReportService.getHours(1L, 20L, null, null)).willReturn(List.of(
                SalesHourDto.builder().hour(12).orderCount(9).salesAmount(180000).build()));

        mockMvc.perform(asOwner(get("/api/owner/stores/20/sales/hours")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].hour").value(12))
                .andExpect(jsonPath("$.data[0].salesAmount").value(180000));
    }
}
