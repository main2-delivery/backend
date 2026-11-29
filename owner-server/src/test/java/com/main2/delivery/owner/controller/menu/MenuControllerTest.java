package com.main2.delivery.owner.controller.menu;

import com.main2.delivery.common.security.SecurityConfig;
import com.main2.delivery.owner.service.menu.MenuService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 메뉴 API 로그인 사용자 확인: 테스트 헤더 → LoginUser 로 업주 id 를 넘기고, 업주가 아니면 403
@WebMvcTest(controllers = MenuController.class, properties = "ddip.auth.dev-header.enabled=true")
@Import(SecurityConfig.class)
class MenuControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean MenuService menuService;

    @Test
    @DisplayName("업주로 로그인하면 그 업주 id 로 메뉴 목록을 조회한다")
    void ownerIdFromLoginUser() throws Exception {
        given(menuService.findMenus(7L, 20L)).willReturn(List.of());

        mockMvc.perform(get("/api/owner/stores/20/menus").header("X-Test-User-Id", "7").header("X-Test-Role", "OWNER"))
                .andExpect(status().isOk());

        verify(menuService).findMenus(7L, 20L);
    }

    @Test
    @DisplayName("고객 계정이나 헤더 없이 부르면 403, 서비스는 호출하지 않는다")
    void requiresOwner() throws Exception {
        mockMvc.perform(get("/api/owner/stores/20/menus").header("X-Test-User-Id", "7").header("X-Test-Role", "CUSTOMER"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("OWNER_ROLE_REQUIRED"));
        mockMvc.perform(post("/api/owner/menus/5/copy"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("OWNER_ROLE_REQUIRED"));

        verify(menuService, never()).findMenus(anyLong(), anyLong());
        verify(menuService, never()).copyMenu(anyLong(), any());
    }
}
