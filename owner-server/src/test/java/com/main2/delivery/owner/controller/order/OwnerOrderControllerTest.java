package com.main2.delivery.owner.controller.order;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.security.SecurityConfig;
import com.main2.delivery.owner.dto.order.OrderStatusResponseDto;
import com.main2.delivery.owner.dto.order.OwnerOrderHistoryResponseDto;
import com.main2.delivery.owner.dto.order.OwnerOrderTodaySummaryDto;
import com.main2.delivery.owner.dto.order.OwnerSettlementEstimateDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.service.order.OwnerOrderHistoryService;
import com.main2.delivery.owner.service.order.OwnerOrderService;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// HTTP 요청 단계 확인: 업주 로그인, 응답 형식, 409·403 전달 (docs/auth.md 5장)
@WebMvcTest(controllers = OwnerOrderController.class, properties = "ddip.auth.dev-header.enabled=true")
@Import(SecurityConfig.class)
class OwnerOrderControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean OwnerOrderService ownerOrderService;
    @MockitoBean OwnerOrderHistoryService ownerOrderHistoryService;

    private MockHttpServletRequestBuilder asOwner(MockHttpServletRequestBuilder builder) {
        return builder.header("X-Test-User-Id", "1").header("X-Test-Role", "OWNER")
                .contentType(MediaType.APPLICATION_JSON);
    }

    @Test
    @DisplayName("접수하면 200과 ACCEPTED·조리 시간을 돌려준다")
    void accept() throws Exception {
        given(ownerOrderService.accept(eq(1L), eq(10L), any())).willReturn(
                OrderStatusResponseDto.builder().orderId(10L).status("ACCEPTED").cookingMinutes(20).build());

        mockMvc.perform(asOwner(post("/api/owner/orders/10/accept")).content("{\"cookingMinutes\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.data.cookingMinutes").value(20));
    }

    @Test
    @DisplayName("단계를 건너뛰면 409 ORDER_INVALID_TRANSITION")
    void cookedConflict() throws Exception {
        given(ownerOrderService.cooked(1L, 10L)).willThrow(new BusinessException(OwnerErrorCode.ORDER_INVALID_TRANSITION));

        mockMvc.perform(asOwner(post("/api/owner/orders/10/cooked")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ORDER_INVALID_TRANSITION"));
    }

    @Test
    @DisplayName("다른 가게 주문을 거절하면 403 ORDER_NOT_OWNER")
    void rejectOtherStore() throws Exception {
        given(ownerOrderService.reject(eq(1L), eq(10L), any())).willThrow(new BusinessException(OwnerErrorCode.ORDER_NOT_OWNER));

        mockMvc.perform(asOwner(post("/api/owner/orders/10/reject")).content("{\"reason\":\"재료 소진\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ORDER_NOT_OWNER"));
    }

    @Test
    @DisplayName("고객 계정으로 부르면 403 COMMON_FORBIDDEN")
    void customerForbidden() throws Exception {
        mockMvc.perform(post("/api/owner/orders/10/cooked").header("X-Test-User-Id", "1").header("X-Test-Role", "CUSTOMER"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("COMMON_FORBIDDEN"));
    }

    @Test
    @DisplayName("주문 내역: 날짜·상태·페이지 값을 그대로 넘기고 200")
    void history() throws Exception {
        given(ownerOrderHistoryService.getHistory(1L, 20L, LocalDate.of(2026, 11, 25), LocalDate.of(2026, 11, 30), "CANCELED", 1, 10))
                .willReturn(OwnerOrderHistoryResponseDto.builder().orders(List.of()).page(1).size(10).totalElements(11).hasNext(false).build());

        mockMvc.perform(asOwner(get("/api/owner/stores/20/orders"))
                        .param("from", "2026-11-25").param("to", "2026-11-30").param("status", "CANCELED")
                        .param("page", "1").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(11))
                .andExpect(jsonPath("$.data.page").value(1));
    }

    @Test
    @DisplayName("주문 내역: 날짜 형식이 틀리면 400")
    void historyBadDate() throws Exception {
        mockMvc.perform(asOwner(get("/api/owner/stores/20/orders")).param("from", "2026/11/25"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("오늘 요약: 주문 수·매출·취소·거절 수를 돌려준다")
    void todaySummary() throws Exception {
        given(ownerOrderHistoryService.getTodaySummary(1L, 20L)).willReturn(OwnerOrderTodaySummaryDto.builder()
                .orderCount(12).deliveredCount(8).salesAmount(120000).inProgressCount(3).inProgressAmount(45000)
                .canceledCount(1).rejectedCount(2)
                .settlement(OwnerSettlementEstimateDto.builder().commissionFee(8160).paymentFee(3600).vat(1176)
                        .expectedPayout(107064).build())
                .build());

        mockMvc.perform(asOwner(get("/api/owner/stores/20/orders/summary/today")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderCount").value(12))
                .andExpect(jsonPath("$.data.salesAmount").value(120000))
                .andExpect(jsonPath("$.data.deliveredCount").value(8))
                .andExpect(jsonPath("$.data.inProgressAmount").value(45000))
                .andExpect(jsonPath("$.data.settlement.expectedPayout").value(107064))
                .andExpect(jsonPath("$.data.canceledCount").value(1));
    }

    @Test
    @DisplayName("주문 상세: 다른 가게 주문이면 403 ORDER_NOT_OWNER")
    void detailOtherStore() throws Exception {
        given(ownerOrderHistoryService.getDetail(1L, 10L)).willThrow(new BusinessException(OwnerErrorCode.ORDER_NOT_OWNER));

        mockMvc.perform(asOwner(get("/api/owner/orders/10")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ORDER_NOT_OWNER"));
    }
}
