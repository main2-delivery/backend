package com.main2.delivery.owner.service.store;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.ErrorCode;
import com.main2.delivery.core.entity.OwnerEntity;
import com.main2.delivery.core.entity.StoreClosureEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.owner.dto.store.StoreClosureRequestDto;
import com.main2.delivery.owner.dto.store.StoreClosureResponseDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.store.StoreClosureRepository;
import com.main2.delivery.owner.repository.store.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

// 임시 휴무 규칙 확인 (DUDU-98). 지금 시각을 12/3 15:00 으로 고정
@ExtendWith(MockitoExtension.class)
class StoreClosureServiceTest {

    private static final Long OWNER_ID = 1L;
    private static final Long OTHER_OWNER_ID = 2L;
    private static final Long STORE_ID = 10L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 15, 0);

    @Mock StoreClosureRepository storeClosureRepository;
    @Mock StoreRepository storeRepository;
    StoreClosureService service;
    StoreEntity store;

    @BeforeEach
    void setUp() {
        service = spy(new StoreClosureService(storeClosureRepository, new StoreOwnershipChecker(storeRepository)));
        lenient().doReturn(NOW).when(service).now();
        store = storeOwnedBy(OWNER_ID);
        lenient().when(storeRepository.findById(STORE_ID)).thenReturn(Optional.of(store));
        // 저장하면 번호가 붙은 것처럼 그대로 돌려준다
        lenient().when(storeClosureRepository.save(any())).thenAnswer(invocation -> {
            StoreClosureEntity saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 7L);
            return saved;
        });
    }

    private StoreEntity storeOwnedBy(Long ownerId) {
        OwnerEntity owner = mock(OwnerEntity.class);
        lenient().when(owner.getId()).thenReturn(ownerId);
        StoreEntity entity = StoreEntity.builder().owner(owner).storeName("띱떡볶이").build();
        ReflectionTestUtils.setField(entity, "id", STORE_ID);
        return entity;
    }

    private StoreClosureEntity closure(LocalDateTime startAt, LocalDateTime endAt) {
        StoreClosureEntity closure = StoreClosureEntity.builder().store(store).startAt(startAt).endAt(endAt).reason("개인 사정").build();
        ReflectionTestUtils.setField(closure, "id", 5L);
        return closure;
    }

    private StoreClosureRequestDto request(LocalDateTime startAt, LocalDateTime endAt, String reason) {
        return new StoreClosureRequestDto(startAt, endAt, reason);
    }

    private void assertError(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    // ===== 등록 =====

    @Test
    @DisplayName("휴무 등록: 사유 앞뒤 공백을 빼고 저장, 지금 시작이면 active = true")
    void create_saves() {
        StoreClosureResponseDto result = service.create(OWNER_ID, STORE_ID,
                request(NOW, NOW.withHour(23).withMinute(59), "  재료 소진  "));

        assertThat(result.getClosureId()).isEqualTo(7L);
        assertThat(result.getReason()).isEqualTo("재료 소진");
        assertThat(result.isActive()).isTrue();
    }

    @Test
    @DisplayName("미리 잡는 휴무(내일)는 등록되고 active = false")
    void create_future() {
        StoreClosureResponseDto result = service.create(OWNER_ID, STORE_ID,
                request(NOW.plusDays(1), NOW.plusDays(2), "정기 점검"));

        assertThat(result.isActive()).isFalse();
    }

    @Test
    @DisplayName("기간 30일 딱 맞으면 등록된다")
    void create_exactly30Days() {
        service.create(OWNER_ID, STORE_ID, request(NOW, NOW.plusDays(30), "리모델링"));

        verify(storeClosureRepository).save(any());
    }

    @Test
    @DisplayName("기간·사유가 틀리면 400 STORE_INVALID_CLOSURE, 저장하지 않는다")
    void create_invalid() {
        ErrorCode code = OwnerErrorCode.STORE_INVALID_CLOSURE;
        assertError(() -> service.create(OWNER_ID, STORE_ID, null), code);                                          // 요청 없음
        assertError(() -> service.create(OWNER_ID, STORE_ID, request(null, NOW.plusHours(1), "사유")), code);        // 시작 없음
        assertError(() -> service.create(OWNER_ID, STORE_ID, request(NOW, null, "사유")), code);                     // 끝 없음
        assertError(() -> service.create(OWNER_ID, STORE_ID, request(NOW, NOW, "사유")), code);                      // 끝 = 시작
        assertError(() -> service.create(OWNER_ID, STORE_ID, request(NOW.plusHours(2), NOW.plusHours(1), "사유")), code); // 거꾸로
        assertError(() -> service.create(OWNER_ID, STORE_ID, request(NOW.minusHours(3), NOW, "사유")), code);        // 이미 끝남
        assertError(() -> service.create(OWNER_ID, STORE_ID, request(NOW, NOW.plusDays(30).plusMinutes(1), "사유")), code); // 30일 넘음
        assertError(() -> service.create(OWNER_ID, STORE_ID, request(NOW, NOW.plusHours(1), "   ")), code);          // 사유 공백
        assertError(() -> service.create(OWNER_ID, STORE_ID, request(NOW, NOW.plusHours(1), null)), code);           // 사유 없음
        assertError(() -> service.create(OWNER_ID, STORE_ID, request(NOW, NOW.plusHours(1), "가".repeat(201))), code); // 사유 201자

        verify(storeClosureRepository, never()).save(any());
    }

    @Test
    @DisplayName("사유 200자는 된다")
    void create_reason200() {
        service.create(OWNER_ID, STORE_ID, request(NOW, NOW.plusHours(1), "가".repeat(200)));

        verify(storeClosureRepository).save(any());
    }

    @Test
    @DisplayName("겹치는 휴무가 있으면 409 STORE_CLOSURE_OVERLAP, 저장하지 않는다 (가게·새 시작·새 끝으로 검사)")
    void create_overlap() {
        LocalDateTime start = NOW.plusDays(1);
        LocalDateTime end = NOW.plusDays(2);
        given(storeClosureRepository.existsOverlap(STORE_ID, start, end))
                .willReturn(true);

        assertError(() -> service.create(OWNER_ID, STORE_ID, request(start, end, "사유")), OwnerErrorCode.STORE_CLOSURE_OVERLAP);
        verify(storeClosureRepository, never()).save(any());
    }

    @Test
    @DisplayName("남의 가게에 휴무를 등록하면 403")
    void create_otherOwnersStore() {
        StoreEntity otherStore = storeOwnedBy(OTHER_OWNER_ID);
        given(storeRepository.findById(STORE_ID)).willReturn(Optional.of(otherStore));

        assertError(() -> service.create(OWNER_ID, STORE_ID, request(NOW, NOW.plusHours(1), "사유")),
                OwnerErrorCode.STORE_NOT_OWNER);
    }

    // ===== 목록 =====

    @Test
    @DisplayName("목록: 지금·앞으로 휴무를 돌려주고, 진행 중인 것만 active = true")
    void getClosures() {
        given(storeClosureRepository.findUpcoming(STORE_ID, NOW)).willReturn(List.of(
                closure(NOW.minusHours(1), NOW.plusHours(1)),
                closure(NOW.plusDays(1), NOW.plusDays(2))));

        assertThat(service.getClosures(OWNER_ID, STORE_ID))
                .extracting("startAt", "active")
                .containsExactly(tuple(NOW.minusHours(1), true), tuple(NOW.plusDays(1), false));
    }

    // ===== 해제·취소 =====

    @Test
    @DisplayName("진행 중 휴무 해제: 끝 시각을 지금으로 바꾸고 기록은 남긴다 (삭제 안 함)")
    void end_active() {
        StoreClosureEntity active = closure(NOW.minusHours(1), NOW.plusHours(5));
        given(storeClosureRepository.findByIdAndStoreId(5L, STORE_ID)).willReturn(Optional.of(active));

        service.end(OWNER_ID, STORE_ID, 5L);

        assertThat(active.getEndAt()).isEqualTo(NOW);
        verify(storeClosureRepository, never()).delete(any());
    }

    @Test
    @DisplayName("시작 전 휴무 취소: 삭제한다")
    void end_future() {
        StoreClosureEntity future = closure(NOW.plusDays(1), NOW.plusDays(2));
        given(storeClosureRepository.findByIdAndStoreId(5L, STORE_ID)).willReturn(Optional.of(future));

        service.end(OWNER_ID, STORE_ID, 5L);

        verify(storeClosureRepository).delete(future);
    }

    @Test
    @DisplayName("방금 시작한 휴무(시작 = 지금) 해제: 끝을 지금으로 바꾸면 DB CHECK 에 걸리므로 삭제한다")
    void end_justStarted() {
        StoreClosureEntity justStarted = closure(NOW, NOW.plusHours(5));
        given(storeClosureRepository.findByIdAndStoreId(5L, STORE_ID)).willReturn(Optional.of(justStarted));

        service.end(OWNER_ID, STORE_ID, 5L);

        verify(storeClosureRepository).delete(justStarted);
        assertThat(justStarted.getEndAt()).isEqualTo(NOW.plusHours(5));
    }

    @Test
    @DisplayName("이미 끝난 휴무: 400 STORE_CLOSURE_ALREADY_ENDED, 아무것도 안 바뀜")
    void end_alreadyEnded() {
        StoreClosureEntity ended = closure(NOW.minusDays(2), NOW.minusDays(1));
        given(storeClosureRepository.findByIdAndStoreId(5L, STORE_ID)).willReturn(Optional.of(ended));

        assertError(() -> service.end(OWNER_ID, STORE_ID, 5L), OwnerErrorCode.STORE_CLOSURE_ALREADY_ENDED);
        assertThat(ended.getEndAt()).isEqualTo(NOW.minusDays(1));
        verify(storeClosureRepository, never()).delete(any());
    }

    @Test
    @DisplayName("없는 휴무(또는 다른 가게 휴무 번호): 404 STORE_CLOSURE_NOT_FOUND")
    void end_notFound() {
        given(storeClosureRepository.findByIdAndStoreId(anyLong(), any())).willReturn(Optional.empty());

        assertError(() -> service.end(OWNER_ID, STORE_ID, 99L), OwnerErrorCode.STORE_CLOSURE_NOT_FOUND);
    }

    @Test
    @DisplayName("남의 가게 휴무를 해제하면 403")
    void end_otherOwnersStore() {
        StoreEntity otherStore = storeOwnedBy(OTHER_OWNER_ID);
        given(storeRepository.findById(STORE_ID)).willReturn(Optional.of(otherStore));

        assertError(() -> service.end(OWNER_ID, STORE_ID, 5L), OwnerErrorCode.STORE_NOT_OWNER);
    }

    // ===== 지금 휴무 =====

    @Test
    @DisplayName("지금 휴무 조회: 있으면 active = true 로, 없으면 빈 값")
    void findActive() {
        given(storeClosureRepository.findActive(STORE_ID, NOW))
                .willReturn(Optional.of(closure(NOW.minusHours(1), NOW.plusHours(1))));

        assertThat(service.findActive(STORE_ID)).get().extracting("active").isEqualTo(true);
        assertThat(service.findActive(11L)).isEmpty();
    }
}
