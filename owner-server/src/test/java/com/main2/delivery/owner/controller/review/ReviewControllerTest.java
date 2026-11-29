package com.main2.delivery.owner.controller.review;

import com.main2.delivery.common.security.SecurityConfig;
import com.main2.delivery.owner.service.review.ReviewService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 리뷰 답글 API 로그인 사용자 확인: 테스트 헤더 → LoginUser 로 업주 id 를 넘기고, 업주가 아니면 403
@WebMvcTest(controllers = ReviewController.class, properties = "ddip.auth.dev-header.enabled=true")
@Import(SecurityConfig.class)
class ReviewControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean ReviewService reviewService;

    @Test
    @DisplayName("업주로 로그인하면 그 업주 id 로 답글을 삭제한다")
    void ownerIdFromLoginUser() throws Exception {
        mockMvc.perform(delete("/api/owner/reviews/3/reply").header("X-Test-User-Id", "7").header("X-Test-Role", "OWNER"))
                .andExpect(status().isOk());

        verify(reviewService).deleteReply(7L, 3L);
    }

    @Test
    @DisplayName("고객 계정으로 부르면 403, 서비스는 호출하지 않는다")
    void requiresOwner() throws Exception {
        mockMvc.perform(delete("/api/owner/reviews/3/reply").header("X-Test-User-Id", "7").header("X-Test-Role", "CUSTOMER"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("OWNER_ROLE_REQUIRED"));

        verify(reviewService, never()).deleteReply(anyLong(), anyLong());
    }
}
