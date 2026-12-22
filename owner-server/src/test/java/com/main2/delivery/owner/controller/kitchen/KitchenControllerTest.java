package com.main2.delivery.owner.controller.kitchen;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.security.SecurityConfig;
import com.main2.delivery.owner.dto.kitchen.KitchenStatusResponseDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.service.kitchen.KitchenModeService;

// 주방 모드 API (DUDU-119): 로그인, 응답 형식, 400 전달
@WebMvcTest(controllers = KitchenController.class, properties = "ddip.auth.dev-header.enabled=true")
@Import(SecurityConfig.class)
class KitchenControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean KitchenModeService kitchenModeService;

    private MockHttpServletRequestBuilder asOwner(MockHttpServletRequestBuilder builder) {
        return builder.header("X-Test-User-Id", "1").header("X-Test-Role", "OWNER")
                .contentType(MediaType.APPLICATION_JSON);
    }

    @Test
    @DisplayName("바꾸면 200과 모드·자동 처리 예약 건수를 돌려준다")
    void turnOn() throws Exception {
        given(kitchenModeService.changeMode(1L, 20L, "BUSY")).willReturn(
                KitchenStatusResponseDto.builder().storeId(20L).mode("BUSY").scheduledCount(2).build());

        mockMvc.perform(asOwner(patch("/api/owner/stores/20/kitchen/mode")).content("{\"mode\":\"BUSY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mode").value("BUSY"))
                .andExpect(jsonPath("$.data.scheduledCount").value(2));
    }

    @Test
    @DisplayName("mode 가 없으면 400 KITCHEN_INVALID_MODE")
    void invalid() throws Exception {
        given(kitchenModeService.changeMode(1L, 20L, null))
                .willThrow(new BusinessException(OwnerErrorCode.KITCHEN_INVALID_MODE));

        mockMvc.perform(asOwner(patch("/api/owner/stores/20/kitchen/mode")).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("KITCHEN_INVALID_MODE"));
    }

    @Test
    @DisplayName("고객 계정으로는 막힌다 (점주 전용)")
    void customerForbidden() throws Exception {
        mockMvc.perform(get("/api/owner/stores/20/kitchen").header("X-Test-User-Id", "1").header("X-Test-Role", "CUSTOMER"))
                .andExpect(status().isForbidden());
    }
}
