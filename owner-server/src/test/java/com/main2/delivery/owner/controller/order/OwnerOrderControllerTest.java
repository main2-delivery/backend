package com.main2.delivery.owner.controller.order;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.security.SecurityConfig;
import com.main2.delivery.owner.dto.order.OrderStatusResponseDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// HTTP 요청 단계 확인: 업주 로그인, 응답 형식, 409·403 전달 (docs/auth.md 5장)
@WebMvcTest(controllers = OwnerOrderController.class, properties = "ddip.auth.dev-header.enabled=true")
@Import(SecurityConfig.class)
class OwnerOrderControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean OwnerOrderService ownerOrderService;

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
    @DisplayName("고객 계정으로 부르면 403 OWNER_ROLE_REQUIRED")
    void customerForbidden() throws Exception {
        mockMvc.perform(post("/api/owner/orders/10/cooked").header("X-Test-User-Id", "1").header("X-Test-Role", "CUSTOMER"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("OWNER_ROLE_REQUIRED"));
    }
}
