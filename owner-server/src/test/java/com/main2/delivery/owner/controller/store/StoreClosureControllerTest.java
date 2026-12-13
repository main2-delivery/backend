package com.main2.delivery.owner.controller.store;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.security.SecurityConfig;
import com.main2.delivery.owner.dto.store.StoreClosureResponseDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.service.store.StoreClosureService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 임시 휴무 API 요청 단계 확인 (DUDU-98): 상태 코드, 날짜 형식, 에러 응답
@WebMvcTest(controllers = StoreClosureController.class, properties = "ddip.auth.dev-header.enabled=true")
@Import(SecurityConfig.class)
class StoreClosureControllerTest {

    private static final String URL = "/api/owner/stores/10/closures";
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 5, 0, 0);
    private static final LocalDateTime END = LocalDateTime.of(2026, 12, 5, 23, 59);

    @Autowired MockMvc mockMvc;
    @MockitoBean StoreClosureService storeClosureService;

    private MockHttpServletRequestBuilder asOwner(MockHttpServletRequestBuilder builder) {
        return builder.header("X-Test-User-Id", "1").header("X-Test-Role", "OWNER")
                .contentType(MediaType.APPLICATION_JSON);
    }

    private StoreClosureResponseDto closure() {
        return StoreClosureResponseDto.builder().closureId(7L).startAt(START).endAt(END).reason("개인 사정").active(false).build();
    }

    @Test
    @DisplayName("휴무 등록 성공: 201, 날짜는 ISO 형식으로 받고 돌려준다")
    void create_returns201() throws Exception {
        given(storeClosureService.create(eq(1L), eq(10L), any())).willReturn(closure());

        mockMvc.perform(asOwner(post(URL)).content("""
                        {"startAt":"2026-12-05T00:00:00","endAt":"2026-12-05T23:59:00","reason":"개인 사정"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.closureId").value(7))
                .andExpect(jsonPath("$.data.endAt").value("2026-12-05T23:59:00"))
                .andExpect(jsonPath("$.data.active").value(false));
        verify(storeClosureService).create(eq(1L), eq(10L),
                argThat(r -> START.equals(r.getStartAt()) && END.equals(r.getEndAt()) && "개인 사정".equals(r.getReason())));
    }

    @Test
    @DisplayName("겹치는 휴무면 409 STORE_CLOSURE_OVERLAP")
    void create_overlap() throws Exception {
        given(storeClosureService.create(eq(1L), eq(10L), any()))
                .willThrow(new BusinessException(OwnerErrorCode.STORE_CLOSURE_OVERLAP));

        mockMvc.perform(asOwner(post(URL)).content("""
                        {"startAt":"2026-12-05T00:00:00","endAt":"2026-12-05T23:59:00","reason":"개인 사정"}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("STORE_CLOSURE_OVERLAP"));
    }

    @Test
    @DisplayName("날짜 형식이 틀리면 400")
    void create_invalidDate() throws Exception {
        mockMvc.perform(asOwner(post(URL)).content("""
                        {"startAt":"12월 5일","endAt":"2026-12-05T23:59:00","reason":"개인 사정"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("COMMON_INVALID_JSON"));
    }

    @Test
    @DisplayName("목록: 200과 휴무 배열")
    void getClosures() throws Exception {
        given(storeClosureService.getClosures(1L, 10L)).willReturn(List.of(closure()));

        mockMvc.perform(asOwner(get(URL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].reason").value("개인 사정"));
    }

    @Test
    @DisplayName("해제: 200")
    void end_ok() throws Exception {
        mockMvc.perform(asOwner(delete(URL + "/7")))
                .andExpect(status().isOk());
        verify(storeClosureService).end(1L, 10L, 7L);
    }

    @Test
    @DisplayName("이미 끝난 휴무 해제: 400 STORE_CLOSURE_ALREADY_ENDED")
    void end_alreadyEnded() throws Exception {
        willThrow(new BusinessException(OwnerErrorCode.STORE_CLOSURE_ALREADY_ENDED))
                .given(storeClosureService).end(1L, 10L, 7L);

        mockMvc.perform(asOwner(delete(URL + "/7")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("STORE_CLOSURE_ALREADY_ENDED"));
    }
}
