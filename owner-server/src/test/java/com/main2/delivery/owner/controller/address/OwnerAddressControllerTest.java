package com.main2.delivery.owner.controller.address;

import com.main2.delivery.common.geocode.AddressCandidate;
import com.main2.delivery.common.geocode.GeoCodingService;
import com.main2.delivery.common.security.SecurityConfig;
import com.main2.delivery.owner.service.address.OwnerAddressService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 주소 검색: 진짜 서비스 + 카카오 호출(GeoCodingService)만 가짜
@WebMvcTest(controllers = OwnerAddressController.class, properties = "ddip.auth.dev-header.enabled=true")
@Import({SecurityConfig.class, OwnerAddressService.class})
class OwnerAddressControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean GeoCodingService geoCodingService;

    @Test
    @DisplayName("검색어로 도로명 주소 후보 목록을 돌려준다 (앞뒤 공백은 빼고 검색)")
    void search_returnsCandidates() throws Exception {
        given(geoCodingService.searchAddresses("평촌대로 223")).willReturn(List.of(
                new AddressCandidate("경기도 안양시 동안구 평촌대로 223", "평촌역", "14055", "경기도 안양시 동안구 호계동 1039",
                        new BigDecimal("37.3914624"), new BigDecimal("126.9551127"))));

        mockMvc.perform(get("/api/owner/addresses/search").param("keyword", " 평촌대로 223 ")
                        .header("X-Test-User-Id", "1").header("X-Test-Role", "OWNER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].roadAddress").value("경기도 안양시 동안구 평촌대로 223"))
                .andExpect(jsonPath("$.data[0].buildingName").value("평촌역"))
                .andExpect(jsonPath("$.data[0].zipCode").value("14055"))
                .andExpect(jsonPath("$.data[0].lat").value(37.3914624));
    }

    @Test
    @DisplayName("검색어가 비어 있으면 400, 카카오를 부르지 않는다")
    void search_blankKeyword() throws Exception {
        mockMvc.perform(get("/api/owner/addresses/search").param("keyword", "  ")
                        .header("X-Test-User-Id", "1").header("X-Test-Role", "OWNER"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("COMMON_INVALID_INPUT"));
        verify(geoCodingService, never()).searchAddresses(anyString());
    }

    @Test
    @DisplayName("로그인하지 않았거나 점주가 아니면 403 (팀 보안 규칙)")
    void search_requiresOwner() throws Exception {
        mockMvc.perform(get("/api/owner/addresses/search").param("keyword", "평촌대로"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("COMMON_FORBIDDEN"));
        mockMvc.perform(get("/api/owner/addresses/search").param("keyword", "평촌대로")
                        .header("X-Test-User-Id", "1").header("X-Test-Role", "CUSTOMER"))
                .andExpect(status().isForbidden());
    }
}
